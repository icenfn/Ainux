package com.ainux

import com.ainux.ai.ModelListKind
import com.ainux.ai.ModelProvider
import com.ainux.ai.ProviderKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The provider picker must match what LlmClient can actually build. */
class ModelProviderTest {

    @Test
    fun idsAreUnique() {
        val ids = ModelProvider.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.contains("openai_compatible"))
    }

    @Test
    fun ofReturnsTheRequestedProviderAndFallsBackToTheFirst() {
        assertEquals("deepseek", ModelProvider.of("deepseek").id)
        assertEquals(ModelProvider.all.first(), ModelProvider.of("does-not-exist"))
    }

    @Test
    fun everyProviderKindIsWiredByAtLeastOneProvider() {
        val wired = ModelProvider.all.filter { it.available }
        val kinds = wired.map { it.kind }.toSet()
        assertEquals(ProviderKind.entries.toSet(), kinds)
    }

    @Test
    fun unwiredProvidersAreMarkedAndExplainWhy() {
        val unwired = ModelProvider.all.filter { !it.available }
        assertTrue("the list must still show the langchain4j providers Ainux cannot talk to", unwired.isNotEmpty())
        unwired.forEach { provider ->
            assertTrue("${provider.id} needs a note", provider.note.isNotBlank())
            assertTrue(provider.displayLabel.endsWith("（未接入）"))
            assertEquals(ModelListKind.NONE, provider.listKind)
        }
    }

    @Test
    fun thePickerOnlyOffersProvidersAinuxCanTalkTo() {
        assertEquals(ModelProvider.all.filter { it.available }, ModelProvider.selectable)
        assertTrue(ModelProvider.selectable.none { !it.available })
        assertTrue(ModelProvider.selectable.isNotEmpty())
    }

    @Test
    fun onlyLocalProvidersWorkWithoutAKey() {
        val keyless = ModelProvider.all.filter { !it.requiresKey }.map { it.id }.toSet()
        assertEquals(setOf("ollama", "localai"), keyless)
    }

    @Test
    fun huggingFaceHasNoModelListEndpoint() {
        val huggingFace = ModelProvider.of("huggingface")
        assertEquals(ModelListKind.NONE, huggingFace.listKind)
        assertEquals("Access Token", huggingFace.keyLabel)
        assertEquals(ProviderKind.HUGGING_FACE, huggingFace.kind)
    }

    @Test
    fun openAiCompatiblePresetsUseTheChatClient() {
        listOf("deepseek", "moonshot", "groq", "openrouter", "together", "xai", "siliconflow", "volcengine", "minimax", "stepfun", "dashscope_compatible")
            .forEach { id ->
                val provider = ModelProvider.of(id)
                assertEquals(ProviderKind.OPENAI_CHAT, provider.kind)
                assertTrue(provider.available)
                assertTrue(provider.defaultBaseUrl.startsWith("https://"))
            }
        assertEquals(ProviderKind.OPENAI_RESPONSES, ModelProvider.of("openai_responses").kind)
    }

    @Test
    fun nativeProvidersUseTheirOwnClientsAndEndpoints() {
        assertEquals(ProviderKind.ANTHROPIC, ModelProvider.of("anthropic").kind)
        assertEquals(ModelListKind.ANTHROPIC, ModelProvider.of("anthropic").listKind)
        assertEquals(ProviderKind.MISTRAL, ModelProvider.of("mistral").kind)
        assertEquals(ProviderKind.OLLAMA, ModelProvider.of("ollama").kind)
        assertEquals(ModelListKind.OLLAMA, ModelProvider.of("ollama").listKind)
        assertEquals(ProviderKind.LOCAL_AI, ModelProvider.of("localai").kind)
        assertEquals(ProviderKind.ZHIPU, ModelProvider.of("zhipu").kind)
        assertEquals(ModelListKind.ZHIPU, ModelProvider.of("zhipu").listKind)
        // The Zhipu builder appends /api/paas/v4 itself, so the default must be the host root.
        assertEquals("https://open.bigmodel.cn/", ModelProvider.of("zhipu").defaultBaseUrl)
        assertFalse(ModelProvider.of("zhipu").defaultBaseUrl.contains("/api/paas/v4"))
    }
}
