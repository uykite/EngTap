package com.engtap.app

import com.engtap.app.core.ai.GeminiNanoResponseParser
import com.engtap.app.data.local.entity.EntryType
import org.junit.Assert.assertEquals
import org.junit.Test

class GeminiNanoResponseParserTest {

    private val categories = listOf(
        "Политика и общество",
        "IT и технологии",
        "Сленг и мемы",
        "Общее"
    )

    @Test
    fun parseEnrichment_handlesMarkdownFencedJson() {
        val raw = """
            ```json
            {
              "category": "Сленг и мемы",
              "entryType": "SLANG",
              "explanation": "Разговорное выражение: быть в точку.",
              "grammar": "Используется без артикля после to be.",
              "examples": ["Your guess was spot on — Твоя догадка попала в точку"]
            }
            ```
        """.trimIndent()

        val res = GeminiNanoResponseParser.parseEnrichment(raw, categories)
        assertEquals("Сленг и мемы", res.suggestedCategoryName)
        assertEquals(EntryType.SLANG, res.suggestedEntryType)
        assertEquals("Разговорное выражение: быть в точку.", res.slangOrNuanceNote)
        assertEquals(1, res.generatedExamples.size)
    }

    @Test
    fun matchCategory_partialMatchAndGeneralFallback() {
        assertEquals("IT и технологии", GeminiNanoResponseParser.matchCategory("IT", categories))
        assertEquals("Общее", GeminiNanoResponseParser.matchCategory("Неизвестная тема", categories))
    }
}
