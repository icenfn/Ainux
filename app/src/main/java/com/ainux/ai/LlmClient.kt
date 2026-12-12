package com.ainux.ai

import com.ainux.data.entity.ModelConfigEntity
import dev.langchain4j.http.client.okhttp.OkHttpClientBuilder
import dev.langchain4j.model.chat.ChatModel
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

    fun chatModel(config: ModelConfigEntity, apiKey: String): ChatModel {
        val client = OkHttpClientBuilder()
            .connectTimeout(Duration.ofSeconds(30))
            .readTimeout(Duration.ofSeconds(120))
        return if (ModelProvider.of(config.provider).responsesApi) {
            OpenAiResponsesChatModel.builder()
                .httpClientBuilder(client)
                .baseUrl(config.baseUrl)
                .apiKey(apiKey)
                .modelName(config.modelName)
                .temperature(config.temperature)
                .build()
        } else {
            OpenAiChatModel.builder()
                .httpClientBuilder(client)
                .baseUrl(config.baseUrl)
                .apiKey(apiKey)
                .modelName(config.modelName)
                .temperature(config.temperature)
                .build()
        }
    }

    /** GET {baseUrl}/models, the list shape shared by the supported OpenAI-style providers. */
    suspend fun listModels(baseUrl: String, apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = baseUrl.trimEnd('/') + "/models"
            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $apiKey")
                .build()
            http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IllegalStateException("获取模型列表失败: ${response.code} $body")
                val json = JSONObject(body)
                val data = json.optJSONArray("data") ?: return@use emptyList()
                (0 until data.length()).mapNotNull { data.getJSONObject(it).optString("id").takeIf { id -> id.isNotBlank() } }
            }
        }
    }
}
