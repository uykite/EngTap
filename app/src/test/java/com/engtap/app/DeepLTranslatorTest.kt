package com.engtap.app

import com.engtap.app.core.translation.DeepLTranslator
import org.junit.Assert.assertEquals
import org.junit.Test

class DeepLTranslatorTest {

    @Test
    fun resolveEndpoint_detectsFreeAndProKeys() {
        assertEquals(
            DeepLTranslator.FREE_ENDPOINT,
            DeepLTranslator.resolveEndpoint("abc-123-def:fx")
        )
        assertEquals(
            DeepLTranslator.FREE_ENDPOINT,
            DeepLTranslator.resolveEndpoint("  abc-123-def:FX  ")
        )
        assertEquals(
            DeepLTranslator.PRO_ENDPOINT,
            DeepLTranslator.resolveEndpoint("abc-123-def-pro-key")
        )
    }

    @Test
    fun parseTranslationResponse_extractsFirstTranslation() {
        val sampleJson = """
            {
              "translations": [
                {
                  "detected_source_language": "EN",
                  "text": "Этот твит в точку."
                }
              ]
            }
        """.trimIndent()
        assertEquals("Этот твит в точку.", DeepLTranslator.parseTranslationResponse(sampleJson))
    }

    @Test(expected = IllegalStateException::class)
    fun parseTranslationResponse_emptyArrayThrows() {
        DeepLTranslator.parseTranslationResponse("""{"translations": []}""")
    }
}
