package com.engtap.app.core.ocr

import kotlin.math.max
import kotlin.math.min

data class OcrRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val width: Float get() = max(0f, right - left)
    val height: Float get() = max(0f, bottom - top)
    val area: Float get() = width * height

    fun normalized(): OcrRect = OcrRect(
        left = min(left, right),
        top = min(top, bottom),
        right = max(left, right),
        bottom = max(top, bottom)
    )

    fun expanded(padding: Float): OcrRect = OcrRect(
        left = left - padding,
        top = top - padding,
        right = right + padding,
        bottom = bottom + padding
    )

    fun contains(x: Float, y: Float): Boolean =
        x in left..right && y in top..bottom

    fun intersectionArea(other: OcrRect): Float {
        val iw = max(0f, min(right, other.right) - max(left, other.left))
        val ih = max(0f, min(bottom, other.bottom) - max(top, other.top))
        return iw * ih
    }
}

data class OcrWord(
    val text: String,
    val box: OcrRect,
    val blockIndex: Int,
    val lineIndex: Int,
    val wordIndex: Int
)

data class OcrLine(
    val text: String,
    val box: OcrRect,
    val words: List<OcrWord>
)

data class OcrBlock(
    val text: String,
    val box: OcrRect,
    val lines: List<OcrLine>
)

data class OcrDocument(
    val imageWidth: Int,
    val imageHeight: Int,
    val blocks: List<OcrBlock>
) {
    val allWords: List<OcrWord> by lazy {
        blocks.flatMap { block -> block.lines.flatMap { line -> line.words } }
    }
}

data class OcrSelectionResult(
    val selectedText: String,
    val contextSentence: String?,
    val highlightedRects: List<OcrRect>
)
