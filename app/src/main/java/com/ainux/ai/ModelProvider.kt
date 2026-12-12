package com.ainux.ai

/** API dialects Ainux can talk to. */
enum class ModelProvider(val id: String, val label: String, val defaultBaseUrl: String, val responsesApi: Boolean) {
    OPENAI_COMPATIBLE("openai_compatible", "OpenAI Compatible", "https://api.openai.com/v1", false),
    OPENAI_RESPONSES("openai_responses", "OpenAI Responses", "https://api.openai.com/v1", true),
    ZHIPU("zhipu", "Zhipu 智谱", "https://open.bigmodel.cn/api/paas/v4", false),
    DEEPSEEK("deepseek", "DeepSeek", "https://api.deepseek.com/v1", false);

    companion object {
        fun of(id: String): ModelProvider = entries.firstOrNull { it.id == id } ?: OPENAI_COMPATIBLE
    }
}
