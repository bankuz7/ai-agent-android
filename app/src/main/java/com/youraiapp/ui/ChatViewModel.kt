package com.youraiapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youraiapp.agent.llm.ConfigRepository
import com.youraiapp.agent.llm.LLMClient
import com.youraiapp.agent.llm.OpenAIClient
import com.youraiapp.agent.models.*
import com.youraiapp.agent.pipeline.AgentPipeline
import com.youraiapp.agent.pipeline.ToolRegistry
import com.youraiapp.bridge.ProotManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChatUiState(
    val messages: List<ChatMessageDisplay> = emptyList(),
    val isProcessing: Boolean = false,
    val inputText: String = "",
    val config: AgentConfig = AgentConfig(),
    val prootStatus: String = "Stopped"
)

data class ChatMessageDisplay(
    val id: Long,
    val role: ChatMessage.Role,
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val configRepository: ConfigRepository,
    private val prootManager: ProotManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var llmClient: LLMClient? = null
    private var pipeline: AgentPipeline? = null
    private var messageIdCounter = 0L

    init {
        viewModelScope.launch {
            configRepository.config.collect { config ->
                _uiState.update { it.copy(config = config) }
                if (config.apiKey.isNotBlank()) {
                    llmClient = OpenAIClient(config.baseUrl, config.apiKey)
                    pipeline = AgentPipeline(
                        llmClient!!,
                        ToolRegistry(),
                        prootManager
                    )
                }
            }
        }

        viewModelScope.launch {
            prootManager.status.collect { status ->
                _uiState.update { it.copy(prootStatus = status.message) }
            }
        }
    }

    fun updateInput(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun sendMessage() {
        val text = _uiState.value.inputText.trim()
        if (text.isEmpty() || _uiState.value.isProcessing) return

        _uiState.update {
            it.copy(
                inputText = "",
                isProcessing = true,
                messages = it.messages + ChatMessageDisplay(
                    id = ++messageIdCounter,
                    role = ChatMessage.Role.USER,
                    content = text
                )
            )
        }

        viewModelScope.launch {
            try {
                val config = _uiState.value.config
                val session = AgentSession(id = "session_1")

                if (!prootManager.status.value.isRunning) {
                    prootManager.start()
                }

                val pipeline = pipeline
                if (pipeline == null) {
                    addAssistantMessage("Error: LLM not configured. Go to Settings and enter your API key.")
                    return@launch
                }

                pipeline.run(text, session, config).collect { event ->
                    when (event) {
                        is AgentEvent.Text -> {
                            appendToLastAssistantMessage(event.text)
                        }
                        is AgentEvent.ToolCall -> {
                            addAssistantMessage("[Tool: ${event.name}] Calling with args: ${event.args}")
                        }
                        is AgentEvent.ToolResult -> {
                            appendToLastAssistantMessage("\n[Result: ${event.result.take(200)}...]")
                        }
                        is AgentEvent.Thought -> {
                            // Internal thought - could show in debug mode
                        }
                        is AgentEvent.Complete -> {
                            _uiState.update { it.copy(isProcessing = false) }
                        }
                        is AgentEvent.Error -> {
                            addAssistantMessage("Error: ${event.message}")
                            _uiState.update { it.copy(isProcessing = false) }
                        }
                    }
                }
            } catch (e: Exception) {
                addAssistantMessage("Error: ${e.message}")
                _uiState.update { it.copy(isProcessing = false) }
            }
        }
    }

    private fun addAssistantMessage(content: String) {
        _uiState.update {
            it.copy(
                messages = it.messages + ChatMessageDisplay(
                    id = ++messageIdCounter,
                    role = ChatMessage.Role.ASSISTANT,
                    content = content
                )
            )
        }
    }

    private fun appendToLastAssistantMessage(text: String) {
        _uiState.update { state ->
            val msgs = state.messages.toMutableList()
            val lastIdx = msgs.lastIndex
            if (lastIdx >= 0 && msgs[lastIdx].role == ChatMessage.Role.ASSISTANT) {
                val last = msgs[lastIdx]
                msgs[lastIdx] = last.copy(content = last.content + text)
            } else {
                msgs.add(
                    ChatMessageDisplay(
                        id = ++messageIdCounter,
                        role = ChatMessage.Role.ASSISTANT,
                        content = text
                    )
                )
            }
            state.copy(messages = msgs)
        }
    }

    fun clearChat() {
        _uiState.update { it.copy(messages = emptyList()) }
    }

    override fun onCleared() {
        super.onCleared()
        viewModelScope.launch {
            prootManager.stop()
        }
    }
}
