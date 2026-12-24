package it.dd.watermark.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Proporzioni del ritaglio. ratio null = quelle della foto. */
enum class CropAspect(val label: String, val ratio: Float?) {
    ORIGINAL("Originale", null), FIGURINA("Figurina 4,9×6,5", 4.9f / 6.5f), SQUARE("1:1", 1f), PORTRAIT("4:5", 4f / 5f), PHOTO("3:2", 3f / 2f),
    WIDE("16:9", 16f / 9f), STORY("9:16", 9f / 16f)
}

/**
 * Modifiche applicate a una foto prima del logo (come l'editor di Google Foto).
 * Tutti i cursori vanno da -1 a 1 (0 = invariato), tranne [sharpen] e [vignette] (0..1) e [straighten] (gradi).
 */
data class PhotoEdit(
    // Geometria
    val quarterTurns: Int = 0,
    val flip: Boolean = false,
    val straighten: Float = 0f,
    val aspect: CropAspect = CropAspect.ORIGINAL,
    val zoom: Float = 1f,
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    // Luce
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    // Colore
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    // Dettaglio ed effetti
    val sharpen: Float = 0f,
    val clarity: Float = 0f,
    val vignette: Float = 0f,
    /** Foto WOW (0 = spento, 1 = pieno). */
    val wow: Float = 0f,
    /** Linee HD: deconvoluzione (0 = spento, 1 = pieno). */
    val hd: Float = 0f,
    // Uscita
    val maxSide: Int = 0,
    val look: String = "",
) {
    val turns get() = ((quarterTurns % 4) + 4) % 4
    val hasTone get() = exposure != 0f || contrast != 0f || highlights != 0f || shadows != 0f || whites != 0f || blacks != 0f
    val hasColor get() = saturation != 0f || warmth != 0f || tint != 0f || contrast != 0f
    val hasPixelWork get() = hd > 0f || wow > 0f || hasTone || hasColor || sharpen != 0f || clarity != 0f || vignette != 0f
    val hasGeometry get() = turns != 0 || flip || straighten != 0f || aspect != CropAspect.ORIGINAL || zoom != 1f
    val isIdentity get() = !hasGeometry && !hasPixelWork && maxSide == 0

    /** Solo luce, colore ed effetti (per copiare un "look" su altre foto). */
    fun withLookOf(o: PhotoEdit) = copy(
        exposure = o.exposure, contrast = o.contrast, highlights = o.highlights, shadows = o.shadows, whites = o.whites,
        blacks = o.blacks, saturation = o.saturation, warmth = o.warmth, tint = o.tint, sharpen = o.sharpen,
        clarity = o.clarity, vignette = o.vignette, wow = o.wow, hd = o.hd, look = o.look,
    )

    /** Tutto tranne la posizione del ritaglio. */
    fun styleFrom(o: PhotoEdit) = o.copy(cx = cx, cy = cy)

    fun resetLight() = withLookOf(PhotoEdit())
}

data class CropBox(val left: Int, val top: Int, val width: Int, val height: Int)

object EditGeometry {
    fun rotatedSize(w: Int, h: Int, turns: Int): Pair<Int, Int> = if (turns % 2 == 1) h to w else w to h

    /** Ingrandimento necessario perché raddrizzando di [deg] gradi non compaiano bordi vuoti. */
    fun straightenScale(w: Int, h: Int, deg: Float): Float {
        if (deg == 0f) return 1f
        val a = abs(deg) * PI.toFloat() / 180f
        val c = cos(a); val s = sin(a)
        return max((w * c + h * s) / w, (w * s + h * c) / h)
    }

    /** Rettangolo di ritaglio, in pixel della foto ruotata. */
    fun crop(w: Int, h: Int, e: PhotoEdit): CropBox {
        val r = e.aspect.ratio ?: (w.toFloat() / h)
        var bw = min(w.toFloat(), h * r)
        var bh = bw / r
        if (bh > h) { bh = h.toFloat(); bw = bh * r }
        val z = e.zoom.coerceIn(1f, 5f)
        bw /= z; bh /= z
        val cw = bw.roundToInt().coerceIn(1, w)
        val ch = bh.roundToInt().coerceIn(1, h)
        val left = (e.cx * w - cw / 2f).roundToInt().coerceIn(0, w - cw)
        val top = (e.cy * h - ch / 2f).roundToInt().coerceIn(0, h - ch)
        return CropBox(left, top, cw, ch)
    }

    fun scale(cw: Int, ch: Int, maxSide: Int): Float =
        if (maxSide <= 0 || maxOf(cw, ch) <= maxSide) 1f else maxSide.toFloat() / maxOf(cw, ch)

    fun outputSize(w: Int, h: Int, e: PhotoEdit): Pair<Int, Int> {
        val (rw, rh) = rotatedSize(w, h, e.turns)
        val c = crop(rw, rh, e)
        val s = scale(c.width, c.height, e.maxSide)
        return (c.width * s).roundToInt().coerceAtLeast(1) to (c.height * s).roundToInt().coerceAtLeast(1)
    }
}

/** Matrice colore 4x5 (formato android.graphics.ColorMatrix): temperatura, tinta, saturazione, contrasto. */
object ColorAdjust {
    fun matrix(e: PhotoEdit): FloatArray {
        var m = identity()
        if (e.warmth != 0f) m = concat(scale(1f + 0.12f * e.warmth, 1f, 1f - 0.12f * e.warmth), m)
        if (e.tint != 0f) m = concat(scale(1f + 0.05f * e.tint, 1f - 0.08f * e.tint, 1f + 0.05f * e.tint), m)
        if (e.saturation != 0f) m = concat(saturation(1f + e.saturation), m)
        if (e.contrast != 0f) {
            val k = 1f + 0.8f * e.contrast
            val o = 128f * (1f - k)
            m = concat(floatArrayOf(k, 0f, 0f, 0f, o, 0f, k, 0f, 0f, o, 0f, 0f, k, 0f, o, 0f, 0f, 0f, 1f, 0f), m)
        }
        return m
    }

    fun identity() = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

    private fun scale(r: Float, g: Float, b: Float) =
        floatArrayOf(r, 0f, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

    private fun saturation(s: Float): FloatArray {
        val r = 0.213f * (1 - s); val g = 0.715f * (1 - s); val b = 0.072f * (1 - s)
        return floatArrayOf(r + s, g, b, 0f, 0f, r, g + s, b, 0f, 0f, r, g, b + s, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
    }

    fun concat(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (row in 0 until 4) for (col in 0 until 5) {
            var v = if (col == 4) a[row * 5 + 4] else 0f
            for (k in 0 until 4) v += a[row * 5 + k] * b[k * 5 + col]
            out[row * 5 + col] = v
        }
        return out
    }

    fun apply(m: FloatArray, r: Float, g: Float, b: Float): FloatArray = FloatArray(3) { i ->
        (m[i * 5] * r + m[i * 5 + 1] * g + m[i * 5 + 2] * b + m[i * 5 + 4]).coerceIn(0f, 255f)
    }
}

/** Curva dei toni (bianchi, neri, luci, ombre) come tabella 0..255. */
object ToneCurve {
    fun lut(e: PhotoEdit): IntArray {
        val bpIn = (-e.blacks).coerceAtLeast(0f) * 0.12f      // neri -: neri più profondi
        val floor = e.blacks.coerceAtLeast(0f) * 0.12f        // neri +: effetto "matte"
        val wpIn = 1f - e.whites.coerceAtLeast(0f) * 0.12f    // bianchi +: più luminosi
        val ceil = 1f - (-e.whites).coerceAtLeast(0f) * 0.12f // bianchi -: bianchi smorzati
        return IntArray(256) { i ->
            var x = ((i / 255f - bpIn) / (wpIn - bpIn)).coerceIn(0f, 1f)
            // Luminosità "morbida": schiarisce i mezzitoni senza bruciare i bianchi (1 resta 1).
            if (e.exposure != 0f) {
                val k = 2f.pow(e.exposure * 1.2f)
                x = x * k / (1f + (k - 1f) * x)
            }
            x = floor + x * (ceil - floor)
            val sh = (1f - x).pow(2) * x * 4f   // pesa sotto metà scala
            val hl = x.pow(2) * (1f - x) * 4f   // pesa sopra metà scala
            x += e.shadows * 0.22f * sh + e.highlights * 0.22f * hl
            (x.coerceIn(0f, 1f) * 255f).roundToInt()
        }
    }
}

/** Filtri rapidi, come i suggerimenti di Google Foto. */
enum class Look(val label: String, val apply: (PhotoEdit) -> PhotoEdit) {
    NONE("Nessuno", { it.resetLight() }),
    VIVID("Vivido", { it.resetLight().copy(saturation = 0.3f, contrast = 0.15f, clarity = 0.2f, look = "VIVID") }),
    SPORT("Sport", { it.resetLight().copy(contrast = 0.25f, clarity = 0.4f, sharpen = 0.45f, saturation = 0.15f, highlights = -0.2f, look = "SPORT") }),
    WARM("Caldo", { it.resetLight().copy(warmth = 0.45f, saturation = 0.1f, look = "WARM") }),
    COOL("Freddo", { it.resetLight().copy(warmth = -0.45f, tint = -0.1f, look = "COOL") }),
    MATTE("Matte", { it.resetLight().copy(contrast = -0.2f, blacks = 0.5f, shadows = 0.3f, saturation = -0.15f, look = "MATTE") }),
    BW("B/N", { it.resetLight().copy(saturation = -1f, contrast = 0.25f, clarity = 0.25f, look = "BW") }),
    DRAMA("Drama", { it.resetLight().copy(contrast = 0.35f, clarity = 0.5f, highlights = -0.4f, shadows = 0.2f, vignette = 0.45f, saturation = -0.1f, look = "DRAMA") }),
}

/**
 * Miglioramento automatico: analizza l'istogramma della foto e propone luce, colore e nitidezza.
 * Lavora sul telefono, senza internet.
 */
object AutoEnhance {
    /** @param pixels colori ARGB di una versione ridotta della foto */
    fun suggest(pixels: IntArray, base: PhotoEdit = PhotoEdit()): PhotoEdit {
        if (pixels.isEmpty()) return base
        val hist = IntArray(256)
        var sr = 0.0; var sg = 0.0; var sb = 0.0
        var satSum = 0.0
        for (p in pixels) {
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            hist[(0.2126f * r + 0.7152f * g + 0.0722f * b).toInt().coerceIn(0, 255)]++
            sr += r; sg += g; sb += b
            satSum += (max(r, max(g, b)) - min(r, min(g, b))) / 255.0
        }
        val n = pixels.size
        fun pct(q: Float): Int { var acc = 0; val t = (n * q).toInt(); for (i in 0..255) { acc += hist[i]; if (acc > t) return i }; return 255 }
        val lo = pct(0.005f); val hi = pct(0.995f); val mid = pct(0.5f)
        val mr = sr / n; val mg = sg / n; val mb = sb / n
        val sat = satSum / n
        val darkShare = hist.take(40).sum() / n.toFloat()
        val brightShare = hist.drop(235).sum() / n.toFloat()
        // Prudente: mai schiarire una foto che ha già bianchi pieni (evita di "bruciarla").
        val headroom = (245 - hi).coerceAtLeast(0)
        val whites = if (hi < 230) (headroom / 120f).coerceIn(0f, 0.35f) else 0f
        val blacks = if (lo > 18) (-(lo - 10) / 80f).coerceIn(-0.35f, 0f) else 0f
        // Luminosità: solo se i mezzitoni sono davvero scuri o chiari, e poco.
        var exposure = when {
            mid < 90 -> (ln2(110f / mid.coerceAtLeast(20)) * 0.45f).coerceIn(0f, 0.35f)
            mid > 170 -> (ln2(150f / mid) * 0.45f).coerceIn(-0.25f, 0f)
            else -> 0f
        }
        if (brightShare > 0.04f) exposure = exposure.coerceAtMost(0f)
        // Recupera le luci se c'è molto chiaro, apre un po' le ombre se c'è molto scuro.
        val highlights = (-brightShare * 3f).coerceIn(-0.45f, 0f)
        val shadows = (darkShare * 1.2f).coerceIn(0f, 0.35f)
        // Bilanciamento del bianco leggero (gray world).
        val warmth = (((mb - mr) / 255.0) * 1.2).toFloat().coerceIn(-0.2f, 0.2f)
        val tint = (((mg - (mr + mb) / 2) / 255.0) * 1.2).toFloat().coerceIn(-0.15f, 0.15f)
        val saturation = if (sat < 0.12) 0.15f else if (sat < 0.25) 0.08f else 0f
        return base.resetLight().copy(
            exposure = exposure, whites = whites, blacks = blacks, shadows = shadows, highlights = highlights,
            warmth = warmth, tint = tint, saturation = saturation, contrast = 0.04f, clarity = 0.12f, sharpen = 0.25f,
            look = "AUTO",
        )
    }

    private fun ln2(x: Float) = (kotlin.math.ln(x.toDouble()) / kotlin.math.ln(2.0)).toFloat()
}

/** Dati della foto per ritrovarla e inviarla. */
data class PhotoTags(
    val album: String = "",
    val team: String = "",
    val athlete: String = "",
    val bib: String = "",
    val race: String = "",
    /** Evento (id di [Meet]) scelto in Elabora: serve a trovare pettorale e gara dell'atleta in quell'evento. */
    val event: String = "",
) {
    val isEmpty get() = team.isBlank() && athlete.isBlank() && bib.isBlank() && race.isBlank()

    /** Testo per la descrizione EXIF e per il sito. */
    fun description(): String = listOfNotNull(
        athlete.trim().takeIf { it.isNotEmpty() },
        bib.trim().takeIf { it.isNotEmpty() }?.let { "#" + it.removePrefix("#") },
        race.trim().takeIf { it.isNotEmpty() },
        team.trim().takeIf { it.isNotEmpty() },
    ).joinToString(" · ")

    /** Pezzo da aggiungere al nome del file: pettorale e atleta, solo caratteri sicuri. */
    fun fileHint(): String = listOf(bib.removePrefix("#"), athlete).map { it.trim() }.filter { it.isNotEmpty() }
        .joinToString("_") { s -> s.replace(Regex("[^A-Za-z0-9À-ÿ]+"), "-").trim('-') }.take(40)
}
