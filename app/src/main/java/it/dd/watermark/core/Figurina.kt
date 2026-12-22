package it.dd.watermark.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import it.dd.watermark.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Figurina "Polisportiva Paolo Sasso": onde rosse sopra e sotto, bordi laterali, nome in alto, stemma e scritta in basso. */
data class FigurinaSpec(
    val enabled: Boolean = false,
    val name: String = "",
    val slogan: Boolean = true,
)

/** Geometria delle onde, senza dipendenze Android (testabile). */
object FigurinaGeometry {
    private fun ss(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }

    fun thin(w: Int, h: Int) = min(w, h) * 0.05f
    fun thick(w: Int, h: Int) = min(w, h) * (if (w < h) 0.17f else 0.15f)

    /** Altezza della fascia in alto alla coordinata x: sottile a sinistra, spessa a destra. */
    fun top(x: Float, w: Int, h: Int): Float {
        val a = thin(w, h); val b = thick(w, h)
        return a + (b - a) * ss((x - 0.12f * w) / (0.20f * w))
    }

    /** Spessore della fascia in basso alla coordinata x: spessa a sinistra, sottile a destra. */
    fun bottom(x: Float, w: Int, h: Int): Float {
        val a = thin(w, h); val b = thick(w, h)
        return a + (b - a) * ss((w - x - 0.06f * w) / (0.20f * w))
    }

    fun side(w: Int) = w * 0.05f
}

object FigurinaRenderer {
    const val RED = 0xFFC41626.toInt()

    class Assets(val bold: Typeface, val script: Typeface, val logo: Bitmap)

    @Volatile private var cached: Assets? = null

    fun assets(ctx: Context): Assets = cached ?: synchronized(this) {
        cached ?: Assets(
            ResourcesCompat.getFont(ctx, R.font.oswald_700) ?: Typeface.DEFAULT_BOLD,
            ResourcesCompat.getFont(ctx, R.font.kaushan_script) ?: Typeface.SERIF,
            ctx.assets.open("figurine/paolo_sasso.png").use { BitmapFactory.decodeStream(it) },
        ).also { cached = it }
    }

    fun draw(target: Bitmap, spec: FigurinaSpec, a: Assets) {
        if (!spec.enabled) return
        val w = target.width; val h = target.height
        val short = min(w, h).toFloat()
        val c = Canvas(target)
        val step = max(2, w / 300)
        val shadow = 0x5A000000
        val red = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RED
            setShadowLayer(short * 0.014f, 0f, short * 0.008f, shadow)
        }
        // Onda in alto
        val top = Path().apply {
            moveTo(0f, 0f)
            var x = 0; while (x <= w) { lineTo(x.toFloat(), FigurinaGeometry.top(x.toFloat(), w, h)); x += step }
            lineTo(w.toFloat(), FigurinaGeometry.top(w.toFloat(), w, h)); lineTo(w.toFloat(), 0f); close()
        }
        // Onda in basso
        val bottom = Path().apply {
            moveTo(0f, h.toFloat())
            var x = 0; while (x <= w) { lineTo(x.toFloat(), h - FigurinaGeometry.bottom(x.toFloat(), w, h)); x += step }
            lineTo(w.toFloat(), h - FigurinaGeometry.bottom(w.toFloat(), w, h)); lineTo(w.toFloat(), h.toFloat()); close()
        }
        // Bordi laterali spessi (ombra verso la foto)
        val side = FigurinaGeometry.side(w)
        red.setShadowLayer(short * 0.012f, short * 0.006f, 0f, shadow)
        c.drawRect(0f, 0f, side, h.toFloat(), red)
        red.setShadowLayer(short * 0.012f, -short * 0.006f, 0f, shadow)
        c.drawRect(w - side, 0f, w.toFloat(), h.toFloat(), red)
        red.setShadowLayer(short * 0.014f, 0f, short * 0.008f, shadow)
        c.drawPath(top, red)
        red.setShadowLayer(short * 0.014f, 0f, -short * 0.008f, shadow)
        c.drawPath(bottom, red)
        red.clearShadowLayer()
        // Contorno
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RED; style = Paint.Style.STROKE; strokeWidth = short * 0.024f
        })

        val thick = FigurinaGeometry.thick(w, h)
        val pad = short * 0.04f + side / 2
        val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { color = Color.WHITE }

        // Nome in alto a destra
        val name = spec.name.trim().uppercase()
        if (name.isNotEmpty()) {
            text.typeface = a.bold
            fit(text, name, w * 0.52f, thick * 0.5f)
            text.textAlign = Paint.Align.RIGHT
            c.drawText(name, w - pad, center(text, thick * 0.5f), text)
        }

        // In basso a sinistra: stemma dentro la barra, poi scritta e motto
        val lh = thick * 0.84f
        val lw = lh * a.logo.width / a.logo.height
        val ly = h - thick * 0.5f - lh / 2
        c.drawBitmap(a.logo, null, RectF(pad, ly, pad + lw, ly + lh), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        val tx = pad + lw + short * 0.025f
        val title = "POLISPORTIVA PAOLO SASSO"
        text.typeface = a.bold
        text.textAlign = Paint.Align.LEFT
        fit(text, title, w * 0.70f - tx, thick * 0.42f)
        if (spec.slogan) {
            c.drawText(title, tx, center(text, h - thick * 0.64f), text)
            val s = text.textSize
            text.typeface = a.script
            text.textSize = s * 0.8f
            c.drawText("\"Cresciamo nello Sport\"", tx + s * 0.3f, center(text, h - thick * 0.25f), text)
        } else {
            c.drawText(title, tx, center(text, h - thick * 0.5f), text)
        }
    }

    /** Riduce il testo finché entra nella larghezza. */
    private fun fit(p: Paint, s: String, maxW: Float, start: Float) {
        p.textSize = start
        while (p.textSize > 8f && p.measureText(s) > maxW) p.textSize = (p.textSize * 0.95f).roundToInt().toFloat()
    }

    /** Linea di base per centrare il testo verticalmente su y. */
    private fun center(p: Paint, y: Float): Float { val fm = p.fontMetrics; return y - (fm.ascent + fm.descent) / 2 }
}
