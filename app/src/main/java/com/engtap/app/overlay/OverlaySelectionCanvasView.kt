package com.engtap.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.engtap.app.core.ocr.OcrDocument
import com.engtap.app.core.ocr.OcrRect
import com.engtap.app.core.ocr.OcrSelectionEngine
import com.engtap.app.core.ocr.OcrSelectionResult
import com.engtap.app.core.ocr.OcrWord
import kotlin.math.min

/**
 * Full-screen Tap-to-Build OCR canvas:
 * - Draws frozen screenshot with accurate aspect-fit [destRect]
 * - Shows subtle outlines around detected words
 * - Tap any word to toggle it in/out of the active phrase/sentence selection
 * - Automatically keeps selected words ordered in natural reading order
 * - Tapping empty space leaves the current selection intact (no accidental wipes!)
 */
class OverlaySelectionCanvasView(
    context: Context,
    private val onSelectionChanged: (result: OcrSelectionResult?, selectedCount: Int, anchorWord: OcrWord?) -> Unit
) : View(context) {

    private var screenshotBitmap: Bitmap? = null
    private var ocrDocument: OcrDocument? = null
    private var selectedWords: List<OcrWord> = emptyList()
    private var lastAnchorWord: OcrWord? = null

    private val destRect = RectF()
    private val tmpRect = RectF()
    private val density = context.resources.displayMetrics.density

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val scrimPaint = Paint().apply {
        color = Color.argb(105, 6, 10, 14)
        style = Paint.Style.FILL
    }
    private val wordHintFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(18, 255, 255, 255)
        style = Paint.Style.FILL
    }
    private val wordHintStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(55, 148, 163, 184)
        style = Paint.Style.STROKE
        strokeWidth = 0.9f * density
    }
    private val highlightFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(90, 34, 197, 94)
        style = Paint.Style.FILL
    }
    private val highlightStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(52, 211, 153)
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
    }
    private val highlightGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(45, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeWidth = 5f * density
    }

    fun setScreenshot(bitmap: Bitmap) {
        screenshotBitmap = bitmap
        ocrDocument = null
        selectedWords = emptyList()
        lastAnchorWord = null
        recalculateDestRect()
        invalidate()
    }

    fun setOcrDocument(document: OcrDocument) {
        ocrDocument = document
        recalculateDestRect()
        invalidate()
    }

    fun clearSelection() {
        selectedWords = emptyList()
        lastAnchorWord = null
        invalidate()
        onSelectionChanged(null, 0, null)
    }

    fun selectFullSentence() {
        val doc = ocrDocument ?: return
        val anchor = lastAnchorWord ?: selectedWords.firstOrNull() ?: return
        val sentenceWords = OcrSelectionEngine.selectFullSentenceFor(doc, anchor)
        selectedWords = sentenceWords
        lastAnchorWord = anchor
        invalidate()
        val result = OcrSelectionEngine.buildSelectionResult(doc, selectedWords)
        onSelectionChanged(result, selectedWords.size, lastAnchorWord)
    }

    fun releaseBitmap() {
        screenshotBitmap = null
        ocrDocument = null
        selectedWords = emptyList()
        lastAnchorWord = null
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recalculateDestRect()
    }

    private fun recalculateDestRect() {
        val bmp = screenshotBitmap ?: return
        if (width <= 0 || height <= 0 || bmp.width <= 0 || bmp.height <= 0) return

        val viewW = width.toFloat()
        val viewH = height.toFloat()
        val scale = min(viewW / bmp.width.toFloat(), viewH / bmp.height.toFloat())
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val left = (viewW - drawW) / 2f
        val top = (viewH - drawH) / 2f
        destRect.set(left, top, left + drawW, top + drawH)
    }

    private fun mapViewToBitmapX(vx: Float): Float {
        val bmp = screenshotBitmap ?: return vx
        if (destRect.width() <= 0f) return vx
        return ((vx - destRect.left) / destRect.width()) * bmp.width
    }

    private fun mapViewToBitmapY(vy: Float): Float {
        val bmp = screenshotBitmap ?: return vy
        if (destRect.height() <= 0f) return vy
        return ((vy - destRect.top) / destRect.height()) * bmp.height
    }

    private fun mapBitmapRectToView(rect: OcrRect, out: RectF, extraPadDp: Float = 2f) {
        val bmp = screenshotBitmap ?: return
        val sx = destRect.width() / bmp.width.toFloat()
        val sy = destRect.height() / bmp.height.toFloat()
        val pad = extraPadDp * density
        out.set(
            destRect.left + rect.left * sx - pad,
            destRect.top + rect.top * sy - pad,
            destRect.left + rect.right * sx + pad,
            destRect.top + rect.bottom * sy + pad
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)

        val bmp = screenshotBitmap ?: return
        if (bmp.isRecycled) return

        canvas.drawBitmap(bmp, null, destRect, bitmapPaint)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)

        val radius = 5f * density
        val doc = ocrDocument
        if (doc != null) {
            for (word in doc.allWords) {
                mapBitmapRectToView(word.box, tmpRect, 1.5f)
                canvas.drawRoundRect(tmpRect, radius, radius, wordHintFillPaint)
                canvas.drawRoundRect(tmpRect, radius, radius, wordHintStrokePaint)
            }
        }

        if (selectedWords.isNotEmpty()) {
            val hiRadius = 8f * density
            for (word in selectedWords) {
                mapBitmapRectToView(word.box, tmpRect, 3f)
                canvas.drawRoundRect(tmpRect, hiRadius, hiRadius, highlightGlowPaint)
                canvas.drawRoundRect(tmpRect, hiRadius, hiRadius, highlightFillPaint)
                canvas.drawRoundRect(tmpRect, hiRadius, hiRadius, highlightStrokePaint)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val doc = ocrDocument ?: return true
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val bmp = screenshotBitmap
            val bmpTolerance = if (bmp != null && destRect.width() > 0f) {
                (16f * density) * (bmp.width.toFloat() / destRect.width())
            } else {
                22f
            }
            val bmpX = mapViewToBitmapX(event.x)
            val bmpY = mapViewToBitmapY(event.y)

            val hit = OcrSelectionEngine.findWordAtPoint(doc, bmpX, bmpY, bmpTolerance) ?: return true
            val updated = OcrSelectionEngine.toggleWordAtPoint(doc, selectedWords, bmpX, bmpY, bmpTolerance)
                ?: return true

            selectedWords = updated
            lastAnchorWord = if (updated.isEmpty()) null else hit
            invalidate()

            val result = OcrSelectionEngine.buildSelectionResult(doc, updated)
            onSelectionChanged(result, updated.size, lastAnchorWord)
            return true
        }
        return true
    }
}
