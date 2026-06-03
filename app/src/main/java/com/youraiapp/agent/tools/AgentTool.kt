package com.youraiapp.agent.tools

import com.youraiapp.agent.models.ToolDefinition
import com.youraiapp.bridge.ProotManager

interface AgentTool {
    val name: String
    val definition: ToolDefinition
    suspend fun execute(args: String, proot: ProotManager): String
}
