package io.github.dsavdai.spotifyexplicitbadgee

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.style.ReplacementSpan
import kotlin.math.roundToInt

internal class BadgeArt(private val side: Int) : Drawable() {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    override fun getIntrinsicWidth() = side
    override fun getIntrinsicHeight() = side
    override fun getOpacity() = PixelFormat.TRANSLUCENT
    override fun setAlpha(alpha: Int) { brush.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { brush.colorFilter = filter }

    override fun draw(canvas: Canvas) {
        val size = minOf(bounds.width(), bounds.height()).toFloat()
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        val r = size / 2
        val alpha = brush.alpha
        brush.color = 0xffb3b3b3.toInt()
        brush.alpha = alpha
        canvas.drawRoundRect(x-r, y-r, x+r, y+r, size/8, size/8, brush)
        brush.color = 0xff121212.toInt()
        brush.alpha = alpha
        brush.textSize = size * 0.76f
        canvas.drawText("E", x, y - (brush.ascent() + brush.descent()) / 2, brush)
    }
}

internal class BadgeSpan(private val density: Float) : ReplacementSpan() {
    private fun size(p: Paint) = (p.textSize * 0.94f)
        .coerceIn(14f * density, 16f * density).roundToInt()

    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int,
                         fm: Paint.FontMetricsInt?): Int {
        val side = size(paint)
        if (fm != null) {
            paint.getFontMetricsInt(fm)
            val mid = (fm.ascent + fm.descent) / 2
            fm.ascent = minOf(fm.ascent, mid - side / 2)
            fm.descent = maxOf(fm.descent, mid + (side + 1) / 2)
            fm.top = minOf(fm.top, fm.ascent)
            fm.bottom = maxOf(fm.bottom, fm.descent)
        }
        return side
    }

    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int,
                      x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val side = size(paint)
        val left = x.roundToInt()
        val t = (y + (paint.ascent() + paint.descent() - side) / 2).roundToInt()
        BadgeArt(side).apply {
            setBounds(left, t, left + side, t + side)
            alpha = paint.alpha
            draw(canvas)
        }
    }
}
