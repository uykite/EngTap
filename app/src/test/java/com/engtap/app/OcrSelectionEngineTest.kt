package com.engtap.app

import com.engtap.app.core.ocr.OcrBlock
import com.engtap.app.core.ocr.OcrDocument
import com.engtap.app.core.ocr.OcrLine
import com.engtap.app.core.ocr.OcrRect
import com.engtap.app.core.ocr.OcrSelectionEngine
import com.engtap.app.core.ocr.OcrWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OcrSelectionEngineTest {

    private fun buildSampleDoc(): OcrDocument {
        val line1Words = listOf(
            OcrWord("This", OcrRect(10f, 100f, 70f, 140f), 0, 0, 0),
            OcrWord("tweet", OcrRect(80f, 100f, 160f, 140f), 0, 0, 1),
            OcrWord("is", OcrRect(170f, 100f, 200f, 140f), 0, 0, 2),
            OcrWord("insanely", OcrRect(210f, 100f, 320f, 140f), 0, 0, 3),
            OcrWord("accurate.", OcrRect(330f, 100f, 450f, 140f), 0, 0, 4)
        )
        val line2Words = listOf(
            OcrWord("Hard", OcrRect(10f, 160f, 80f, 200f), 0, 1, 0),
            OcrWord("to", OcrRect(90f, 160f, 120f, 200f), 0, 1, 1),
            OcrWord("disagree!", OcrRect(130f, 160f, 250f, 200f), 0, 1, 2)
        )
        val line1 = OcrLine("This tweet is insanely accurate.", OcrRect(10f, 100f, 450f, 140f), line1Words)
        val line2 = OcrLine("Hard to disagree!", OcrRect(10f, 160f, 250f, 200f), line2Words)
        val block = OcrBlock(
            text = "This tweet is insanely accurate.\nHard to disagree!",
            box = OcrRect(10f, 100f, 450f, 200f),
            lines = listOf(line1, line2)
        )
        return OcrDocument(imageWidth = 1080, imageHeight = 2400, blocks = listOf(block))
    }

    @Test
    fun selectAtPoint_directTap_extractsWordAndSurroundingSentence() {
        val doc = buildSampleDoc()
        val result = OcrSelectionEngine.selectAtPoint(doc, x = 250f, y = 120f, tolerancePx = 12f)
        assertNotNull(result)
        assertEquals("insanely", result!!.selectedText)
        assertEquals("This tweet is insanely accurate.", result.contextSentence)
        assertEquals(1, result.highlightedRects.size)
    }

    @Test
    fun selectAtPoint_withTolerance_hitsNearestWord() {
        val doc = buildSampleDoc()
        val result = OcrSelectionEngine.selectAtPoint(doc, x = 258f, y = 180f, tolerancePx = 16f)
        assertNotNull(result)
        assertEquals("disagree", result!!.selectedText)
        assertEquals("Hard to disagree!", result.contextSentence)
    }

    @Test
    fun selectAtPoint_emptySpace_returnsNull() {
        val doc = buildSampleDoc()
        val result = OcrSelectionEngine.selectAtPoint(doc, x = 900f, y = 900f, tolerancePx = 20f)
        assertNull(result)
    }

    @Test
    fun selectInRect_dragSelection_preservesReadingOrderAndContext() {
        val doc = buildSampleDoc()
        // Drag over "insanely accurate."
        val selection = OcrSelectionEngine.selectInRect(
            doc = doc,
            selectionRect = OcrRect(205f, 95f, 460f, 145f)
        )
        assertNotNull(selection)
        assertEquals("insanely accurate.", selection!!.selectedText)
        assertEquals("This tweet is insanely accurate. Hard to disagree!", selection.contextSentence)
        assertEquals(2, selection.highlightedRects.size)
    }

    @Test
    fun selectInRect_reverseDragCoordinates_stillSelectsWords() {
        val doc = buildSampleDoc()
        val selection = OcrSelectionEngine.selectInRect(
            doc = doc,
            selectionRect = OcrRect(255f, 205f, 5f, 155f)
        )
        assertNotNull(selection)
        assertEquals("Hard to disagree!", selection!!.selectedText)
        assertEquals(3, selection.highlightedRects.size)
    }

    @Test
    fun toggleWordAtPoint_buildsSentenceInReadingOrderAndUntoggles() {
        val doc = buildSampleDoc()
        // Tap "accurate." first, then "insanely" out of order
        val first = OcrSelectionEngine.toggleWordAtPoint(doc, emptyList(), x = 390f, y = 120f)
        assertNotNull(first)
        assertEquals(1, first!!.size)

        val second = OcrSelectionEngine.toggleWordAtPoint(doc, first, x = 250f, y = 120f)
        assertNotNull(second)
        val built = OcrSelectionEngine.buildSelectionResult(doc, second!!)
        assertNotNull(built)
        assertEquals("insanely accurate.", built!!.selectedText)

        // Tap "accurate." again to remove it
        val afterUntoggle = OcrSelectionEngine.toggleWordAtPoint(doc, second, x = 390f, y = 120f)
        assertNotNull(afterUntoggle)
        assertEquals(1, afterUntoggle!!.size)
        assertEquals("insanely", OcrSelectionEngine.buildSelectionResult(doc, afterUntoggle)!!.selectedText)
    }

    @Test
    fun selectFullSentenceFor_selectsOnlyContainingSentence() {
        val doc = buildSampleDoc()
        val anchor = OcrSelectionEngine.findWordAtPoint(doc, x = 100f, y = 180f)!!
        val sentenceWords = OcrSelectionEngine.selectFullSentenceFor(doc, anchor)
        val result = OcrSelectionEngine.buildSelectionResult(doc, sentenceWords)
        assertNotNull(result)
        assertEquals("Hard to disagree!", result!!.selectedText)
    }
}
