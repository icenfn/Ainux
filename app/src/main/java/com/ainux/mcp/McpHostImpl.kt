package com.ainux.mcp

import android.content.Context
import com.ainux.BuildConfig
import com.ainux.data.SettingsRepository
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
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * MCP server backed by the official modelcontextprotocol/kotlin-sdk, served over Ktor CIO with the
 * Streamable HTTP transport at `/mcp`. It runs in every build variant, binds 0.0.0.0 and requires
 * no authentication (see [McpHost]).
 */
class McpHostImpl(context: Context) : McpHost {

    private val settings = SettingsRepository.get(context)

    @Volatile
    private var engine: EmbeddedServer<*, *>? = null

    override val available: Boolean = true

    override val running: Boolean get() = engine != null

    override val port: Int get() = settings.mcpPort.value

    override val address: String? get() = if (running) addresses().firstOrNull() else null

    override fun addresses(): List<String> {
        val port = settings.mcpPort.value
        val result = linkedSetOf<String>()
        runCatching {
            NetworkInterface.getNetworkInterfaces().toList().forEach { nif ->
                nif.inetAddresses.toList().forEach { address ->
                    if (!address.isLoopbackAddress && address is Inet4Address) {
                        result += "http://${address.hostAddress}:$port$PATH"
                    }
                }
            }
        }
        if (result.isEmpty()) result += "http://127.0.0.1:$port$PATH"
        return result.toList()
    }

    override suspend fun start(tools: List<McpTool>): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            check(engine == null) { "MCP 服务已在运行" }
            val port = settings.mcpPort.value
            require(port in 1024..65535) { "端口必须在 1024-65535 之间" }
            val server = embeddedServer(CIO, port = port, host = "0.0.0.0") {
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
            addresses().first()
        }
    }

    override suspend fun stop() = withContext(Dispatchers.IO) {
        engine?.stop(gracePeriodMillis = 500, timeoutMillis = 2_000)
        engine = null
    }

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
        const val PATH = "/mcp"
    }
}
