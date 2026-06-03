package com.youraiapp.agent.pipeline

import com.youraiapp.agent.llm.LLMClient
import com.youraiapp.agent.models.*
import com.youraiapp.bridge.ProotManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList

class AgentPipeline(
    private val llmClient: LLMClient,
    private val toolRegistry: ToolRegistry,
    private val prootManager: ProotManager
) {

    suspend fun run(
        userInput: String,
        session: AgentSession,
        config: AgentConfig
    ): Flow<AgentEvent> = flow {
        val messages = session.messages.toMutableList()
        val systemMessage = ChatMessage(
            role = ChatMessage.Role.SYSTEM,
            content = session.systemPrompt
        )
        messages.add(ChatMessage(role = ChatMessage.Role.USER, content = userInput))

        val allMessages = mutableListOf(systemMessage)
        allMessages.addAll(messages)

        for (turn in 1..config.maxTurns) {
            emit(AgentEvent.Thought("Processing turn $turn..."))

            val events = llmClient.chat(
                messages = allMessages,
                tools = toolRegistry.definitions,
                model = config.model,
                maxTokens = config.maxTokens,
                temperature = config.temperature
            ).toList()

            var hasToolCall = false
            var fullText = StringBuilder()
            val toolCalls = mutableListOf<ToolCall>()
            var toolCallIdCounter = 0

            for (event in events) {
                when (event) {
                    is AgentEvent.Text -> {
                        fullText.append(event.text)
                        emit(event)
                    }
                    is AgentEvent.ToolCall -> {
                        hasToolCall = true
                        emit(event)
                        val result = toolRegistry.execute(
                            event.name,
                            event.args,
                            prootManager
                        )
                        emit(AgentEvent.ToolResult(event.name, result))

                        toolCalls.add(
                            ToolCall(
                                id = event.id ?: "call_${++toolCallIdCounter}",
                                function = FunctionCall(
                                    name = event.name,
                                    arguments = event.args
                                )
                            )
                        )
                        allMessages.add(
                            ChatMessage(
                                role = ChatMessage.Role.TOOL,
                                content = result,
                                name = event.name,
                                toolCallId = event.id ?: "call_${toolCallIdCounter}"
                            )
                        )
                    }
                    is AgentEvent.Complete -> {
                        val text = fullText.toString()
                        if (hasToolCall) {
                            allMessages.add(
                                ChatMessage(
                                    role = ChatMessage.Role.ASSISTANT,
                                    content = text.ifEmpty { null },
                                    toolCalls = toolCalls.toList()
                                )
                            )
                            emit(AgentEvent.Complete)
                            return@flow
                        } else {
                            if (text.isNotEmpty()) {
                                allMessages.add(
                                    ChatMessage(
                                        role = ChatMessage.Role.ASSISTANT,
                                        content = text
                                    )
                                )
                            }
                            emit(AgentEvent.Complete)
                            return@flow
                        }
                    }
                    is AgentEvent.Error -> {
                        emit(event)
                        emit(AgentEvent.Complete)
                        return@flow
                    }
                    else -> {}
                }
            }

            if (!hasToolCall) {
                emit(AgentEvent.Complete)
                return@flow
            }
        }

        emit(AgentEvent.Thought("Reached maximum turns (${config.maxTurns})"))
        emit(AgentEvent.Complete)
    }
}
