package com.ainux.ai

import android.content.Context
import com.ainux.data.AinuxDatabase
import com.ainux.data.SecurePrefs
import com.ainux.data.entity.MessageEntity
import com.ainux.mcp.AinuxTools
import dev.langchain4j.data.message.AiMessage
import dev.langchain4j.data.message.ChatMessage
import dev.langchain4j.data.message.SystemMessage
import dev.langchain4j.data.message.ToolExecutionResultMessage
import dev.langchain4j.data.message.UserMessage
import dev.langchain4j.kotlin.model.chat.request.chatRequest
import dev.langchain4j.model.chat.request.ChatRequest

class AiRepository(context: Context) {

    private val db = AinuxDatabase.get(context)
    private val secure = SecurePrefs.get(context)
    private val llm = LlmClient()
    private val tools = AinuxTools(context)

    private val systemPrompt = """
        你是 Ainux 的终端助手，运行在 Android 设备上，可以通过内置 MCP 工具操作命令行和 Linux 实例。
        需要执行命令、查看文件、启动或停止 Linux 时，请调用工具而不是猜测结果。
        回答简洁，代码与命令使用代码块。
    """.trimIndent()

    suspend fun send(conversationId: Long, userText: String): Result<String> = runCatching {
        db.messageDao().insert(MessageEntity(conversationId = conversationId, role = ROLE_USER, content = userText))
        db.conversationDao().touch(conversationId)

        val config = db.modelConfigDao().active() ?: throw IllegalStateException("请先在「设置 > AI > 模型配置」中配置并启用模型")
        val provider = ModelProvider.of(config.provider)
        val apiKey = secure.apiKey(config.id)
        if (provider.requiresKey && apiKey.isBlank()) throw IllegalStateException("未填写该模型的 ${provider.keyLabel}")
        val model = llm.chatModel(config, apiKey)

        val history = db.messageDao().listByConversation(conversationId)
            .filter { it.role == ROLE_USER || it.role == ROLE_ASSISTANT }
            .takeLast(20)
        val messages = mutableListOf<ChatMessage>(SystemMessage.from(systemPrompt))
        history.forEach { message ->
            when (message.role) {
                ROLE_USER -> messages += UserMessage.from(message.content)
                ROLE_ASSISTANT -> messages += AiMessage(message.content)
            }
        }

        var answer = ""
        var rounds = 0
        var useTools = true
        while (rounds < 6) {
            rounds++
            val request = ChatRequest.builder()
                .messages(messages)
                .apply { if (useTools) toolSpecifications(tools.specifications()) }
                .build()
            val aiMessage = try {
                model.chat(request).aiMessage()
            } catch (error: Exception) {
                // Not every provider accepts tool specifications; retry once as plain chat.
                if (!useTools) throw error
                useTools = false
                continue
            }
            if (!aiMessage.hasToolExecutionRequests()) {
                answer = aiMessage.text().orEmpty()
                break
            }
            messages += aiMessage
            for (call in aiMessage.toolExecutionRequests()) {
                val output = tools.call(call.name(), call.arguments() ?: "{}")
                db.messageDao().insert(
                    MessageEntity(
                        conversationId = conversationId,
                        role = ROLE_TOOL,
                        content = output.take(4000),
                        toolName = call.name()
                    )
                )
                messages += ToolExecutionResultMessage.from(call, output)
            }
        }
        if (answer.isBlank()) answer = "（工具调用未产生最终回答）"
        db.messageDao().insert(MessageEntity(conversationId = conversationId, role = ROLE_ASSISTANT, content = answer))
        db.conversationDao().touch(conversationId)
        answer
    }

    /** True when a model is configured, enabled and usable (keyless providers need no key). */
    suspend fun hasActiveModel(): Boolean = runCatching {
        val config = db.modelConfigDao().active() ?: return@runCatching false
        val provider = ModelProvider.of(config.provider)
        provider.available && (!provider.requiresKey || secure.apiKey(config.id).isNotBlank())
    }.getOrDefault(false)

    /** Natural language to a single shell command, used by the terminal input box. */
    suspend fun toCommand(naturalLanguage: String): Result<String> = runCatching {
        val config = db.modelConfigDao().active() ?: throw IllegalStateException("未配置模型")
        val provider = ModelProvider.of(config.provider)
        val apiKey = secure.apiKey(config.id)
        if (provider.requiresKey && apiKey.isBlank()) throw IllegalStateException("未填写 ${provider.keyLabel}")
        val model = llm.chatModel(config, apiKey)
        // langchain4j-kotlin request DSL
        val request = chatRequest {
            messages(
                listOf(
                    SystemMessage.from("把用户的中文描述转换成一条可以直接在 Linux shell 里执行的命令。只输出命令本身，不要解释，不要代码块标记。"),
                    UserMessage.from(naturalLanguage)
                )
            )
        }
        model.chat(request).aiMessage().text().orEmpty()
            .removeSurrounding("```")
            .replace("bash", "")
            .replace("sh", "")
            .trim()
    }

    companion object {
        const val ROLE_USER = "user"
        const val ROLE_ASSISTANT = "assistant"
        const val ROLE_SYSTEM = "system"
        const val ROLE_TOOL = "tool"
    }
}
