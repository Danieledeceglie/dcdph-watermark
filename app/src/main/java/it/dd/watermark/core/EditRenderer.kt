package it.dd.watermark.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint

/** Applica geometria (rotazione, raddrizza, specchio, ritaglio, dimensione) e poi luce/colore/nitidezza. */
object EditRenderer {
    /** @param crop false = foto intera (serve per l'anteprima con il riquadro di ritaglio) */
    fun render(src: Bitmap, e: PhotoEdit, crop: Boolean = true, maxSideOverride: Int? = null, pixels: Boolean = true): Bitmap {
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
        if (e.straighten != 0f) {
            val k = EditGeometry.straightenScale(rw, rh, e.straighten)
            m.postRotate(e.straighten, rw / 2f, rh / 2f)
            m.postScale(k, k, rw / 2f, rh / 2f)
        }
        m.postTranslate(-c.left.toFloat(), -c.top.toFloat())
        m.postScale(s, s)
        val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG or Paint.ANTI_ALIAS_FLAG))
        if (pixels && e.hasPixelWork) applyPixels(out, e)
        return out
    }

    /** Luce, colore, nitidezza, definizione e vignettatura, a blocchi di righe per non occupare troppa memoria. */
    fun applyPixels(bmp: Bitmap, e: PhotoEdit) {
        val w = bmp.width; val h = bmp.height
        // Nitidezza: sfocatura ~ 1/3 (raggio di pochi pixel sulla foto intera, proporzionato sull'anteprima).
        val fineDiv = if (maxOf(w, h) > 4500) 3 else 2
        val fine = if (e.sharpen != 0f) blur(bmp, fineDiv) else null
        val medium = if (e.sharpen != 0f) blur(bmp, fineDiv * 4) else null
        val coarse = if (e.clarity != 0f) blur(bmp, (maxOf(w, h) / 60).coerceAtLeast(4)) else null
        val pass = PixelPass(e, w, h)
        val band = (262_144 / w).coerceIn(1, h)
        val row = IntArray(w * band)
        var y = 0
        while (y < h) {
            val n = minOf(band, h - y)
            bmp.getPixels(row, 0, w, 0, y, w, n)
            pass.process(row, y, n, fine, coarse, medium)
            bmp.setPixels(row, 0, w, 0, y, w, n)
            y += n
        }
    }

    /** Versione sfocata ottenuta riducendo per metà più volte (media 2x2 a ogni passo). */
    private fun blur(src: Bitmap, div: Int): PixelPass.Blur {
        var cur = src
        var f = 1
        while (f * 2 <= div && cur.width > 8 && cur.height > 8) {
            val next = Bitmap.createScaledBitmap(cur, cur.width / 2, cur.height / 2, true)
            if (cur !== src) cur.recycle()
            cur = next; f *= 2
        }
        if (f < div) {
            val next = Bitmap.createScaledBitmap(cur, (src.width / div).coerceAtLeast(2), (src.height / div).coerceAtLeast(2), true)
            if (cur !== src) cur.recycle()
            cur = next
        }
        val px = IntArray(cur.width * cur.height)
        cur.getPixels(px, 0, cur.width, 0, 0, cur.width, cur.height)
        val b = PixelPass.Blur(px, cur.width, cur.height, src.width, src.height)
        if (cur !== src) cur.recycle()
        return b
    }
}
