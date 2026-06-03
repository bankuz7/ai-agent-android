package com.youraiapp.agent.llm

import com.youraiapp.agent.models.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.io.IOException
import java.util.concurrent.TimeUnit

class OpenAIClient(
    private val baseUrl: String,
    private val apiKey: String
) : LLMClient {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("Authorization", "Bearer $apiKey")
                .build()
            chain.proceed(request)
        }
        .build()

    private val JSON_MEDIA_TYPE = "application/json".toMediaType()

    override fun chat(
        messages: List<ChatMessage>,
        tools: List<ToolDefinition>?,
        model: String,
        maxTokens: Int,
        temperature: Float
    ): Flow<AgentEvent> = callbackFlow {
        val llmMessages = messages.map { it.toLLMMessage() }
        val requestBody = buildChatBody(model, llmMessages, tools, maxTokens, temperature)

        val request = Request.Builder()
            .url("$baseUrl/v1/chat/completions")
            .post(requestBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val factory = EventSources.createFactory(client)
        val eventSource = factory.newEventSource(request, object : EventSourceListener() {
            private val toolCallAccumulators = mutableMapOf<Int, MutableList<String>>()

            override fun onEvent(
                eventSource: EventSource,
                id: String?,
                type: String?,
                data: String
            ) {
                if (data == "[DONE]") return
                try {
                    val chunk = json.decodeFromString<LLMResponse>(data)
                    val choice = chunk.choices.firstOrNull() ?: return
                    val delta = choice.delta ?: return

                    if (!delta.content.isNullOrEmpty()) {
                        trySend(AgentEvent.Text(delta.content))
                    }

                    if (!delta.toolCalls.isNullOrEmpty()) {
                        delta.toolCalls.forEach { tc ->
                            val idx = tc.index
                            val acc = toolCallAccumulators.getOrPut(idx) {
                                mutableListOf("", "", "")
                            }
                            if (!tc.id.isNullOrEmpty()) acc[0] = tc.id
                            if (!tc.function.name.isNullOrEmpty()) acc[1] = tc.function.name
                            if (!tc.function.arguments.isNullOrEmpty()) acc[2] =
                                (acc[2] + tc.function.arguments)
                        }
                    }

                    if (choice.finishReason == "tool_calls") {
                        toolCallAccumulators.forEach { (_, acc) ->
                            trySend(
                                AgentEvent.ToolCall(
                                    name = acc[1],
                                    args = acc[2],
                                    id = acc[0]
                                )
                            )
                        }
                        toolCallAccumulators.clear()
                        trySend(AgentEvent.Complete)
                    }

                    if (choice.finishReason == "stop") {
                        trySend(AgentEvent.Complete)
                    }
                } catch (e: Exception) {
                    trySend(AgentEvent.Error("Parse error: ${e.message}"))
                }
            }

            override fun onFailure(
                eventSource: EventSource,
                t: Throwable?,
                response: Response?
            ) {
                val msg = when {
                    t != null -> "Connection error: ${t.message}"
                    response != null -> "HTTP ${response.code}: ${response.message}"
                    else -> "Unknown SSE failure"
                }
                trySend(AgentEvent.Error(msg))
                channel.close()
            }

            override fun onClosed(eventSource: EventSource) {
                channel.close()
            }
        })

        awaitClose {
            eventSource.cancel()
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun generateEmbedding(text: String): FloatArray {
        val embeddingBody = json.encodeToString(
            EmbeddingRequest(model = "text-embedding-3-small", input = text)
        )

        val request = Request.Builder()
            .url("$baseUrl/v1/embeddings")
            .post(embeddingBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val response = client.newCall(request).await()
        val body = response.body?.string() ?: throw IOException("Empty response")
        val result = json.decodeFromString<EmbeddingResponse>(body)
        return result.data.firstOrNull()?.embedding?.toFloatArray()
            ?: throw IOException("No embedding data")
    }

    private fun buildChatBody(
        model: String,
        messages: List<LLMMessage>,
        tools: List<ToolDefinition>?,
        maxTokens: Int,
        temperature: Float
    ): String {
        val sb = StringBuilder()
        sb.append("{\"model\":\"$model\",\"messages\":[")
        messages.forEachIndexed { i, msg ->
            if (i > 0) sb.append(",")
            sb.append("{\"role\":\"${msg.role}\"")
            if (msg.content != null) {
                val escaped = msg.content!!.replace("\\", "\\\\").replace("\"", "\\\"")
                sb.append(",\"content\":\"$escaped\"")
            }
            if (msg.toolCalls != null) {
                sb.append(",\"tool_calls\":${json.encodeToString(msg.toolCalls)}")
            }
            if (msg.toolCallId != null) sb.append(",\"tool_call_id\":\"${msg.toolCallId}\"")
            if (msg.name != null) sb.append(",\"name\":\"${msg.name}\"")
            sb.append("}")
        }
        sb.append("],\"max_tokens\":$maxTokens,\"temperature\":$temperature,\"stream\":true")
        if (!tools.isNullOrEmpty()) {
            sb.append(",\"tools\":${json.encodeToString(tools)}")
        }
        sb.append("}")
        return sb.toString()
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { call.cancel() }
        }
        override fun onFailure(call: Call, e: IOException) {
            continuation.resumeWithException(e)
        }
    })
    continuation.invokeOnCancellation { cancel() }
}

@kotlinx.serialization.Serializable
data class EmbeddingRequest(
    val model: String,
    val input: String
)

@kotlinx.serialization.Serializable
data class EmbeddingResponse(
    val data: List<EmbeddingData>,
    val model: String,
    val usage: Usage? = null
)

@kotlinx.serialization.Serializable
data class EmbeddingData(
    val embedding: List<Float>,
    val index: Int
)
