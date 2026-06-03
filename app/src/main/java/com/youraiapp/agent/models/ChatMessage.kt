package com.youraiapp.agent.models

import kotlinx.serialization.Serializable

@Serializable
data class ChatMessage(
    val role: Role,
    val content: String? = null,
    val toolCalls: List<ToolCall>? = null,
    val toolCallId: String? = null,
    val name: String? = null
) {
    enum class Role {
        SYSTEM,
        USER,
        ASSISTANT,
        TOOL
    }
}

@Serializable
data class ToolCall(
    val id: String? = null,
    val index: Int = 0,
    val type: String = "function",
    val function: FunctionCall
)

@Serializable
data class FunctionCall(
    val name: String? = null,
    val arguments: String? = null
)

@Serializable
data class ToolDefinition(
    val type: String = "function",
    val function: ToolFunction
)

@Serializable
data class ToolFunction(
    val name: String,
    val description: String,
    val parameters: Map<String, Any>
)

@Serializable
data class LLMRequest(
    val model: String,
    val messages: List<LLMMessage>,
    val tools: List<ToolDefinition>? = null,
    val stream: Boolean = false
)

@Serializable
data class LLMMessage(
    val role: String,
    val content: String? = null,
    val toolCalls: List<ToolCall>? = null,
    val toolCallId: String? = null,
    val name: String? = null
)

@Serializable
data class LLMResponse(
    val id: String,
    val `object`: String,
    val choices: List<Choice>,
    val usage: Usage? = null
)

@Serializable
data class Choice(
    val index: Int,
    val message: LLMMessage? = null,
    val delta: Delta? = null,
    val finishReason: String? = null
)

@Serializable
data class Delta(
    val role: String? = null,
    val content: String? = null,
    val toolCalls: List<ToolCall>? = null
)

@Serializable
data class Usage(
    val promptTokens: Int,
    val completionTokens: Int,
    val totalTokens: Int
)

fun ChatMessage.toLLMMessage(): LLMMessage = LLMMessage(
    role = role.name.lowercase(),
    content = content,
    toolCalls = toolCalls,
    toolCallId = toolCallId,
    name = name
)

fun LLMMessage.toChatMessage(): ChatMessage = ChatMessage(
    role = when (role) {
        "system" -> ChatMessage.Role.SYSTEM
        "user" -> ChatMessage.Role.USER
        "assistant" -> ChatMessage.Role.ASSISTANT
        "tool" -> ChatMessage.Role.TOOL
        else -> ChatMessage.Role.USER
    },
    content = content,
    toolCalls = toolCalls,
    toolCallId = toolCallId,
    name = name
)
