package com.engtap.app

import com.engtap.app.core.text.TextUtils
import com.engtap.app.data.local.entity.EntryType
import org.junit.Assert.assertEquals
import org.junit.Test

class TextUtilsTest {

    @Test
    fun normalizeText_stripsEdgePunctuationAndLowercases() {
        assertEquals("breakthrough", TextUtils.normalizeText("  \"Breakthrough!\"  "))
        assertEquals("don't", TextUtils.normalizeText("Don't,"))
        assertEquals("well-known", TextUtils.normalizeText("Well-Known."))
        assertEquals("spot on", TextUtils.normalizeText("  Spot   on!! "))
    }

    @Test
    fun detectEntryType_classifiesWordsPhrasesAndSentences() {
        assertEquals(EntryType.WORD, TextUtils.detectEntryType("serendipity"))
        assertEquals(EntryType.PHRASE, TextUtils.detectEntryType("spot on"))
        assertEquals(EntryType.PHRASE, TextUtils.detectEntryType("call it a day"))
        assertEquals(EntryType.SENTENCE, TextUtils.detectEntryType("That makes sense."))
        assertEquals(
            EntryType.SENTENCE,
            TextUtils.detectEntryType("This new model actually runs locally on the phone")
        )
    }
}
