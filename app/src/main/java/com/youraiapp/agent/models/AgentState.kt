package com.youraiapp.agent.models

import kotlinx.serialization.Serializable

@Serializable
data class AgentSession(
    val id: String,
    val messages: List<ChatMessage> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT
) {
    companion object {
        const val DEFAULT_SYSTEM_PROMPT = """
You are an AI agent running inside a Debian environment on Android.
You have access to a Linux shell where you can execute commands.
Use the available tools to accomplish the user's goals.
Think step by step and use tools as needed.
"""
    }
}

sealed interface AgentEvent {
    data class Thought(val text: String) : AgentEvent
    data class ToolCall(val name: String, val args: String, val id: String? = null) : AgentEvent
    data class ToolResult(val name: String, val result: String) : AgentEvent
    data class Text(val text: String) : AgentEvent
    data object Complete : AgentEvent
    data class Error(val message: String) : AgentEvent
}

data class AgentConfig(
    val baseUrl: String = "https://api.openai.com",
    val apiKey: String = "",
    val model: String = "gpt-4o",
    val maxTokens: Int = 4096,
    val temperature: Float = 0.7f,
    val maxTurns: Int = 10
)
