package it.dd.watermark.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoEditTest {
    @Test fun originaleSenzaModificheTieneTutto() {
        val c = EditGeometry.crop(4000, 3000, PhotoEdit())
        assertEquals(CropBox(0, 0, 4000, 3000), c)
        assertEquals(4000 to 3000, EditGeometry.outputSize(4000, 3000, PhotoEdit()))
    }

    @Test fun quadratoCentrato() {
        val c = EditGeometry.crop(4000, 3000, PhotoEdit(aspect = CropAspect.SQUARE))
        assertEquals(CropBox(500, 0, 3000, 3000), c)
    }

    @Test fun ritaglioNonEsceDallaFoto() {
        val c = EditGeometry.crop(4000, 3000, PhotoEdit(aspect = CropAspect.SQUARE, zoom = 2f, cx = 1f, cy = 0f))
        assertEquals(1500, c.width)
        assertEquals(4000 - 1500, c.left)
        assertEquals(0, c.top)
    }

    @Test fun verticaleSuFotoOrizzontale() {
        val c = EditGeometry.crop(6000, 4000, PhotoEdit(aspect = CropAspect.STORY))
        assertEquals(4000, c.height)
        assertEquals(2250, c.width)
    }

    @Test fun rotazioneScambiaLati() {
        assertEquals(3000 to 4000, EditGeometry.outputSize(4000, 3000, PhotoEdit(quarterTurns = 1)))
        assertEquals(4000 to 3000, EditGeometry.outputSize(4000, 3000, PhotoEdit(quarterTurns = -2)))
    }

    @Test fun ridimensionaSoloInGiu() {
        assertEquals(2048 to 1536, EditGeometry.outputSize(4000, 3000, PhotoEdit(maxSide = 2048)))
        assertEquals(1000 to 800, EditGeometry.outputSize(1000, 800, PhotoEdit(maxSide = 2048)))
    }

    @Test fun coloreNeutroEIdentita() {
        val m = ColorAdjust.matrix(PhotoEdit())
        val c = ColorAdjust.apply(m, 120f, 60f, 200f)
        assertEquals(120f, c[0], 0.01f); assertEquals(60f, c[1], 0.01f); assertEquals(200f, c[2], 0.01f)
        assertTrue(PhotoEdit().isIdentity)
    }

    @Test fun esposizioneSchiarisceEDesaturazioneRendeGrigio() {
        val light = ColorAdjust.apply(ColorAdjust.matrix(PhotoEdit(exposure = 1f)), 50f, 50f, 50f)
        assertEquals(100f, light[0], 0.5f)
        val grey = ColorAdjust.apply(ColorAdjust.matrix(PhotoEdit(saturation = -1f)), 200f, 40f, 40f)
        assertEquals(grey[0], grey[1], 0.5f); assertEquals(grey[1], grey[2], 0.5f)
    }

    @Test fun applicaATutteTieneIlCentroDiOgniFoto() {
        val mine = PhotoEdit(cx = 0.2f, cy = 0.8f)
        val style = PhotoEdit(exposure = 0.3f, aspect = CropAspect.SQUARE, cx = 0.9f)
        val r = mine.styleFrom(style)
        assertEquals(0.2f, r.cx); assertEquals(0.8f, r.cy); assertEquals(0.3f, r.exposure); assertEquals(CropAspect.SQUARE, r.aspect)
    }
}
