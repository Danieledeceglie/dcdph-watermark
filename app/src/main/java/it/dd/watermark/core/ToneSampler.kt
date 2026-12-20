package it.dd.watermark.core

import android.graphics.Bitmap

/** Campiona una griglia nell'area del logo per misurare lo sfondo (usato sia per l'anteprima sia per le foto). */
object ToneSampler {
    const val GRID = 48

    fun meanLuma(background: Bitmap, logo: Bitmap, r: LogoRect, grid: Int = GRID): Float? {
        val n = grid * grid
        val bg = IntArray(n)
        val alpha = IntArray(n)
        var k = 0
        for (j in 0 until grid) {
            val fy = (j + 0.5f) / grid
            val y = (r.top + fy * r.height).toInt().coerceIn(0, background.height - 1)
            val ly = (fy * logo.height).toInt().coerceIn(0, logo.height - 1)
            for (i in 0 until grid) {
                val fx = (i + 0.5f) / grid
                val x = (r.left + fx * r.width).toInt().coerceIn(0, background.width - 1)
                val lx = (fx * logo.width).toInt().coerceIn(0, logo.width - 1)
                bg[k] = background.getPixel(x, y)
                alpha[k] = logo.getPixel(lx, ly) ushr 24
                k++
            }
        }
        return AdaptiveTone.meanUnderLogo(bg, alpha)
    }

    fun tintFor(background: Bitmap, logo: Bitmap, r: LogoRect, color: LogoColor, grid: Int = GRID): Int? =
        AdaptiveTone.tint(color, if (color == LogoColor.AUTO) meanLuma(background, logo, r, grid) else null)
}
