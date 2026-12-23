package com.liquidglass.launcher.ui

import android.graphics.*
import android.graphics.drawable.Drawable

/**
 * Reusable pure-Canvas Liquid Glass panel drawable:
 * Translucent frosted fill + curved top specular sheen + crisp upper-left/lower-right glass bevel rim!
 */
class LiquidGlassDrawable(
    private val cornerRadiusPx: Float,
    private val fillAlpha: Int = 52,
    private val borderAlpha: Int = 128,
    private val tintColor: Int = Color.WHITE,
    private val glowColor: Int = Color.TRANSPARENT
) : Drawable() {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val sheenRect = RectF()
    private val path = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val inset = 1.5f
        rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)
        val r = cornerRadiusPx.coerceAtMost(minOf(rect.width(), rect.height()) * 0.5f)

        val tr = Color.red(tintColor)
        val tg = Color.green(tintColor)
        val tb = Color.blue(tintColor)

        // Subtle tinted translucent glass gradient fill
        fillPaint.style = Paint.Style.FILL
        fillPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                Color.argb((fillAlpha * 1.28f).toInt().coerceIn(0, 210), tr, tg, tb),
                Color.argb((fillAlpha * 0.65f).toInt().coerceIn(0, 170), tr, tg, tb),
                Color.argb((fillAlpha * 0.92f).toInt().coerceIn(0, 195), (tr * 0.85f).toInt(), (tg * 0.92f).toInt(), tb)
            ),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, r, r, fillPaint)

        // Optional subtle colored internal caustic glow
        if (glowColor != Color.TRANSPARENT) {
            sheenPaint.shader = RadialGradient(
                rect.centerX(), rect.top, maxOf(20f, rect.width() * 0.72f),
                glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, r, r, sheenPaint)
        }

        // Clipped upper glossy reflection band
        canvas.save()
        path.reset()
        path.addRoundRect(rect, r, r, Path.Direction.CW)
        canvas.clipPath(path)
        sheenRect.set(rect.left - 10f, rect.top, rect.right + 10f, rect.top + rect.height() * 0.44f)
        sheenPaint.shader = LinearGradient(
            0f, rect.top, 0f, sheenRect.bottom,
            Color.argb((borderAlpha * 0.42f).toInt().coerceIn(0, 110), 255, 255, 255),
            Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        canvas.drawRect(sheenRect, sheenPaint)
        canvas.restore()

        // Crisp glass bevel rim (bright upper-left, softer tinted lower-right)
        borderPaint.style = Paint.Style.STROKE
        borderPaint.strokeWidth = 2.0f
        borderPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                Color.argb((borderAlpha * 1.1f).toInt().coerceIn(0, 240), 255, 255, 255),
                Color.argb((borderAlpha * 0.25f).toInt().coerceIn(0, 120), 210, 238, 255),
                Color.argb((borderAlpha * 0.68f).toInt().coerceIn(0, 195), 160, 230, 255)
            ),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, r, r, borderPaint)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        borderPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
