package it.dd.watermark.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Testo da scrivere sulla foto (es. "© Daniele de Ceglie" o il nome dell'atleta).
 * @param sizePercent altezza del testo in % del lato corto
 */
data class TextStamp(
    val text: String = "",
    val anchor: Anchor = Anchor.BOTTOM_LEFT,
    val sizePercent: Float = 3.5f,
    val opacity: Float = 0.9f,
    val color: LogoColor = LogoColor.AUTO,
    val marginPercent: Float = 3f,
) {
    val isEmpty get() = text.isBlank()
}

object TextStampRenderer {
    fun draw(target: Bitmap, s: TextStamp, typeface: Typeface? = null) {
        if (s.isEmpty) return
        val short = min(target.width, target.height).toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = (short * s.sizePercent / 100f).coerceAtLeast(8f)
            this.typeface = typeface ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.02f
        }
        val text = s.text.trim()
        var tw = paint.measureText(text)
        val maxW = target.width * 0.92f
        if (tw > maxW) { paint.textSize *= maxW / tw; tw = paint.measureText(text) }
        val fm = paint.fontMetrics
        val th = fm.descent - fm.ascent
        val margin = short * s.marginPercent / 100f
        val left = margin + (target.width - 2 * margin - tw) * s.anchor.hx
        val top = margin + (target.height - 2 * margin - th) * s.anchor.vy
        val light = when (s.color) {
            LogoColor.LIGHT, LogoColor.ORIGINAL -> true
            LogoColor.DARK -> false
            LogoColor.AUTO -> meanLuminance(target, left, top, tw, th) < 0.6f
        }
        val alpha = (s.opacity.coerceIn(0f, 1f) * 255).roundToInt()
        paint.color = if (light) Color.WHITE else Color.rgb(0x1C, 0x1C, 0x1C)
        paint.alpha = alpha
        paint.setShadowLayer(paint.textSize * 0.08f, 0f, paint.textSize * 0.04f,
            if (light) Color.argb(alpha / 2, 0, 0, 0) else Color.argb(alpha / 3, 255, 255, 255))
        Canvas(target).drawText(text, left, top - fm.ascent, paint)
    }

    /** Luminanza media (0..1) della zona sotto il testo, campionata su una griglia. */
    private fun meanLuminance(b: Bitmap, l: Float, t: Float, w: Float, h: Float): Float {
        var sum = 0f; var n = 0
        for (j in 0 until 8) for (i in 0 until 16) {
            val x = (l + w * (i + 0.5f) / 16).toInt().coerceIn(0, b.width - 1)
            val y = (t + h * (j + 0.5f) / 8).toInt().coerceIn(0, b.height - 1)
            val p = b.getPixel(x, y)
            sum += (0.2126f * Color.red(p) + 0.7152f * Color.green(p) + 0.0722f * Color.blue(p)) / 255f; n++
        }
        return sum / n
    }
}
