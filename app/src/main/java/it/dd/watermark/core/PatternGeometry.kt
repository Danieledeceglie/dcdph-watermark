package it.dd.watermark.core

import kotlin.math.ceil
import kotlin.math.min
import kotlin.random.Random

/** Una copia del logo nel motivo: centro, dimensioni (prima della rotazione) e rotazione in gradi. */
data class Stamp(val cx: Float, val cy: Float, val width: Float, val height: Float, val rotation: Float) {
    /** Rettangolo non ruotato centrato sul punto, usato per misurare lo sfondo. */
    fun box() = LogoRect(cx - width / 2, cy - height / 2, width, height)
}

/**
 * Motivo casuale su tutta la foto: griglia sfalsata con spostamenti e rotazioni casuali.
 * Il seme deriva dalla foto, quindi rielaborare la stessa foto produce lo stesso motivo.
 */
object PatternGeometry {
    const val MIN_SIZE = 4f
    const val MAX_SIZE = 35f
    const val MAX_ROTATION = 35f
    private val spacing = floatArrayOf(3.2f, 2.6f, 2.1f, 1.7f, 1.35f)

    fun compute(imageW: Int, imageH: Int, logoW: Int, logoH: Int, cfg: WatermarkConfig, seed: Long): List<Stamp> {
        require(imageW > 0 && imageH > 0 && logoW > 0 && logoH > 0)
        val shortSide = min(imageW, imageH).toFloat()
        val w = shortSide * cfg.patternSizePercent.coerceIn(MIN_SIZE, MAX_SIZE) / 100f
        val h = w * logoH / logoW
        val f = spacing[(cfg.density.coerceIn(1, 5)) - 1]
        val cellX = w * f
        val cellY = maxOf(h, w * 0.55f) * f
        val cols = ceil(imageW / cellX).toInt() + 1
        val rows = ceil(imageH / cellY).toInt() + 1
        val rnd = Random(seed)
        val out = ArrayList<Stamp>(cols * rows)
        for (r in 0 until rows) {
            val rowOffset = if (r % 2 == 1) cellX / 2 else 0f
            for (c in 0 until cols) {
                val cx = c * cellX + rowOffset + (rnd.nextFloat() - 0.5f) * cellX * 0.45f
                val cy = r * cellY + cellY / 2 + (rnd.nextFloat() - 0.5f) * cellY * 0.45f
                val rot = (rnd.nextFloat() * 2 - 1) * MAX_ROTATION
                val scale = 0.85f + rnd.nextFloat() * 0.3f
                if (cx < -w || cx > imageW + w || cy < -h || cy > imageH + h) continue
                out += Stamp(cx, cy, w * scale, h * scale, rot)
            }
        }
        return out
    }
}
