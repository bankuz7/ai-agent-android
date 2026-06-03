package com.youraiapp.agent.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class ChatMessage(
    val role: Role,
    val content: String? = null,
    @SerialName("tool_calls")
    val toolCalls: List<ToolCall>? = null,
    @SerialName("tool_call_id")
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
    val parameters: Map<String, JsonElement>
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
    @SerialName("tool_calls")
    val toolCalls: List<ToolCall>? = null,
    @SerialName("tool_call_id")
    val toolCallId: String? = null,
    val name: String? = null
)

@Serializable
data class LLMResponse(
    val id: String,
    @SerialName("object")
    val `object`: String,
    val choices: List<Choice>,
    val usage: Usage? = null
)

@Serializable
data class Choice(
    val index: Int,
    val message: LLMMessage? = null,
    val delta: Delta? = null,
    @SerialName("finish_reason")
    val finishReason: String? = null
)

@Serializable
data class Delta(
    val role: String? = null,
    val content: String? = null,
    @SerialName("tool_calls")
    val toolCalls: List<ToolCall>? = null
)

@Serializable
data class Usage(
    @SerialName("prompt_tokens")
    val promptTokens: Int,
    @SerialName("completion_tokens")
    val completionTokens: Int,
    @SerialName("total_tokens")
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
