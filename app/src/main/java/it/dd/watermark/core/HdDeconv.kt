package it.dd.watermark.core

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max

import kotlin.math.sqrt

/**
 * "Linee HD": deconvoluzione (Richardson-Lucy) che recupera la nitidezza persa per la leggera sfocatura
 * di obiettivo e messa a fuoco. Non inventa dettagli: ricostruisce solo quelli che la sfocatura ha ammorbidito,
 * quindi volti e forme restano identici. Con soglia anti-grana e limite anti-alone.
 * Senza dipendenze Android (testabile); lavora a blocchi con margine.
 */
class HdDeconv(private val sigma: Float, strength: Float, private val iterations: Int = 8) {
    private val mix = strength.coerceIn(0f, 1.5f)
    private val kernel = gaussian(sigma)

    companion object {
        /** Sfocatura stimata in proporzione alla risoluzione (tarata su foto reflex da 32 MP: σ ≈ 2,2 px). */
        fun sigmaFor(maxSide: Int) = (2.2f * maxSide / 6960f).coerceIn(0.6f, 2.6f)

        /** Margine dei blocchi perché non si vedano giunte. */
        fun marginFor(sigma: Float) = ceil(12f * sigma).toInt() + 4

        fun gaussian(s: Float): FloatArray {
            val r = max(1, ceil(3f * s).toInt())
            val k = FloatArray(2 * r + 1) { val x = (it - r).toFloat(); exp(-x * x / (2 * s * s)) }
            val sum = k.sum(); for (i in k.indices) k[i] /= sum
            return k
        }

        fun blur(src: FloatArray, w: Int, h: Int, k: FloatArray, tmp: FloatArray, out: FloatArray) {
            val r = k.size / 2
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    var s = 0f
                    for (j in -r..r) s += k[j + r] * src[row + (x + j).coerceIn(0, w - 1)]
                    tmp[row + x] = s
                }
            }
            for (y in 0 until h) for (x in 0 until w) {
                var s = 0f
                for (j in -r..r) s += k[j + r] * tmp[(y + j).coerceIn(0, h - 1) * w + x]
                out[y * w + x] = s
            }
        }

        /** Minimo/massimo locale 5×5 (per il limite anti-alone). */
        fun minMax5(src: FloatArray, w: Int, h: Int): Pair<FloatArray, FloatArray> {
            val tmn = FloatArray(src.size); val tmx = FloatArray(src.size)
            for (y in 0 until h) for (x in 0 until w) {
                var mn = Float.MAX_VALUE; var mx = -Float.MAX_VALUE
                for (j in -2..2) { val v = src[y * w + (x + j).coerceIn(0, w - 1)]; if (v < mn) mn = v; if (v > mx) mx = v }
                tmn[y * w + x] = mn; tmx[y * w + x] = mx
            }
            val mn = FloatArray(src.size); val mx = FloatArray(src.size)
            for (y in 0 until h) for (x in 0 until w) {
                var a = Float.MAX_VALUE; var b = -Float.MAX_VALUE
                for (j in -2..2) { val i = (y + j).coerceIn(0, h - 1) * w + x; if (tmn[i] < a) a = tmn[i]; if (tmx[i] > b) b = tmx[i] }
                mn[y * w + x] = a; mx[y * w + x] = b
            }
            return mn to mx
        }
    }

    /** Elabora un blocco tw×th (margine compreso) e restituisce i nuovi pixel. */
    fun processTile(px: IntArray, tw: Int, th: Int): IntArray {
        val n = tw * th
        val l = FloatArray(n) { WowEnhancer.luma(px[it]) }
        // Pulizia leggerissima del rumore che rispetta i contorni (guided filter, raggio 1).
        val (ga, gb) = WowEnhancer.guidedCoeffs(l, tw, th, 1, (4f / 255f) * (4f / 255f))
        val ld = FloatArray(n) { (ga[it] * l[it] + gb[it]) * 255f + 1f }
        // Richardson-Lucy accelerato (esponente 1,5).
        val u = ld.copyOf()
        val tmp = FloatArray(n); val est = FloatArray(n); val corr = FloatArray(n)
        repeat(iterations) {
            blur(u, tw, th, kernel, tmp, est)
            for (i in 0 until n) est[i] = ld[i] / (est[i] + 1e-3f)
            blur(est, tw, th, kernel, tmp, corr)
            for (i in 0 until n) { val c = corr[i].coerceIn(0.2f, 5f); u[i] = (u[i] * c * sqrt(c)).coerceIn(0f, 300f) }
        }
        val (mn, mx) = minMax5(ld, tw, th)
        val out = IntArray(n)
        for (i in 0 until n) {
            val ui = u[i].coerceIn(mn[i] - 4f, mx[i] + 4f)
            var d = ui - ld[i]
            d = if (d > 1.5f) d - 1.5f else if (d < -1.5f) d + 1.5f else 0f   // soglia anti-grana
            val l0 = l[i] * 255f + 1f
            val lo = (ld[i] + mix * d + 0.6f * (l0 - ld[i])).coerceIn(0f, 256f)
            val ratio = lo / l0
            val p = px[i]
            val r = (((p shr 16) and 0xFF) * ratio + 0.5f).toInt().coerceIn(0, 255)
            val g = (((p shr 8) and 0xFF) * ratio + 0.5f).toInt().coerceIn(0, 255)
            val b = ((p and 0xFF) * ratio + 0.5f).toInt().coerceIn(0, 255)
            out[i] = (p and -0x1000000) or (r shl 16) or (g shl 8) or b
        }
        return out
    }

}
