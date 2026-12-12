package com.ainux.ai

import com.ainux.data.entity.ModelConfigEntity
import dev.langchain4j.community.model.zhipu.ZhipuAiChatModel
import dev.langchain4j.http.client.okhttp.OkHttpClientBuilder
import dev.langchain4j.model.anthropic.AnthropicChatModel
import dev.langchain4j.model.chat.ChatModel
import dev.langchain4j.model.huggingface.HuggingFaceChatModel
import dev.langchain4j.model.localai.LocalAiChatModel
import dev.langchain4j.model.mistralai.MistralAiChatModel
import dev.langchain4j.model.ollama.OllamaChatModel
import dev.langchain4j.model.openai.OpenAiChatModel
import dev.langchain4j.model.openai.OpenAiResponsesChatModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.Duration

/** Builds langchain4j chat models and queries the provider model list. */
class LlmClient {

    private val http = OkHttpClient()
    private val readTimeout: Duration = Duration.ofSeconds(120)

    private fun client(): OkHttpClientBuilder = OkHttpClientBuilder()
        .connectTimeout(Duration.ofSeconds(30))
        .readTimeout(readTimeout)

    /**
     * Builds the chat model for a saved configuration. Providers that are listed but not wired
     * throw instead of silently falling back to the OpenAI client.
     */
    fun chatModel(config: ModelConfigEntity, apiKey: String): ChatModel {
        val provider = ModelProvider.of(config.provider)
        if (!provider.available) throw IllegalStateException("${provider.label} 暂未接入：${provider.note}")
        return when (provider.kind) {
            ProviderKind.OPENAI_CHAT -> OpenAiChatModel.builder()
                .httpClientBuilder(client())
                .baseUrl(config.baseUrl)
                .apiKey(apiKey)
                .modelName(config.modelName)
                .temperature(config.temperature)
                .build()

            ProviderKind.OPENAI_RESPONSES -> OpenAiResponsesChatModel.builder()
                .httpClientBuilder(client())
                .baseUrl(config.baseUrl)
                .apiKey(apiKey)
                .modelName(config.modelName)
                .temperature(config.temperature)
                .build()

            ProviderKind.ANTHROPIC -> AnthropicChatModel.builder()
                .httpClientBuilder(client())
                .baseUrl(config.baseUrl)
                .apiKey(apiKey)
                .modelName(config.modelName)
                .temperature(config.temperature)
                .timeout(readTimeout)
                .build()

            ProviderKind.MISTRAL -> MistralAiChatModel.builder()
                .httpClientBuilder(client())
                .baseUrl(config.baseUrl)
                .apiKey(apiKey)
                .modelName(config.modelName)
                .temperature(config.temperature)
                .timeout(readTimeout)
                .build()

            ProviderKind.OLLAMA -> {
                // The Ollama builder setters return the base builder type, so keep a local variable.
                val builder = OllamaChatModel.builder()
                builder.baseUrl(config.baseUrl)
                builder.modelName(config.modelName)
                builder.temperature(config.temperature)
                builder.httpClientBuilder(client())
                builder.timeout(readTimeout)
                builder.build()
            }

            ProviderKind.LOCAL_AI -> LocalAiChatModel.builder()
                .baseUrl(config.baseUrl)
                .modelName(config.modelName)
                .temperature(config.temperature)
                .timeout(readTimeout)
                .build()

            ProviderKind.HUGGING_FACE -> HuggingFaceChatModel.builder()
                .baseUrl(config.baseUrl)
                .accessToken(apiKey)
                .modelId(config.modelName)
                .temperature(config.temperature)
                .timeout(readTimeout)
                .build()

            ProviderKind.ZHIPU -> ZhipuAiChatModel.builder()
                .baseUrl(config.baseUrl)
                .apiKey(apiKey)
                .model(config.modelName)
                .temperature(config.temperature)
                .build()
        }
    }

    /** Asks the provider for its model list; the endpoint shape depends on [ModelProvider.listKind]. */
    suspend fun listModels(provider: ModelProvider, baseUrl: String, apiKey: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (provider.listKind) {
                    ModelListKind.OPENAI -> {
                        val data = JSONObject(get(baseUrl.trimEnd('/') + "/models", bearer(apiKey)))
                            .optJSONArray("data")
                        (0 until (data?.length() ?: 0))
                            .mapNotNull { data!!.getJSONObject(it).optString("id").takeIf { id -> id.isNotBlank() } }
                    }

                    ModelListKind.ANTHROPIC -> {
                        val body = get(
                            baseUrl.trimEnd('/') + "/models",
                            listOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01")
                        )
                        val data = JSONObject(body).optJSONArray("data")
                        (0 until (data?.length() ?: 0))
                            .mapNotNull { data!!.getJSONObject(it).optString("id").takeIf { id -> id.isNotBlank() } }
                    }

                    ModelListKind.OLLAMA -> {
                        val models = JSONObject(get(ollamaRoot(baseUrl) + "/api/tags", emptyList()))
                            .optJSONArray("models")
                        (0 until (models?.length() ?: 0))
                            .mapNotNull { models!!.getJSONObject(it).optString("name").takeIf { it.isNotBlank() } }
                    }

                    ModelListKind.ZHIPU -> {
                        val data = JSONObject(get(zhipuRoot(baseUrl) + "/api/paas/v4/models", bearer(apiKey)))
                            .optJSONArray("data")
                        (0 until (data?.length() ?: 0))
                            .mapNotNull { data!!.getJSONObject(it).optString("id").takeIf { id -> id.isNotBlank() } }
                    }

                    ModelListKind.NONE ->
                        throw IllegalStateException("${provider.label} 没有可用的模型列表接口，请手动填写${provider.modelLabel}")
                }
            }
        }

    private fun bearer(apiKey: String): List<Pair<String, String>> =
        if (apiKey.isBlank()) emptyList() else listOf("Authorization" to "Bearer $apiKey")

    private fun get(url: String, headers: List<Pair<String, String>>): String {
        val builder = Request.Builder().url(url)
        headers.forEach { (name, value) -> builder.addHeader(name, value) }
        http.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("获取模型列表失败: ${response.code} $body")
            return body
        }
    }

    /** Ollama's native API lives at the host root, the OpenAI-compatible one under /v1. */
    private fun ollamaRoot(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return if (trimmed.endsWith("/v1")) trimmed.removeSuffix("/v1") else trimmed
    }

    /** The Zhipu builder wants the host root and appends /api/paas/v4 itself. */
    private fun zhipuRoot(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        val root = trimmed.removeSuffix("/api/paas/v4")
        return root.ifBlank { "https://open.bigmodel.cn" }
    }
}
