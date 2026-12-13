package com.ainux.ai

/** Which langchain4j model implementation talks to a provider. */
enum class ProviderKind {
    OPENAI_CHAT,
    OPENAI_RESPONSES,
    ANTHROPIC,
    MISTRAL,
    OLLAMA,
    LOCAL_AI,
    HUGGING_FACE,
    ZHIPU
}

/** Which HTTP endpoint shape lists the models of a provider. */
enum class ModelListKind { OPENAI, ANTHROPIC, OLLAMA, ZHIPU, NONE }

/**
 * One entry of the model provider picker.
 *
 * [available] is false for the langchain4j providers Ainux does not wire up yet. They stay in [all]
 * so the list still mirrors langchain4j (and a stale saved config can still be recognised by
 * [LlmClient]), but only [selectable] entries are shown in the picker, so `（未接入）` never
 * reaches the UI.
 */
data class ModelProvider(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val kind: ProviderKind,
    val available: Boolean = true,
    val note: String = "",
    val listKind: ModelListKind = ModelListKind.OPENAI,
    val keyLabel: String = "API Key",
    val modelLabel: String = "模型名称",
    val requiresKey: Boolean = true
) {
    val displayLabel: String get() = if (available) label else "$label（未接入）"

    companion object {
        val all: List<ModelProvider> = listOf(
            // ---- wired providers ----
            ModelProvider("openai_compatible", "OpenAI Compatible", "https://api.openai.com/v1", ProviderKind.OPENAI_CHAT),
            ModelProvider("openai_responses", "OpenAI Responses", "https://api.openai.com/v1", ProviderKind.OPENAI_RESPONSES),
            ModelProvider("anthropic", "Anthropic", "https://api.anthropic.com/v1/", ProviderKind.ANTHROPIC, listKind = ModelListKind.ANTHROPIC),
            ModelProvider("mistral", "Mistral AI", "https://api.mistral.ai/v1", ProviderKind.MISTRAL),
            ModelProvider(
                "ollama", "Ollama", "http://localhost:11434", ProviderKind.OLLAMA,
                listKind = ModelListKind.OLLAMA, keyLabel = "API Key（本地一般留空）", requiresKey = false
            ),
            ModelProvider(
                "localai", "LocalAI", "http://localhost:8080/v1", ProviderKind.LOCAL_AI,
                keyLabel = "API Key（本地一般留空）", requiresKey = false
            ),
            ModelProvider(
                "huggingface", "Hugging Face", "https://router.huggingface.co/v1", ProviderKind.HUGGING_FACE,
                listKind = ModelListKind.NONE, keyLabel = "Access Token", modelLabel = "模型 ID"
            ),
            ModelProvider("zhipu", "Zhipu 智谱", "https://open.bigmodel.cn/", ProviderKind.ZHIPU, listKind = ModelListKind.ZHIPU),
            // OpenAI-compatible endpoints: same client, different defaults.
            ModelProvider("deepseek", "DeepSeek", "https://api.deepseek.com/v1", ProviderKind.OPENAI_CHAT),
            ModelProvider("moonshot", "Moonshot 月之暗面", "https://api.moonshot.cn/v1", ProviderKind.OPENAI_CHAT),
            ModelProvider("groq", "Groq", "https://api.groq.com/openai/v1", ProviderKind.OPENAI_CHAT),
            ModelProvider("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", ProviderKind.OPENAI_CHAT),
            ModelProvider("together", "Together AI", "https://api.together.xyz/v1", ProviderKind.OPENAI_CHAT),
            ModelProvider("xai", "xAI", "https://api.x.ai/v1", ProviderKind.OPENAI_CHAT),
            ModelProvider("siliconflow", "SiliconFlow 硅基流动", "https://api.siliconflow.cn/v1", ProviderKind.OPENAI_CHAT),
            ModelProvider("volcengine", "火山方舟", "https://ark.cn-beijing.volces.com/api/v3", ProviderKind.OPENAI_CHAT),
            ModelProvider("minimax", "MiniMax", "https://api.minimaxi.com/v1", ProviderKind.OPENAI_CHAT),
            ModelProvider("stepfun", "StepFun 阶跃星辰", "https://api.stepfun.com/v1", ProviderKind.OPENAI_CHAT),
            ModelProvider("dashscope_compatible", "DashScope 兼容模式", "https://dashscope.aliyuncs.com/compatible-mode/v1", ProviderKind.OPENAI_CHAT),

            // ---- listed for completeness, not wired yet ----
            ModelProvider(
                "google_ai_gemini", "Google AI Gemini", "https://generativelanguage.googleapis.com/v1beta",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "需要 google-ai 客户端，Android 端暂未接入"
            ),
            ModelProvider(
                "azure_open_ai", "Azure OpenAI", "https://<resource>.openai.azure.com/openai/deployments/<deployment>",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "需要 Azure 专用端点与 api-key 头，暂未接入"
            ),
            ModelProvider(
                "vertex_ai", "Vertex AI", "https://<region>-aiplatform.googleapis.com",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "需要 Google Cloud 服务账号凭证，暂未接入"
            ),
            ModelProvider(
                "vertex_ai_gemini", "Vertex AI Gemini", "https://<region>-aiplatform.googleapis.com",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "需要 Google Cloud 服务账号凭证，暂未接入"
            ),
            ModelProvider(
                "vertex_ai_anthropic", "Vertex AI Anthropic", "https://<region>-aiplatform.googleapis.com",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "需要 Google Cloud 服务账号凭证，暂未接入"
            ),
            ModelProvider(
                "bedrock", "Amazon Bedrock", "https://bedrock-runtime.<region>.amazonaws.com",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "需要 AWS 凭证与 SigV4 签名，暂未接入"
            ),
            ModelProvider(
                "oci_genai", "Oracle OCI GenAI", "https://inference.generativeai.<region>.oci.oraclecloud.com",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "需要 OCI 请求签名，暂未接入"
            ),
            ModelProvider(
                "cohere", "Cohere", "https://api.cohere.com/v2",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "需要 Cohere 客户端，暂未接入"
            ),
            ModelProvider(
                "jlama", "Jlama", "http://localhost:8080",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "需要本地 Jlama 运行时，暂未接入"
            ),
            ModelProvider(
                "openai_official", "OpenAI 官方", "https://api.openai.com/v1",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "与 OpenAI Compatible 重复，暂未接入"
            ),
            ModelProvider(
                "qianfan", "百度千帆", "https://qianfan.baidubce.com/v2",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "需要千帆专用鉴权，暂未接入"
            ),
            ModelProvider(
                "chatglm", "ChatGLM", "https://open.bigmodel.cn/api/paas/v4",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "与 Zhipu 智谱重复，暂未接入"
            ),
            ModelProvider(
                "dashscope", "DashScope 原生", "https://dashscope.aliyuncs.com/api/v1",
                ProviderKind.OPENAI_CHAT, available = false, listKind = ModelListKind.NONE,
                note = "需要 DashScope 原生协议，暂未接入；请改用兼容模式"
            )
        )

        /** Providers the app can actually talk to; the picker only ever shows these. */
        val selectable: List<ModelProvider> = all.filter { it.available }

        fun of(id: String): ModelProvider = all.firstOrNull { it.id == id } ?: all.first()
    }
}
