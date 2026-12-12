package com.ainux.mcp

import android.content.Context
import com.ainux.data.AinuxDatabase
import com.ainux.linux.LinuxManager
import dev.langchain4j.agent.tool.ToolSpecification
import dev.langchain4j.model.chat.request.json.JsonObjectSchema
import org.json.JSONObject
import java.io.File

/**
 * The built-in MCP tool registry. The same tools are served to external MCP clients (through
 * modelcontextprotocol/kotlin-sdk) and to the in-app AI through langchain4j tool calling.
 */
class AinuxTools(context: Context) {

    private val linux = LinuxManager.get(context)
    private val db = AinuxDatabase.get(context)

    val tools: List<McpTool> = listOf(
        McpTool(
            name = "run_command",
            description = "在当前运行的 Linux 中执行一条 shell 命令并返回输出",
            parameters = mapOf("command" to "要执行的 shell 命令"),
            handler = { args ->
                val command = args["command"]?.toString().orEmpty()
                if (command.isBlank()) return@McpTool "参数 command 为空"
                val instance = linux.running.value
                    ?: db.linuxDao().listAll().firstOrNull()
                    ?: return@McpTool "没有已安装的 Linux 实例"
                val prefix = if (linux.running.value == null) "[未启动，使用已安装实例 ${instance.name}]\n" else ""
                linux.runBatch(instance, command).fold(
                    { prefix + it },
                    { "执行失败: ${it.message}" }
                )
            }
        ),
        McpTool(
            name = "list_linux",
            description = "列出已安装的 Linux 实例",
            parameters = emptyMap(),
            handler = { installedJson() }
        ),
        McpTool(
            name = "start_linux",
            description = "启动指定 id 的 Linux 实例",
            parameters = mapOf("id" to "Linux 实例 id"),
            handler = { args ->
                val id = args["id"]?.toString()?.toLongOrNull()
                    ?: return@McpTool "参数 id 无效"
                val instance = db.linuxDao().get(id) ?: return@McpTool "未找到实例 $id"
                linux.start(instance).fold({ "已启动 ${instance.name}" }, { "启动失败: ${it.message}" })
            }
        ),
        McpTool(
            name = "stop_linux",
            description = "停止当前运行的 Linux 实例",
            parameters = emptyMap(),
            handler = {
                if (linux.running.value == null) "当前没有运行的实例" else {
                    linux.stop()
                    "已停止"
                }
            }
        ),
        McpTool(
            name = "linux_status",
            description = "查询当前 Linux 运行状态",
            parameters = emptyMap(),
            handler = {
                val running = linux.running.value
                if (running == null) "stopped" else "running: ${running.name} (id=${running.id})"
            }
        ),
        McpTool(
            name = "list_files",
            description = "列出正在运行的 Linux rootfs 中某个目录的内容",
            parameters = mapOf("path" to "rootfs 内的绝对路径，例如 /etc"),
            handler = { args ->
                val running = linux.running.value ?: return@McpTool "没有正在运行的 Linux 实例"
                val path = args["path"]?.toString() ?: "/"
                val dir = File(running.rootfsPath, path.trimStart('/'))
                if (!dir.exists()) return@McpTool "路径不存在: $path"
                dir.listFiles()?.joinToString("\n") { it.name } ?: "无法读取目录"
            }
        )
    )

    private suspend fun installedJson(): String {
        val list = db.linuxDao().listAll()
        if (list.isEmpty()) return "尚未安装任何 Linux 实例"
        return list.joinToString("\n") { "${it.id}\t${it.name}\t${it.distroName} ${it.version}" }
    }

    fun byName(name: String): McpTool? = tools.firstOrNull { it.name == name }

    /** langchain4j tool specifications for the in-app assistant. */
    fun specifications(): List<ToolSpecification> = tools.map { tool ->
        val schema = JsonObjectSchema.builder()
        tool.parameters.forEach { (name, description) -> schema.addStringProperty(name, description) }
        if (tool.parameters.isNotEmpty()) schema.required(tool.parameters.keys.toList())
        ToolSpecification.builder()
            .name(tool.name)
            .description(tool.description)
            .parameters(schema.build())
            .build()
    }

    suspend fun call(name: String, argumentsJson: String): String {
        val tool = byName(name) ?: return "未知工具: $name"
        val args = mutableMapOf<String, Any>()
        runCatching {
            val json = JSONObject(argumentsJson.ifBlank { "{}" })
            json.keys().forEach { key -> args[key] = json.get(key) }
        }
        return runCatching { tool.handler(args) }.getOrElse { "工具执行失败: ${it.message}" }
    }
}
