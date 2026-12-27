package com.engtap.app

import com.engtap.app.core.ocr.AccessibilityTextNode
import com.engtap.app.core.ocr.OcrBlock
import com.engtap.app.core.ocr.OcrDocument
import com.engtap.app.core.ocr.OcrLine
import com.engtap.app.core.ocr.OcrRect
import com.engtap.app.core.ocr.OcrTextCorrector
import com.engtap.app.core.ocr.OcrWord
import org.junit.Assert.assertEquals
import org.junit.Test

class OcrTextCorrectorTest {

    @Test
    fun reconcile_fixesTriendlyToFriendly() {
        val w1 = OcrWord("Super", OcrRect(10f, 100f, 120f, 140f), 0, 0, 0)
        val w2 = OcrWord("triendly", OcrRect(130f, 100f, 260f, 140f), 0, 0, 1)
        val w3 = OcrWord("UI!", OcrRect(270f, 100f, 320f, 140f), 0, 0, 2)
        val doc = OcrDocument(
            imageWidth = 1080,
            imageHeight = 2400,
            blocks = listOf(
                OcrBlock(
                    text = "Super triendly UI!",
                    box = OcrRect(10f, 100f, 320f, 140f),
                    lines = listOf(OcrLine("Super triendly UI!", OcrRect(10f, 100f, 320f, 140f), listOf(w1, w2, w3)))
                )
            )
        )
        val nodes = listOf(
            AccessibilityTextNode(
                text = "Super friendly UI!",
                bounds = OcrRect(0f, 80f, 400f, 160f)
            )
        )

        val fixed = OcrTextCorrector.reconcile(doc, nodes)
        assertEquals("friendly", fixed.allWords[1].text)
        assertEquals("Super friendly UI!", fixed.blocks.first().lines.first().text)
    }

    @Test
    fun reconcile_fixesZeroToOAndOneToL() {
        val w1 = OcrWord("l0cal", OcrRect(20f, 200f, 140f, 240f), 0, 0, 0)
        val doc = OcrDocument(
            imageWidth = 1080,
            imageHeight = 2400,
            blocks = listOf(
                OcrBlock(
                    text = "l0cal",
                    box = OcrRect(20f, 200f, 140f, 240f),
                    lines = listOf(OcrLine("l0cal", OcrRect(20f, 200f, 140f, 240f), listOf(w1)))
                )
            )
        )
        val nodes = listOf(
            AccessibilityTextNode(
                text = "local model runs fast",
                bounds = OcrRect(0f, 180f, 600f, 260f)
            )
        )

        val fixed = OcrTextCorrector.reconcile(doc, nodes)
        assertEquals("local", fixed.allWords[0].text)
    }

    @Test
    fun reconcile_doesNotRewriteUnrelatedWords() {
        val w1 = OcrWord("quantum", OcrRect(20f, 200f, 160f, 240f), 0, 0, 0)
        val doc = OcrDocument(
            imageWidth = 1080,
            imageHeight = 2400,
            blocks = listOf(
                OcrBlock(
                    text = "quantum",
                    box = OcrRect(20f, 200f, 160f, 240f),
                    lines = listOf(OcrLine("quantum", OcrRect(20f, 200f, 160f, 240f), listOf(w1)))
                )
            )
        )
        val nodes = listOf(
            AccessibilityTextNode(
                text = "Subscribe to newsletter",
                bounds = OcrRect(0f, 180f, 600f, 260f)
            )
        )

        val fixed = OcrTextCorrector.reconcile(doc, nodes)
        assertEquals("quantum", fixed.allWords[0].text)
    }
}
