package com.ainux

import com.ainux.ai.ModelProvider
import com.ainux.linux.ArchiveExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelProviderTest {

    @Test
    fun providerLookupFallsBackToOpenAiCompatible() {
        assertEquals(ModelProvider.OPENAI_COMPATIBLE, ModelProvider.of("openai_compatible"))
        assertEquals(ModelProvider.ZHIPU, ModelProvider.of("zhipu"))
        assertEquals(ModelProvider.DEEPSEEK, ModelProvider.of("deepseek"))
        assertEquals(ModelProvider.OPENAI_COMPATIBLE, ModelProvider.of("unknown-provider"))
    }

    @Test
    fun onlyTheResponsesProviderUsesTheResponsesApi() {
        assertTrue(ModelProvider.OPENAI_RESPONSES.responsesApi)
        assertFalse(ModelProvider.OPENAI_COMPATIBLE.responsesApi)
        assertFalse(ModelProvider.ZHIPU.responsesApi)
        assertFalse(ModelProvider.DEEPSEEK.responsesApi)
    }

    @Test
    fun defaultBaseUrlsAreSet() {
        ModelProvider.entries.forEach { assertTrue(it.defaultBaseUrl.startsWith("https://")) }
    }
}

class ArchiveExtractorTest {

    @Test
    fun compressionIsDetectedFromTheFileName() {
        assertEquals("gz", ArchiveExtractor.compressionOf("alpine-minirootfs.tar.gz"))
        assertEquals("xz", ArchiveExtractor.compressionOf("ubuntu.tar.xz"))
        assertEquals("none", ArchiveExtractor.compressionOf("rootfs.tar"))
    }
}
