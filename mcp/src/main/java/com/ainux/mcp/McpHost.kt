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
 *
 * The server is public on the local network: there is no token, because the tools only touch the
 * Linux instances of this device and the transport is plain HTTP. Anyone on the same network can
 * drive the CLI, so the settings sheet shows the bound addresses and the port explicitly.
 */
interface McpHost {
    /** false when no MCP server implementation is available in this build. */
    val available: Boolean
    val running: Boolean
    val port: Int
    /** Primary endpoint, or null when the server is not running. */
    val address: String?
    /** Every reachable endpoint (one per non-loopback IPv4 address). */
    fun addresses(): List<String>
    suspend fun start(tools: List<McpTool>): Result<String>
    suspend fun stop()
}

object McpHostProvider {
    fun create(context: Context): McpHost = McpHostImpl(context)
}
