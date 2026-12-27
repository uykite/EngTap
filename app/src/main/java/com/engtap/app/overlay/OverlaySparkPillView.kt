package com.engtap.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/**
 * Sleek floating trigger pill with a Gemini-inspired 4-point glowing spark icon.
 * Pure programmatic drawing so it never requires AppCompat inflation inside AccessibilityService.
 */
class OverlaySparkPillView(context: Context) : View(context) {

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val bodyRect = RectF()
    private val lipRect = RectF()
    private val sparkPath = Path()

    private val lipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF0B291E")
        style = Paint.Style.FILL
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
        color = Color.argb(170, 52, 211, 153)
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(55, 56, 189, 248)
    }
    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFBAE6FD")
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bodyPaint.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(
                Color.parseColor("#FF0F2F23"),
                Color.parseColor("#FF143547"),
                Color.parseColor("#FF251E42")
            ),
            null,
            Shader.TileMode.CLAMP
        )
        sparkPaint.shader = LinearGradient(
            0f, h * 0.2f, w.toFloat(), h * 0.8f,
            intArrayOf(
                Color.parseColor("#FF6EE7B7"),
                Color.parseColor("#FF38BDF8"),
                Color.parseColor("#FFC4B5FD")
            ),
            null,
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val lipOffset = dp(3f)
        val pad = dp(2f)
        val corner = (w - pad * 2f) / 2f

        lipRect.set(pad, pad + lipOffset, w - pad, h - pad)
        canvas.drawRoundRect(lipRect, corner, corner, lipPaint)

        bodyRect.set(pad, pad, w - pad, h - pad - lipOffset)
        canvas.drawRoundRect(bodyRect, corner, corner, bodyPaint)
        canvas.drawRoundRect(bodyRect, corner, corner, borderPaint)

        val cx = bodyRect.centerX()
        val cy = bodyRect.centerY()
        val r = bodyRect.width() * 0.29f
        val inner = r * 0.28f

        canvas.drawCircle(cx, cy, r * 1.15f, glowPaint)

        sparkPath.reset()
        sparkPath.moveTo(cx, cy - r)
        sparkPath.quadTo(cx + inner, cy - inner, cx + r, cy)
        sparkPath.quadTo(cx + inner, cy + inner, cx, cy + r)
        sparkPath.quadTo(cx - inner, cy + inner, cx - r, cy)
        sparkPath.quadTo(cx - inner, cy - inner, cx, cy - r)
        sparkPath.close()
        canvas.drawPath(sparkPath, sparkPaint)

        // Small accent micro-spark dot top-right
        canvas.drawCircle(cx + r * 0.72f, cy - r * 0.72f, dp(2.2f), dotPaint)
    }
}
