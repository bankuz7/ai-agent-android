package com.youraiapp.agent.tools

import com.youraiapp.agent.models.ToolDefinition
import com.youraiapp.agent.models.ToolFunction
import com.youraiapp.bridge.ProotManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.jsonPrimitive

class FileReadTool : AgentTool {

    override val name = "file_read"

    override val definition = ToolDefinition(
        function = ToolFunction(
            name = "file_read",
            description = "Read the contents of a file from the Debian filesystem.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("path") {
                        put("type", "string")
                        put("description", "Absolute path to the file")
                    }
                }
                put("required", listOf("path"))
            }
        )
    )

    override suspend fun execute(args: String, proot: ProotManager): String {
        val json = Json { ignoreUnknownKeys = true }
        val obj = json.decodeFromString<JsonObject>(args)
        val path = obj["path"]?.jsonPrimitive?.content
            ?: return "Error: missing 'path' argument"

        return proot.executeCommand("cat \"$path\" 2>&1 || echo 'File not found'")
            .stdout
    }
}
