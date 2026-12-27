package com.engtap.app.core.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import com.engtap.app.core.text.TextUtils
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import kotlin.math.hypot

/**
 * Pure Kotlin OCR hit-testing, tap-to-build sequential selection, & context extraction engine.
 */
object OcrSelectionEngine {

    private val sentenceBoundaryRegex = Regex("(?<=[.!?])\\s+")

    /**
     * Finds the word under ([x], [y]) using bounding box + touch tolerance.
     */
    fun findWordAtPoint(
        doc: OcrDocument,
        x: Float,
        y: Float,
        tolerancePx: Float = 18f
    ): OcrWord? {
        if (doc.blocks.isEmpty()) return null
        val directHits = doc.allWords.filter { it.box.contains(x, y) }
        return if (directHits.isNotEmpty()) {
            directHits.minByOrNull { it.box.area }
        } else {
            doc.allWords
                .filter { it.box.expanded(tolerancePx).contains(x, y) }
                .minByOrNull { distanceToBox(it.box, x, y) }
        }
    }

    /**
     * Toggles the tapped word in [currentSelection] and returns the updated list sorted in natural reading order.
     * Returns null if no word was tapped near ([x], [y]).
     */
    fun toggleWordAtPoint(
        doc: OcrDocument,
        currentSelection: List<OcrWord>,
        x: Float,
        y: Float,
        tolerancePx: Float = 18f
    ): List<OcrWord>? {
        val hit = findWordAtPoint(doc, x, y, tolerancePx) ?: return null
        val hitKey = wordKey(hit)
        val alreadySelected = currentSelection.any { wordKey(it) == hitKey }
        val updated = if (alreadySelected) {
            currentSelection.filterNot { wordKey(it) == hitKey }
        } else {
            currentSelection + hit
        }
        return updated.sortedWith(compareBy({ it.blockIndex }, { it.lineIndex }, { it.wordIndex }))
    }

    /**
     * Selects a single tapped word using bounding box + touch tolerance,
     * and attaches the surrounding sentence from the parent block as context.
     */
    fun selectAtPoint(
        doc: OcrDocument,
        x: Float,
        y: Float,
        tolerancePx: Float = 18f
    ): OcrSelectionResult? {
        val chosen = findWordAtPoint(doc, x, y, tolerancePx) ?: return null
        return buildSelectionResult(doc, listOf(chosen))
    }

    /**
     * Builds an [OcrSelectionResult] from any ordered set of selected [OcrWord]s.
     */
    fun buildSelectionResult(
        doc: OcrDocument,
        selectedWords: List<OcrWord>
    ): OcrSelectionResult? {
        if (selectedWords.isEmpty()) return null
        val ordered = selectedWords.sortedWith(compareBy({ it.blockIndex }, { it.lineIndex }, { it.wordIndex }))
        val text = if (ordered.size == 1) {
            TextUtils.cleanSelectedWord(ordered.first().text)
        } else {
            ordered.joinToString(" ") { it.text.trim() }
                .replace(Regex("\\s+"), " ")
                .trim()
        }
        if (text.isBlank()) return null

        val distinctBlocks = ordered.map { it.blockIndex }.distinct()
        val context = if (distinctBlocks.size == 1) {
            val block = doc.blocks.getOrNull(distinctBlocks.first())
            if (ordered.size == 1) {
                block?.let { extractContainingSentence(it, ordered.first()) }
                    ?.takeIf { !it.equals(text, ignoreCase = true) }
            } else {
                val blockText = block?.lines
                    ?.joinToString(" ") { it.text.trim() }
                    ?.replace(Regex("\\s+"), " ")
                    ?.trim()
                if (blockText != null &&
                    blockText.length > text.length + 4
                ) {
                    blockText
                } else {
                    null
                }
            }
        } else {
            null
        }

        return OcrSelectionResult(
            selectedText = text,
            contextSentence = context,
            highlightedRects = ordered.map { it.box }
        )
    }

    /**
     * Expands selection to all [OcrWord]s belonging to the sentence containing [anchorWord].
     */
    fun selectFullSentenceFor(doc: OcrDocument, anchorWord: OcrWord): List<OcrWord> {
        val block = doc.blocks.getOrNull(anchorWord.blockIndex) ?: return listOf(anchorWord)
        val flatWords = block.lines.flatMap { it.words }
        val anchorIdx = flatWords.indexOfFirst { wordKey(it) == wordKey(anchorWord) }
        if (anchorIdx < 0) return listOf(anchorWord)

        // Walk backward to the start of the sentence
        var start = anchorIdx
        while (start > 0) {
            val prev = flatWords[start - 1].text.trim()
            if (endsSentence(prev)) break
            start--
        }

        // Walk forward to the end of the sentence
        var end = anchorIdx
        while (end < flatWords.lastIndex) {
            val current = flatWords[end].text.trim()
            if (endsSentence(current)) break
            end++
        }

        return flatWords.subList(start, end + 1)
    }

    /**
     * Selects all words whose center lies inside [selectionRect] or that overlap it by >= 35%.
     */
    fun selectInRect(
        doc: OcrDocument,
        selectionRect: OcrRect
    ): OcrSelectionResult? {
        val norm = selectionRect.normalized()
        if (norm.width < 4f && norm.height < 4f) return null

        val selectedWords = doc.allWords.filter { word ->
            val insideCenter = norm.contains(word.box.centerX, word.box.centerY)
            val overlapRatio = if (word.box.area > 0f) {
                word.box.intersectionArea(norm) / word.box.area
            } else {
                0f
            }
            insideCenter || overlapRatio >= 0.35f
        }.sortedWith(compareBy({ it.blockIndex }, { it.lineIndex }, { it.wordIndex }))

        return buildSelectionResult(doc, selectedWords)
    }

    private fun endsSentence(wordText: String): Boolean {
        val trimmed = wordText.trimEnd('"', '\'', '”', '’', ')')
        return trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?")
    }

    private fun wordKey(word: OcrWord): Triple<Int, Int, Int> =
        Triple(word.blockIndex, word.lineIndex, word.wordIndex)

    private fun extractContainingSentence(block: OcrBlock, targetWord: OcrWord): String? {
        val normalizedBlock = block.lines
            .joinToString(" ") { it.text.trim() }
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalizedBlock.isBlank()) return null

        val sentences = normalizedBlock.split(sentenceBoundaryRegex)
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (sentences.size <= 1) return normalizedBlock

        val flatWords = block.lines.flatMap { it.words }
        val targetPos = flatWords.indexOfFirst {
            it.lineIndex == targetWord.lineIndex && it.wordIndex == targetWord.wordIndex
        }
        if (targetPos < 0) {
            return sentences.firstOrNull {
                it.contains(TextUtils.cleanSelectedWord(targetWord.text), ignoreCase = true)
            } ?: normalizedBlock
        }

        var cursor = 0
        for (i in 0 until targetPos) {
            cursor += flatWords[i].text.length + 1
        }

        var sentenceStart = 0
        for (sentence in sentences) {
            val idx = normalizedBlock.indexOf(sentence, startIndex = sentenceStart)
            if (idx >= 0) {
                val end = idx + sentence.length
                if (cursor in idx..end) {
                    return sentence
                }
                sentenceStart = end
            }
        }

        return sentences.firstOrNull {
            it.contains(TextUtils.cleanSelectedWord(targetWord.text), ignoreCase = true)
        } ?: normalizedBlock
    }

    private fun distanceToBox(box: OcrRect, x: Float, y: Float): Float {
        val dx = when {
            x < box.left -> box.left - x
            x > box.right -> x - box.right
            else -> 0f
        }
        val dy = when {
            y < box.top -> box.top - y
            y > box.bottom -> y - box.bottom
            else -> 0f
        }
        return hypot(dx, dy)
    }
}

/**
 * Android wrapper over bundled ML Kit Latin Text Recognition.
 * Includes dark-mode contrast preprocessing (inverting dark screenshots to crisp dark-on-light text)
 * for significantly higher accuracy on X Dark/Lights Out mode, memes, and images.
 */
class MlKitOcrRecognizer {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognize(bitmap: Bitmap): Result<OcrDocument> = runCatching {
        val isDark = isMostlyDark(bitmap)
        var tempInverted: Bitmap? = null
        try {
            val targetBitmap = if (isDark) {
                createInvertedHighContrastCopy(bitmap).also { tempInverted = it }
            } else {
                bitmap
            }
            val image = InputImage.fromBitmap(targetBitmap, 0)
            val result = recognizer.process(image).await()
            convertToDocument(result, bitmap.width, bitmap.height)
        } finally {
            tempInverted?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    fun close() {
        runCatching { recognizer.close() }
    }

    private fun isMostlyDark(bitmap: Bitmap): Boolean {
        val grid = 20
        val stepX = (bitmap.width / grid).coerceAtLeast(1)
        val stepY = (bitmap.height / grid).coerceAtLeast(1)
        var totalLum = 0.0
        var count = 0
        var y = stepY / 2
        while (y < bitmap.height) {
            var x = stepX / 2
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val lum = 0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)
                totalLum += lum
                count++
                x += stepX
            }
            y += stepY
        }
        return count > 0 && (totalLum / count) < 105.0
    }

    private fun createInvertedHighContrastCopy(source: Bitmap): Bitmap {
        val copy = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(copy)
        val contrast = 1.25f
        val offset = 255f - (contrast - 1f) * 128f
        val matrix = ColorMatrix(
            floatArrayOf(
                -contrast, 0f, 0f, 0f, offset,
                0f, -contrast, 0f, 0f, offset,
                0f, 0f, -contrast, 0f, offset,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return copy
    }

    private fun convertToDocument(result: Text, width: Int, height: Int): OcrDocument {
        val blocks = result.textBlocks.mapIndexedNotNull { blockIdx, block ->
            val blockBox = block.boundingBox ?: return@mapIndexedNotNull null
            val lines = block.lines.mapIndexedNotNull { lineIdx, line ->
                val lineBox = line.boundingBox ?: return@mapIndexedNotNull null
                val words = line.elements.mapIndexedNotNull { wordIdx, element ->
                    val elBox = element.boundingBox ?: return@mapIndexedNotNull null
                    val wordText = element.text.trim()
                    if (wordText.isBlank()) return@mapIndexedNotNull null
                    OcrWord(
                        text = wordText,
                        box = OcrRect(
                            left = elBox.left.toFloat(),
                            top = elBox.top.toFloat(),
                            right = elBox.right.toFloat(),
                            bottom = elBox.bottom.toFloat()
                        ),
                        blockIndex = blockIdx,
                        lineIndex = lineIdx,
                        wordIndex = wordIdx
                    )
                }
                if (words.isEmpty()) return@mapIndexedNotNull null
                OcrLine(
                    text = line.text,
                    box = OcrRect(
                        left = lineBox.left.toFloat(),
                        top = lineBox.top.toFloat(),
                        right = lineBox.right.toFloat(),
                        bottom = lineBox.bottom.toFloat()
                    ),
                    words = words
                )
            }
            if (lines.isEmpty()) return@mapIndexedNotNull null
            OcrBlock(
                text = block.text,
                box = OcrRect(
                    left = blockBox.left.toFloat(),
                    top = blockBox.top.toFloat(),
                    right = blockBox.right.toFloat(),
                    bottom = blockBox.bottom.toFloat()
                ),
                lines = lines
            )
        }
        return OcrDocument(imageWidth = width, imageHeight = height, blocks = blocks)
    }
}
