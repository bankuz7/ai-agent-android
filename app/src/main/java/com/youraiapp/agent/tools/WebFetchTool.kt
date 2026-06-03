package com.youraiapp.agent.tools

import com.youraiapp.agent.models.ToolDefinition
import com.youraiapp.agent.models.ToolFunction
import com.youraiapp.bridge.ProotManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

class WebFetchTool : AgentTool {

    override val name = "web_fetch"

    override val definition = ToolDefinition(
        function = ToolFunction(
            name = "web_fetch",
            description = "Fetch a URL and return its content as text. Useful for getting web pages, API responses, or downloading files.",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "url" to mapOf(
                        "type" to "string",
                        "description" to "The URL to fetch"
                    ),
                    "method" to mapOf(
                        "type" to "string",
                        "enum" to listOf("GET", "POST", "HEAD"),
                        "description" to "HTTP method (default GET)"
                    )
                ),
                "required" to listOf("url")
            )
        )
    )

    override suspend fun execute(args: String, proot: ProotManager): String {
        val json = Json { ignoreUnknownKeys = true }
        val obj = json.decodeFromString<JsonObject>(args)
        val url = obj["url"]?.jsonPrimitive?.content
            ?: return "Error: missing 'url' argument"
        val method = obj["method"]?.jsonPrimitive?.content ?: "GET"

        val command = "curl -sL -X $method \"$url\" 2>&1 || wget -qO- \"$url\" 2>&1 || echo 'Failed to fetch URL'"
        val result = proot.executeCommand(command, 15_000L)
        return result.stdout
    }
}
