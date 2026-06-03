package com.youraiapp.agent.tools

import com.youraiapp.agent.models.ToolDefinition
import com.youraiapp.agent.models.ToolFunction
import com.youraiapp.bridge.ProotManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

class ShellTool : AgentTool {

    override val name = "shell"

    override val definition = ToolDefinition(
        function = ToolFunction(
            name = "shell",
            description = "Execute a bash command in the Debian environment. Use this to run any Linux command, install packages, manipulate files, or run scripts.",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "command" to mapOf(
                        "type" to "string",
                        "description" to "The bash command to execute"
                    ),
                    "timeout" to mapOf(
                        "type" to "number",
                        "description" to "Timeout in milliseconds (default 30000)"
                    )
                ),
                "required" to listOf("command")
            )
        )
    )

    override suspend fun execute(args: String, proot: ProotManager): String {
        val json = Json { ignoreUnknownKeys = true }
        val obj = json.decodeFromString<JsonObject>(args)
        val command = obj["command"]?.jsonPrimitive?.content
            ?: return "Error: missing 'command' argument"
        val timeout = obj["timeout"]?.let {
            try { it.jsonPrimitive.content.toLong() } catch (_: Exception) { 30_000L }
        } ?: 30_000L

        val result = proot.executeCommand(command, timeout)
        return if (result.isTimeout) {
            "[TIMEOUT after ${timeout}ms]\n${result.stdout}"
        } else {
            buildString {
                append("Exit code: ${result.exitCode}\n")
                if (result.stdout.isNotEmpty()) {
                    append(result.stdout)
                }
                if (result.stderr.isNotEmpty()) {
                    append("\n--- stderr ---\n")
                    append(result.stderr)
                }
            }
        }
    }
}
