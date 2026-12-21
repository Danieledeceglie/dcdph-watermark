package it.dd.watermark.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint

/** Applica rotazione, specchio, ritaglio, ridimensionamento e colore in un solo passaggio (una sola copia in memoria). */
object EditRenderer {
    /** @param crop false = foto intera (serve per l'anteprima con il riquadro di ritaglio) */
    fun render(src: Bitmap, e: PhotoEdit, crop: Boolean = true, maxSideOverride: Int? = null): Bitmap {
        val t = e.turns
        val (rw, rh) = EditGeometry.rotatedSize(src.width, src.height, t)
        val c = if (crop) EditGeometry.crop(rw, rh, e) else CropBox(0, 0, rw, rh)
        val s = EditGeometry.scale(c.width, c.height, maxSideOverride ?: e.maxSide)
        val ow = (c.width * s).toInt().coerceAtLeast(1)
        val oh = (c.height * s).toInt().coerceAtLeast(1)
        val m = Matrix()
        when (t) {
            1 -> { m.postRotate(90f); m.postTranslate(src.height.toFloat(), 0f) }
            2 -> { m.postRotate(180f); m.postTranslate(src.width.toFloat(), src.height.toFloat()) }
            3 -> { m.postRotate(270f); m.postTranslate(0f, src.width.toFloat()) }
        }
        if (e.flip) { m.postScale(-1f, 1f); m.postTranslate(rw.toFloat(), 0f) }
        m.postTranslate(-c.left.toFloat(), -c.top.toFloat())
        m.postScale(s, s)
        val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (e.hasColor) paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(ColorAdjust.matrix(e)))
        Canvas(out).drawBitmap(src, m, paint)
        return out
    }
}
