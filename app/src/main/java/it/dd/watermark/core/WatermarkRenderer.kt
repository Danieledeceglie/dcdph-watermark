package it.dd.watermark.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import kotlin.math.roundToInt

object WatermarkRenderer {
    /** @param seed usato dalla modalità motivo (diverso per ogni foto, stabile per la stessa foto). */
    fun draw(target: Bitmap, logo: Bitmap, cfg: WatermarkConfig, seed: Long = 0L) {
        if (cfg.placement == Placement.PATTERN) drawPattern(target, logo, cfg, seed) else drawSingle(target, logo, cfg)
    }

    private fun paint(cfg: WatermarkConfig, tint: Int?) =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
            alpha = (cfg.opacity.coerceIn(0f, 1f) * 255).roundToInt()
            if (tint != null) colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
        }

    /** Riduce il logo se molto più grande della destinazione, per evitare aliasing. */
    private fun scaledFor(logo: Bitmap, w: Float, h: Float): Bitmap =
        if (logo.width > w * 2) Bitmap.createScaledBitmap(logo, w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1), true)
        else logo

    private fun drawSingle(target: Bitmap, logo: Bitmap, cfg: WatermarkConfig) {
        val r = WatermarkGeometry.compute(target.width, target.height, logo.width, logo.height, cfg)
        // Il colore va deciso prima di disegnare, misurando la foto originale sotto il logo.
        val tint = ToneSampler.tintFor(target, logo, r, cfg.color)
        val src = scaledFor(logo, r.width, r.height)
        Canvas(target).drawBitmap(src, null, RectF(r.left, r.top, r.right, r.bottom), paint(cfg, tint))
        if (src !== logo) src.recycle()
    }

    private fun drawPattern(target: Bitmap, logo: Bitmap, cfg: WatermarkConfig, seed: Long) {
        val stamps = PatternGeometry.compute(target.width, target.height, logo.width, logo.height, cfg, seed)
        if (stamps.isEmpty()) return
        // Colori misurati tutti prima di disegnare, così un logo non influenza quello vicino.
        val tints = stamps.map { ToneSampler.tintFor(target, logo, it.box(), cfg.color, grid = 16) }
        val maxW = stamps.maxOf { it.width }
        val src = scaledFor(logo, maxW, maxW * logo.height / logo.width)
        val canvas = Canvas(target)
        stamps.forEachIndexed { i, st ->
            canvas.save()
            canvas.rotate(st.rotation, st.cx, st.cy)
            canvas.drawBitmap(src, null,
                RectF(st.cx - st.width / 2, st.cy - st.height / 2, st.cx + st.width / 2, st.cy + st.height / 2),
                paint(cfg, tints[i]))
            canvas.restore()
        }
        if (src !== logo) src.recycle()
    }
}
