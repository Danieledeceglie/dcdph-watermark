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

/** Società per cui si fanno le figurine: colore, logo e scritte. */
/**
 * [mirror] = impaginazione "a specchio": fascia spessa in alto a destra con stemma e nome dell'atleta,
 * fascia spessa in basso a sinistra con posizione · gara · misura e luogo / data.
 */
enum class FigurinaClub(val label: String, val title: String, val subtitle: String, val color: Int, val logoAsset: String, val mirror: Boolean = false) {
    PAOLO_SASSO("Paolo Sasso", "POLISPORTIVA PAOLO SASSO", "\"Cresciamo nello Sport\"", 0xFFC41626.toInt(), "figurine/paolo_sasso.png"),
    EXPRIVIA("Exprivia DAI Optical", "A.A. EXPRIVIA DAI OPTICAL", "Molfetta", 0xFF125EAA.toInt(), "figurine/exprivia.png"),
    ATLETICA_PUGLIA("Atletica Puglia", "ATLETICA PUGLIA", "", 0xFFC41626.toInt(), "figurine/atletica_puglia.png", mirror = true);

    companion object {
        /** Sceglie la società dal tag Società, se la riconosce. */
        fun guess(team: String): FigurinaClub? {
            val t = team.lowercase()
            return when {
                "exprivia" in t || "dai optical" in t || t.trim() == "dai" -> EXPRIVIA
                "sasso" in t -> PAOLO_SASSO
                "atletica puglia" in t -> ATLETICA_PUGLIA
                else -> null
            }
        }
    }
}

/**
 * Figurina: onde colorate sopra e sotto e bordi laterali spessi.
 * In alto a sinistra stemma e nome della società; in basso a destra nome dell'atleta e gara · tempo · data.
 */
data class FigurinaSpec(
    val enabled: Boolean = false,
    val club: FigurinaClub = FigurinaClub.PAOLO_SASSO,
    val name: String = "",
    val race: String = "",
    val time: String = "",
    val date: String = "",
    val subtitle: Boolean = true,
    /** Piazzamento, es. "1°" o "Oro" (solo impaginazione a specchio). */
    val position: String = "",
    val place: String = "",
) {
    val infoLine get() = listOf(race, time, date).map { it.trim() }.filter { it.isNotEmpty() }.joinToString("  ·  ")
}

/** Geometria delle onde, senza dipendenze Android (testabile). */
object FigurinaGeometry {
    private fun ss(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }

    fun thin(w: Int, h: Int) = min(w, h) * 0.05f
    fun thick(w: Int, h: Int) = min(w, h) * (if (w < h) 0.17f else 0.15f)

    /** Altezza della fascia in alto alla coordinata x: spessa a sinistra (stemma), sottile a destra. */
    fun top(x: Float, w: Int, h: Int): Float {
        val a = thin(w, h); val b = thick(w, h)
        return b + (a - b) * ss((x - 0.68f * w) / (0.20f * w))
    }

    /** Spessore della fascia in basso alla coordinata x: sottile a sinistra, spessa a destra (nome). */
    fun bottom(x: Float, w: Int, h: Int): Float {
        val a = thin(w, h); val b = thick(w, h)
        return a + (b - a) * ss((x - 0.12f * w) / (0.20f * w))
    }

    fun side(w: Int) = w * 0.05f
}

object FigurinaRenderer {
    class Assets(val bold: Typeface, val regular: Typeface, val script: Typeface, val logos: Map<FigurinaClub, Bitmap>)

    @Volatile private var cached: Assets? = null

    fun assets(ctx: Context): Assets = cached ?: synchronized(this) {
        cached ?: Assets(
            ResourcesCompat.getFont(ctx, R.font.oswald_700) ?: Typeface.DEFAULT_BOLD,
            ResourcesCompat.getFont(ctx, R.font.oswald_400) ?: Typeface.DEFAULT,
            ResourcesCompat.getFont(ctx, R.font.kaushan_script) ?: Typeface.SERIF,
            FigurinaClub.entries.associateWith { c -> ctx.assets.open(c.logoAsset).use { BitmapFactory.decodeStream(it) } },
        ).also { cached = it }
    }

    fun draw(target: Bitmap, spec: FigurinaSpec, a: Assets) {
        if (!spec.enabled) return
        val w = target.width; val h = target.height
        val short = min(w, h).toFloat()
        val c = Canvas(target)
        val step = max(2, w / 300)
        val shadow = 0x5A000000
        val color = spec.club.color
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val mirror = spec.club.mirror
        val topAt = { x: Float -> FigurinaGeometry.top(if (mirror) w - x else x, w, h) }
        val bottomAt = { x: Float -> FigurinaGeometry.bottom(if (mirror) w - x else x, w, h) }
        val top = Path().apply {
            moveTo(0f, 0f)
            var x = 0; while (x <= w) { lineTo(x.toFloat(), topAt(x.toFloat())); x += step }
            lineTo(w.toFloat(), topAt(w.toFloat())); lineTo(w.toFloat(), 0f); close()
        }
        val bottom = Path().apply {
            moveTo(0f, h.toFloat())
            var x = 0; while (x <= w) { lineTo(x.toFloat(), h - bottomAt(x.toFloat())); x += step }
            lineTo(w.toFloat(), h - bottomAt(w.toFloat())); lineTo(w.toFloat(), h.toFloat()); close()
        }
        val side = FigurinaGeometry.side(w)
        fill.setShadowLayer(short * 0.012f, short * 0.006f, 0f, shadow)
        c.drawRect(0f, 0f, side, h.toFloat(), fill)
        fill.setShadowLayer(short * 0.012f, -short * 0.006f, 0f, shadow)
        c.drawRect(w - side, 0f, w.toFloat(), h.toFloat(), fill)
        fill.setShadowLayer(short * 0.014f, 0f, short * 0.008f, shadow)
        c.drawPath(top, fill)
        fill.setShadowLayer(short * 0.014f, 0f, -short * 0.008f, shadow)
        c.drawPath(bottom, fill)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; style = Paint.Style.STROKE; strokeWidth = short * 0.024f
        })

        val thick = FigurinaGeometry.thick(w, h)
        val pad = short * 0.04f + side / 2
        val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { this.color = Color.WHITE }

        if (mirror) { drawMirror(c, spec, a, w, h, short, thick, pad, text); return }

        // In alto a sinistra: stemma, nome della società e sottotitolo
        val logo = a.logos.getValue(spec.club)
        val lh = thick * 0.86f
        val lw = lh * logo.width / logo.height
        val ly = thick * 0.5f - lh / 2
        c.drawBitmap(logo, null, RectF(pad, ly, pad + lw, ly + lh), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        val tx = pad + lw + short * 0.025f
        text.typeface = a.bold; text.textAlign = Paint.Align.LEFT
        fit(text, spec.club.title, w * 0.70f - tx, thick * 0.42f)
        if (spec.subtitle && spec.club.subtitle.isNotBlank()) {
            c.drawText(spec.club.title, tx, center(text, thick * 0.36f), text)
            val s0 = text.textSize
            text.typeface = a.script; text.textSize = s0 * 0.8f
            c.drawText(spec.club.subtitle, tx + s0 * 0.3f, center(text, thick * 0.75f), text)
        } else {
            c.drawText(spec.club.title, tx, center(text, thick * 0.5f), text)
        }

        // In basso a destra: nome dell'atleta e gara · tempo · data
        val name = spec.name.trim().uppercase()
        val info = spec.infoLine.uppercase()
        text.textAlign = Paint.Align.RIGHT
        if (name.isNotEmpty()) {
            text.typeface = a.bold
            fit(text, name, w * 0.60f, thick * 0.46f)
            c.drawText(name, w - pad, center(text, h - thick * (if (info.isEmpty()) 0.5f else 0.62f)), text)
        }
        if (info.isNotEmpty()) {
            text.typeface = a.regular
            fit(text, info, w * 0.60f, thick * 0.24f)
            c.drawText(info, w - pad, center(text, h - thick * (if (name.isEmpty()) 0.5f else 0.24f)), text)
        }
    }

    /** Impaginazione a specchio: in alto a destra stemma e atleta, in basso a sinistra risultato e luogo / data. */
    private fun drawMirror(c: Canvas, spec: FigurinaSpec, a: Assets, w: Int, h: Int, short: Float, thick: Float, pad: Float, text: Paint) {
        val logo = a.logos.getValue(spec.club)
        val lh = thick * 0.88f
        val lw = lh * logo.width / logo.height
        val ly = thick * 0.5f - lh / 2
        c.drawBitmap(logo, null, RectF(w - pad - lw, ly, w - pad, ly + lh), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        val right = w - pad - lw - short * 0.03f
        val name = spec.name.trim().uppercase()
        text.textAlign = Paint.Align.RIGHT
        if (name.isNotEmpty()) {
            text.typeface = a.bold
            fit(text, name, right - w * 0.30f, thick * 0.46f)
            c.drawText(name, right, center(text, thick * 0.42f), text)
        }
        text.typeface = a.regular
        fit(text, spec.club.title, right - w * 0.30f, thick * 0.2f)
        c.drawText(spec.club.title, right, center(text, thick * (if (name.isEmpty()) 0.5f else 0.8f)), text)

        val result = listOf(spec.position, spec.race, spec.time).map { it.trim() }.filter { it.isNotEmpty() }.joinToString("  ·  ").uppercase()
        val where = listOf(spec.place, spec.date).map { it.trim() }.filter { it.isNotEmpty() }.joinToString("  /  ").uppercase()
        text.textAlign = Paint.Align.LEFT
        if (result.isNotEmpty()) {
            text.typeface = a.bold
            fit(text, result, w * 0.62f, thick * 0.40f)
            c.drawText(result, pad, center(text, h - thick * (if (where.isEmpty()) 0.5f else 0.6f)), text)
        }
        if (where.isNotEmpty()) {
            text.typeface = a.regular
            fit(text, where, w * 0.62f, thick * 0.22f)
            c.drawText(where, pad, center(text, h - thick * (if (result.isEmpty()) 0.5f else 0.24f)), text)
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
