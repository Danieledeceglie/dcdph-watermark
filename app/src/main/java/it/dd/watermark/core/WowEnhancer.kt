package it.dd.watermark.core

import kotlin.math.max
import kotlin.math.min

/**
 * "Foto WOW": miglioramento che non altera volti o forme (nessun pixel spostato, nessun dettaglio inventato).
 *  1. riduzione del rumore che rispetta i contorni (guided filter, raggio 2);
 *  2. nitidezza sull'immagine pulita + parte della texture originale (pelle naturale, niente grana);
 *  3. profondità: contrasto locale su una base che rispetta i contorni (niente aloni);
 *  4. luce: ombre aperte e alte luci recuperate sulla base;
 *  5. vivacità: colori più vivi, pelle protetta.
 * Lavora a blocchi, così regge anche le foto da 50 MP. Senza dipendenze Android (testabile).
 */
class WowEnhancer(strength: Float) {
    private val s = strength.coerceIn(0f, 1f)
    private val sharp = 0.8f * s
    private val clarity = 0.35f * s
    private val shadows = 0.25f * s
    private val highlights = 0.3f * s
    private val vibrance = 0.25f * s
    private val texture = 0.6f
    private val eps = (6f / 255f) * (6f / 255f)

    /** Coefficienti della base (guided filter a grande raggio) calcolati su una versione ridotta. */
    class Base(val a: FloatArray, val b: FloatArray, val w: Int, val h: Int)

    companion object {
        const val TILE = 384
        const val MARGIN = 10

        fun luma(p: Int): Float =
            (0.2126f * ((p shr 16) and 0xFF) + 0.7152f * ((p shr 8) and 0xFF) + 0.0722f * (p and 0xFF)) / 255f

        /** Media su finestra (2r+1)² con tabella delle somme (in double per non perdere precisione). */
        fun box(x: FloatArray, w: Int, h: Int, r: Int): FloatArray {
            val sat = DoubleArray((w + 1) * (h + 1))
            for (y in 0 until h) {
                var row = 0.0
                for (i in 0 until w) {
                    row += x[y * w + i]
                    sat[(y + 1) * (w + 1) + i + 1] = sat[y * (w + 1) + i + 1] + row
                }
            }
            val out = FloatArray(w * h)
            for (y in 0 until h) {
                val y0 = max(0, y - r); val y1 = min(h, y + r + 1)
                for (i in 0 until w) {
                    val x0 = max(0, i - r); val x1 = min(w, i + r + 1)
                    val sum = sat[y1 * (w + 1) + x1] - sat[y0 * (w + 1) + x1] - sat[y1 * (w + 1) + x0] + sat[y0 * (w + 1) + x0]
                    out[y * w + i] = (sum / ((y1 - y0) * (x1 - x0))).toFloat()
                }
            }
            return out
        }

        /** Guided filter con guida = immagine stessa: restituisce i coefficienti medi (a, b). */
        fun guidedCoeffs(x: FloatArray, w: Int, h: Int, r: Int, eps: Float): Pair<FloatArray, FloatArray> {
            val m = box(x, w, h, r)
            val sq = FloatArray(x.size) { x[it] * x[it] }
            val v = box(sq, w, h, r)
            val a = FloatArray(x.size); val b = FloatArray(x.size)
            for (i in x.indices) {
                val varI = (v[i] - m[i] * m[i]).coerceAtLeast(0f)
                a[i] = varI / (varI + eps); b[i] = m[i] - a[i] * m[i]
            }
            return box(a, w, h, r) to box(b, w, h, r)
        }

        /** Sfocatura gaussiana 5×5 (1 4 6 4 1). */
        fun gauss5(x: FloatArray, w: Int, h: Int): FloatArray {
            val k = floatArrayOf(1f, 4f, 6f, 4f, 1f)
            val t = FloatArray(x.size); val o = FloatArray(x.size)
            for (y in 0 until h) for (i in 0 until w) {
                var s = 0f
                for (j in -2..2) s += k[j + 2] * x[y * w + (i + j).coerceIn(0, w - 1)]
                t[y * w + i] = s / 16f
            }
            for (y in 0 until h) for (i in 0 until w) {
                var s = 0f
                for (j in -2..2) s += k[j + 2] * t[(y + j).coerceIn(0, h - 1) * w + i]
                o[y * w + i] = s / 16f
            }
            return o
        }

        /** Base a grande raggio, da una versione ridotta della foto (pixel ARGB). */
        fun base(small: IntArray, w: Int, h: Int): Base {
            val l = FloatArray(small.size) { luma(small[it]) }
            val r = max(4, (min(w, h) * 0.03f).toInt())
            val (a, b) = guidedCoeffs(l, w, h, r, 0.01f)
            return Base(a, b, w, h)
        }
    }

    private fun sample(arr: FloatArray, base: Base, fx: Float, fy: Float): Float {
        val x = fx.coerceIn(0f, (base.w - 1).toFloat()); val y = fy.coerceIn(0f, (base.h - 1).toFloat())
        val x0 = x.toInt(); val y0 = y.toInt(); val x1 = min(x0 + 1, base.w - 1); val y1 = min(y0 + 1, base.h - 1)
        val ax = x - x0; val ay = y - y0
        val p = arr[y0 * base.w + x0] * (1 - ax) + arr[y0 * base.w + x1] * ax
        val q = arr[y1 * base.w + x0] * (1 - ax) + arr[y1 * base.w + x1] * ax
        return p * (1 - ay) + q * ay
    }

    /**
     * Elabora un blocco. [px] contiene il blocco con il margine (tw×th), posizionato in (ox, oy) nella foto intera W×H.
     * Restituisce i pixel elaborati dell'intero blocco (il chiamante scrive solo la parte interna).
     */
    fun processTile(px: IntArray, tw: Int, th: Int, ox: Int, oy: Int, fullW: Int, fullH: Int, base: Base): IntArray {
        val n = tw * th
        val l = FloatArray(n) { luma(px[it]) + 1e-4f }
        // 1) pulizia del rumore che rispetta i contorni
        val (ma, mb) = guidedCoeffs(l, tw, th, 2, eps)
        val ld = FloatArray(n) { ma[it] * l[it] + mb[it] }
        // 2) nitidezza sull'immagine pulita + texture originale
        val blur = gauss5(gauss5(ld, tw, th), tw, th)
        val out = IntArray(n)
        val sx = base.w.toFloat() / fullW; val sy = base.h.toFloat() / fullH
        for (y in 0 until th) for (x in 0 until tw) {
            val i = y * tw + x
            val ls = ld[i] + sharp * 1.2f * (ld[i] - blur[i]) + texture * (l[i] - ld[i])
            // 3-4) base, profondità e luce
            val gx = (ox + x + 0.5f) * sx - 0.5f; val gy = (oy + y + 0.5f) * sy - 0.5f
            val bse = (sample(base.a, base, gx, gy) * ls + sample(base.b, base, gx, gy)).coerceIn(0f, 1f)
            val d = ls - bse
            val bb = bse + shadows * 0.5f * (1 - bse) * (1 - bse) * (1 - bse) * bse * 4f -
                highlights * 0.5f * bse * bse * bse * (1 - bse) * 4f
            val lo = (bb + (1 + clarity) * d).coerceIn(0f, 1f)
            val ratio = lo / l[i]
            val p = px[i]
            var r = ((p shr 16) and 0xFF) / 255f * ratio
            var g = ((p shr 8) and 0xFF) / 255f * ratio
            var b = (p and 0xFF) / 255f * ratio
            r = r.coerceIn(0f, 1f); g = g.coerceIn(0f, 1f); b = b.coerceIn(0f, 1f)
            // 5) vivacità con pelle protetta
            if (vibrance > 0f) {
                val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
                val sat = (mx - mn) / (mx + 1e-4f)
                val skin = if (r > g && g > b && r - b < 0.45f) 1f else 0f
                val k = vibrance * (1 - sat) * (1 - 0.6f * skin)
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                r = (lum + (r - lum) * (1 + k)).coerceIn(0f, 1f)
                g = (lum + (g - lum) * (1 + k)).coerceIn(0f, 1f)
                b = (lum + (b - lum) * (1 + k)).coerceIn(0f, 1f)
            }
            out[i] = (p and -0x1000000) or ((r * 255f + 0.5f).toInt() shl 16) or ((g * 255f + 0.5f).toInt() shl 8) or (b * 255f + 0.5f).toInt()
        }
        return out
    }
}
