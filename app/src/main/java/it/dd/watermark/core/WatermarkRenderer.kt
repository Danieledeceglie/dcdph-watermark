package it.dd.watermark.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import kotlin.math.roundToInt

object WatermarkRenderer {
    fun draw(target: Bitmap, logo: Bitmap, cfg: WatermarkConfig) {
        val r = WatermarkGeometry.compute(target.width, target.height, logo.width, logo.height, cfg)
        // Il colore va deciso prima di disegnare, misurando la foto originale sotto il logo.
        val tint = ToneSampler.tintFor(target, logo, r, cfg.color)
        // Se il logo è molto più grande dell'area di destinazione, lo riduciamo prima per evitare aliasing.
        val src = if (logo.width > r.width * 2) {
            Bitmap.createScaledBitmap(logo, r.width.roundToInt().coerceAtLeast(1), r.height.roundToInt().coerceAtLeast(1), true)
        } else logo
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
            alpha = (cfg.opacity.coerceIn(0f, 1f) * 255).roundToInt()
            if (tint != null) colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
        }
        Canvas(target).drawBitmap(src, null, RectF(r.left, r.top, r.right, r.bottom), paint)
        if (src !== logo) src.recycle()
    }
}
