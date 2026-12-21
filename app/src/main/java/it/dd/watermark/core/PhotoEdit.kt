package it.dd.watermark.core

import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Proporzioni del ritaglio. ratio null = quelle della foto. */
enum class CropAspect(val label: String, val ratio: Float?) {
    ORIGINAL("Originale", null), SQUARE("1:1", 1f), PORTRAIT("4:5", 4f / 5f), PHOTO("3:2", 3f / 2f),
    WIDE("16:9", 16f / 9f), STORY("9:16", 9f / 16f)
}

/**
 * Modifiche applicate a una foto prima del logo.
 * @param quarterTurns rotazione oraria in multipli di 90°
 * @param zoom 1 = ritaglio più grande possibile con le proporzioni scelte
 * @param cx centro del ritaglio (0..1) nella foto già ruotata
 * @param exposure,contrast,saturation,warmth da -1 a 1 (0 = invariato)
 * @param maxSide lato lungo massimo in pixel (0 = risoluzione originale)
 */
data class PhotoEdit(
    val quarterTurns: Int = 0,
    val flip: Boolean = false,
    val aspect: CropAspect = CropAspect.ORIGINAL,
    val zoom: Float = 1f,
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val maxSide: Int = 0,
) {
    val turns get() = ((quarterTurns % 4) + 4) % 4
    val hasColor get() = exposure != 0f || contrast != 0f || saturation != 0f || warmth != 0f
    val isIdentity get() = turns == 0 && !flip && aspect == CropAspect.ORIGINAL && zoom == 1f && !hasColor && maxSide == 0

    /** Stesse regolazioni (colore, rotazione, proporzioni, dimensione) senza la posizione del ritaglio. */
    fun styleFrom(o: PhotoEdit) = o.copy(cx = cx, cy = cy)
}

data class CropBox(val left: Int, val top: Int, val width: Int, val height: Int)

object EditGeometry {
    /** Dimensioni dopo la rotazione. */
    fun rotatedSize(w: Int, h: Int, turns: Int): Pair<Int, Int> = if (turns % 2 == 1) h to w else w to h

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

    /** Fattore di scala per rispettare il lato lungo massimo (mai ingrandire). */
    fun scale(cw: Int, ch: Int, maxSide: Int): Float =
        if (maxSide <= 0 || maxOf(cw, ch) <= maxSide) 1f else maxSide.toFloat() / maxOf(cw, ch)

    fun outputSize(w: Int, h: Int, e: PhotoEdit): Pair<Int, Int> {
        val (rw, rh) = rotatedSize(w, h, e.turns)
        val c = crop(rw, rh, e)
        val s = scale(c.width, c.height, e.maxSide)
        return (c.width * s).roundToInt().coerceAtLeast(1) to (c.height * s).roundToInt().coerceAtLeast(1)
    }
}

/** Matrice colore 4x5 (formato android.graphics.ColorMatrix), calcolata senza dipendenze Android. */
object ColorAdjust {
    fun matrix(e: PhotoEdit): FloatArray {
        var m = identity()
        if (e.exposure != 0f) { val k = 2f.pow(e.exposure); m = concat(scale(k, k, k), m) }
        if (e.warmth != 0f) m = concat(scale(1f + 0.12f * e.warmth, 1f, 1f - 0.12f * e.warmth), m)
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

    /** a dopo b. */
    fun concat(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (row in 0 until 4) {
            for (col in 0 until 5) {
                var v = if (col == 4) a[row * 5 + 4] else 0f
                for (k in 0 until 4) v += a[row * 5 + k] * b[k * 5 + col]
                out[row * 5 + col] = v
            }
        }
        return out
    }

    /** Applica la matrice a un colore (r,g,b 0..255), usato nei test. */
    fun apply(m: FloatArray, r: Float, g: Float, b: Float): FloatArray = FloatArray(3) { i ->
        (m[i * 5] * r + m[i * 5 + 1] * g + m[i * 5 + 2] * b + m[i * 5 + 4]).coerceIn(0f, 255f)
    }
}
