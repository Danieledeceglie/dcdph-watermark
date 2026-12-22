package it.dd.watermark.core

import kotlin.math.roundToInt

/**
 * Elaborazione per pixel, senza dipendenze Android (testabile): curva toni, matrice colore,
 * nitidezza e definizione (maschera di contrasto usando versioni sfocate) e vignettatura.
 */
class PixelPass(private val e: PhotoEdit, private val width: Int, private val height: Int) {
    private val lut = if (e.hasTone) ToneCurve.lut(e) else null
    private val m = if (e.hasColor) ColorAdjust.matrix(e) else null

    /** Campionatore bilineare di un'immagine ridotta (versione sfocata). */
    class Blur(private val px: IntArray, private val w: Int, private val h: Int, private val fullW: Int, private val fullH: Int) {
        private val sx = w.toFloat() / fullW
        private val sy = h.toFloat() / fullH
        /** Luminanza sfocata 0..255 al pixel (x,y) dell'immagine intera; restituisce anche r,g,b in out. */
        fun sample(x: Int, y: Int, out: FloatArray) {
            val fx = ((x + 0.5f) * sx - 0.5f).coerceIn(0f, (w - 1).toFloat())
            val fy = ((y + 0.5f) * sy - 0.5f).coerceIn(0f, (h - 1).toFloat())
            val x0 = fx.toInt(); val y0 = fy.toInt()
            val x1 = minOf(x0 + 1, w - 1); val y1 = minOf(y0 + 1, h - 1)
            val ax = fx - x0; val ay = fy - y0
            val p00 = px[y0 * w + x0]; val p10 = px[y0 * w + x1]; val p01 = px[y1 * w + x0]; val p11 = px[y1 * w + x1]
            for (c in 0..2) {
                val sh = 16 - c * 8
                val a = ((p00 shr sh) and 0xFF) * (1 - ax) + ((p10 shr sh) and 0xFF) * ax
                val b = ((p01 shr sh) and 0xFF) * (1 - ax) + ((p11 shr sh) and 0xFF) * ax
                out[c] = a * (1 - ay) + b * ay
            }
        }
    }

    private val tmp = FloatArray(3)
    private val tmp2 = FloatArray(3)

    private val tmp3 = FloatArray(3)

    /**
     * Elabora una riga (o un blocco di righe) a partire dalla riga [y0].
     * Nitidezza "intelligente" (come Foto nitida): rafforza solo i contorni veri, ignora la grana
     * (soglia sui dettagli minimi) e nelle zone piatte riduce un po' il rumore invece di amplificarlo.
     * [medium] serve a distinguere i contorni (struttura a media scala) dalla grana; null = tutto contorno.
     */
    fun process(row: IntArray, y0: Int, rows: Int, fine: Blur?, coarse: Blur?, medium: Blur? = null) {
        val cxv = width / 2f; val cyv = height / 2f
        val maxD2 = cxv * cxv + cyv * cyv
        val sharpen = e.sharpen * 3.0f
        val clarity = e.clarity * 0.9f
        for (j in 0 until rows) {
            val y = y0 + j
            for (x in 0 until width) {
                val i = j * width + x
                val p = row[i]
                var r = ((p shr 16) and 0xFF).toFloat()
                var g = ((p shr 8) and 0xFF).toFloat()
                var b = (p and 0xFF).toFloat()
                if (fine != null && sharpen != 0f) {
                    fine.sample(x, y, tmp)
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val lf = 0.2126f * tmp[0] + 0.7152f * tmp[1] + 0.0722f * tmp[2]
                    // Quanto è "contorno" questo punto (0 = zona piatta, 1 = bordo netto).
                    val edge = if (medium != null) {
                        medium.sample(x, y, tmp3)
                        val lm = 0.2126f * tmp3[0] + 0.7152f * tmp3[1] + 0.0722f * tmp3[2]
                        val t = ((kotlin.math.abs(lf - lm) - 2f) / 10f).coerceIn(0f, 1f)
                        t * t * (3 - 2 * t)
                    } else 1f
                    // Riduzione rumore nelle zone piatte.
                    val nr = 0.22f * e.sharpen * (1f - edge)
                    r += (tmp[0] - r) * nr; g += (tmp[1] - g) * nr; b += (tmp[2] - b) * nr
                    // Dettaglio sopra la soglia della grana, solo sulla luminanza (niente rumore di colore).
                    val d = l - lf
                    val dt = if (d > 3f) d - 3f else if (d < -3f) d + 3f else 0f
                    val dl = (sharpen * dt * (0.12f + 0.88f * edge)).coerceIn(-45f, 45f)
                    r += dl; g += dl; b += dl
                }
                if (coarse != null && clarity != 0f) {
                    coarse.sample(x, y, tmp2)
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val lb = 0.2126f * tmp2[0] + 0.7152f * tmp2[1] + 0.0722f * tmp2[2]
                    val mid = 1f - kotlin.math.abs(l / 127.5f - 1f)   // più forte sui mezzitoni
                    val d = clarity * (l - lb) * mid
                    r += d; g += d; b += d
                }
                if (lut != null) {
                    r = lut[r.roundToInt().coerceIn(0, 255)].toFloat()
                    g = lut[g.roundToInt().coerceIn(0, 255)].toFloat()
                    b = lut[b.roundToInt().coerceIn(0, 255)].toFloat()
                }
                if (m != null) {
                    val nr = m[0] * r + m[1] * g + m[2] * b + m[4]
                    val ng = m[5] * r + m[6] * g + m[7] * b + m[9]
                    val nb = m[10] * r + m[11] * g + m[12] * b + m[14]
                    r = nr; g = ng; b = nb
                }
                if (e.vignette != 0f) {
                    val dx = x - cxv; val dy = y - cyv
                    val d = (dx * dx + dy * dy) / maxD2
                    val k = 1f - e.vignette * 0.75f * d * d
                    r *= k; g *= k; b *= k
                }
                row[i] = (p and -0x1000000) or
                    (r.roundToInt().coerceIn(0, 255) shl 16) or
                    (g.roundToInt().coerceIn(0, 255) shl 8) or
                    b.roundToInt().coerceIn(0, 255)
            }
        }
    }
}
