package com.youraiapp.agent.llm

import com.youraiapp.agent.models.ChatMessage
import com.youraiapp.agent.models.ToolDefinition
import com.youraiapp.agent.models.AgentEvent
import kotlinx.coroutines.flow.Flow

interface LLMClient {
    suspend fun chat(
        messages: List<ChatMessage>,
        tools: List<ToolDefinition>? = null,
        model: String = "gpt-4o",
        maxTokens: Int = 4096,
        temperature: Float = 0.7f
    ): Flow<AgentEvent>

    suspend fun generateEmbedding(text: String): FloatArray
}
