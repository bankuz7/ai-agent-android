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
    private var agentPipeline: AgentPipeline? = null
    private var messageIdCounter = 0L

    init {
        viewModelScope.launch {
            configRepository.config.collect { config ->
                _uiState.update { it.copy(config = config) }
                if (config.apiKey.isNotBlank()) {
                    llmClient = OpenAIClient(config.baseUrl, config.apiKey)
                    agentPipeline = AgentPipeline(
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

        val userMsg = ChatMessageDisplay(
            id = ++messageIdCounter,
            role = ChatMessage.Role.USER,
            content = text
        )
        _uiState.update {
            it.copy(
                inputText = "",
                isProcessing = true,
                messages = it.messages + userMsg
            )
        }

        viewModelScope.launch {
            try {
                val config = _uiState.value.config
                val session = AgentSession(id = "session_1")

                if (!prootManager.status.value.isRunning) {
                    prootManager.start()
                }

                val pipeline = agentPipeline
                if (pipeline == null) {
                    addAssistantMessage("Error: LLM not configured. Go to Settings and enter your API key.")
                    _uiState.update { it.copy(isProcessing = false) }
                    return@launch
                }

                var assistantBuffer = ""
                pipeline.run(text, session, config).collect { event ->
                    when (event) {
                        is AgentEvent.Text -> {
                            assistantBuffer += event.text
                            updateLastAssistantMessage(assistantBuffer)
                        }
                        is AgentEvent.ToolCall -> {
                            addAssistantMessage(
                                "[Tool: ${event.name}] Calling with: ${event.args.take(100)}..."
                            )
                        }
                        is AgentEvent.ToolResult -> {
                            addAssistantMessage("[Result: ${event.result.take(200)}...]")
                        }
                        is AgentEvent.Complete -> {
                            _uiState.update { it.copy(isProcessing = false) }
                        }
                        is AgentEvent.Error -> {
                            addAssistantMessage("Error: ${event.message}")
                            _uiState.update { it.copy(isProcessing = false) }
                        }
                        else -> {}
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

    private fun updateLastAssistantMessage(content: String) {
        _uiState.update { state ->
            val msgs = state.messages.toMutableList()
            val lastIdx = msgs.lastIndex
            if (lastIdx >= 0 && msgs[lastIdx].role == ChatMessage.Role.ASSISTANT) {
                msgs[lastIdx] = msgs[lastIdx].copy(content = content)
            } else {
                msgs.add(
                    ChatMessageDisplay(
                        id = ++messageIdCounter,
                        role = ChatMessage.Role.ASSISTANT,
                        content = content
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
