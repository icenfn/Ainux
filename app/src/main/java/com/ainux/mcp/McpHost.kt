package com.ainux.mcp

import android.content.Context

/** A tool exposed both to the in-app AI and to external MCP clients. */
data class McpTool(
    val name: String,
    val description: String,
    val parameters: Map<String, String>,
    val handler: suspend (Map<String, Any>) -> String
)

/**
 * Host abstraction over the MCP server, backed by modelcontextprotocol/kotlin-sdk (see McpHostImpl).
 */
interface McpHost {
    /** false when no MCP server implementation is available in this build. */
    val available: Boolean
    val running: Boolean
    val address: String?
    suspend fun start(tools: List<McpTool>): Result<String>
    suspend fun stop()
}

object McpHostProvider {
    fun create(context: Context): McpHost = McpHostImpl(context)
}
