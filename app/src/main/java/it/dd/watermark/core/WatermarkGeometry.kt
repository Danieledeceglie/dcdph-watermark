package it.dd.watermark.core

import kotlin.math.min

data class LogoRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right get() = left + width
    val bottom get() = top + height
}

/** Calcolo puro (testabile su JVM) del rettangolo del logo nello spazio pixel della foto. */
object WatermarkGeometry {
    fun compute(imageW: Int, imageH: Int, logoW: Int, logoH: Int, cfg: WatermarkConfig): LogoRect {
        require(imageW > 0 && imageH > 0) { "Dimensioni foto non valide" }
        require(logoW > 0 && logoH > 0) { "Dimensioni logo non valide" }
        val shortSide = min(imageW, imageH).toFloat()
        val margin = shortSide * cfg.marginPercent.coerceIn(0f, WatermarkConfig.MAX_MARGIN) / 100f
        var w = shortSide * cfg.sizePercent.coerceIn(WatermarkConfig.MIN_SIZE, WatermarkConfig.MAX_SIZE) / 100f
        var h = w * logoH / logoW
        val availW = (imageW - 2 * margin).coerceAtLeast(1f)
        val availH = (imageH - 2 * margin).coerceAtLeast(1f)
        val scale = min(1f, min(availW / w, availH / h))
        w *= scale
        h *= scale
        val left = margin + (availW - w) * cfg.anchor.hx
        val top = margin + (availH - h) * cfg.anchor.vy
        return LogoRect(left, top, w, h)
    }
}
