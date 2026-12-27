package com.engtap.app

import com.engtap.app.core.translation.GoogleTranslateClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleTranslateClientTest {

    @Test
    fun parseResponse_joinsMultiSegmentTranslationAndExtractsAlternatives() {
        val sampleJson = """
            [
              [
                ["Привет, ", "Hello, ", null, null, 1],
                ["мир!", "world!", null, null, 1]
              ],
              [
                ["noun", ["приветствие", "здравствуйте", "алло"], []],
                ["interjection", ["привет!", "эй"], []]
              ]
            ]
        """.trimIndent()

        val parsed = GoogleTranslateClient.parseResponse(sampleJson)
        assertEquals("Привет, мир!", parsed.primaryTranslation)
        assertEquals(2, parsed.alternatives.size)
        assertTrue(parsed.alternatives[0].startsWith("сущ.:"))
        assertTrue(parsed.alternatives[1].startsWith("межд.:"))
    }

    @Test
    fun parseResponse_singleWordWithoutDictionary() {
        val sampleJson = """
            [
              [["дружелюбный", "friendly", null, null, 1]]
            ]
        """.trimIndent()

        val parsed = GoogleTranslateClient.parseResponse(sampleJson)
        assertEquals("дружелюбный", parsed.primaryTranslation)
        assertTrue(parsed.alternatives.isEmpty())
    }
}
