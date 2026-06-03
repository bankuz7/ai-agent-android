package com.youraiapp.agent.pipeline

import com.youraiapp.agent.models.ToolDefinition
import com.youraiapp.agent.models.ToolFunction
import com.youraiapp.agent.tools.AgentTool
import com.youraiapp.agent.tools.ShellTool
import com.youraiapp.agent.tools.FileReadTool
import com.youraiapp.agent.tools.WebFetchTool
import com.youraiapp.bridge.ProotManager

class ToolRegistry {

    private val tools: Map<String, AgentTool> = listOf(
        ShellTool(),
        FileReadTool(),
        WebFetchTool()
    ).associateBy { it.name }

    val definitions: List<ToolDefinition> get() = tools.values.map { it.definition }

    suspend fun execute(name: String, args: String, proot: ProotManager): String {
        val tool = tools[name] ?: return "Error: Unknown tool '$name'"
        return try {
            tool.execute(args, proot)
        } catch (e: Exception) {
            "Error executing $name: ${e.message}"
        }
    }
}
