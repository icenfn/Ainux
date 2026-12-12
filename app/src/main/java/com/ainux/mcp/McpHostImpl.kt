package com.ainux.mcp

import android.content.Context
import com.ainux.BuildConfig
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.mcpStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * MCP server backed by the official modelcontextprotocol/kotlin-sdk, served over Ktor CIO with the
 * Streamable HTTP transport at `/mcp`. It runs in every build variant.
 */
class McpHostImpl(context: Context) : McpHost {

    @Volatile
    private var engine: EmbeddedServer<*, *>? = null

    override val available: Boolean = true

    override val running: Boolean get() = engine != null

    override val address: String? get() = if (running) endpoint() else null

    override suspend fun start(tools: List<McpTool>): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            check(engine == null) { "MCP 服务已在运行" }
            val server = embeddedServer(CIO, port = PORT, host = "0.0.0.0") {
                mcpStreamableHttp(path = PATH) {
                    Server(
                        serverInfo = Implementation(name = "Ainux", version = BuildConfig.VERSION_NAME),
                        options = ServerOptions(
                            capabilities = ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = true))
                        )
                    ) {
                        tools.forEach { register(it) }
                    }
                }
            }
            server.start(wait = false)
            engine = server
            endpoint()
        }
    }

    override suspend fun stop() = withContext(Dispatchers.IO) {
        engine?.stop(gracePeriodMillis = 500, timeoutMillis = 2_000)
        engine = null
    }

    private fun endpoint(): String = "http://<设备IP>:$PORT$PATH"

    private fun Server.register(tool: McpTool) {
        val properties = buildJsonObject {
            tool.parameters.forEach { (name, description) ->
                put(name, buildJsonObject {
                    put("type", JsonPrimitive("string"))
                    put("description", JsonPrimitive(description))
                })
            }
        }
        addTool(
            name = tool.name,
            description = tool.description,
            inputSchema = ToolSchema(properties = properties, required = tool.parameters.keys.toList())
        ) { request ->
            val args = request.arguments?.mapValues { (_, value) ->
                (value as? JsonPrimitive)?.content ?: value.toString()
            } ?: emptyMap()
            val output = runCatching { tool.handler(args) }
                .getOrElse { "工具执行失败: ${it.message}" }
            CallToolResult(content = listOf(TextContent(output)), isError = false)
        }
    }

    private companion object {
        const val PORT = 8080
        const val PATH = "/mcp"
    }
}
