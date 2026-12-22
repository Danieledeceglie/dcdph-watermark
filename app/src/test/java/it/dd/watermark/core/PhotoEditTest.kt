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

    @Test fun luminositaSchiarisceSenzaBruciare() {
        val l = ToneCurve.lut(PhotoEdit(exposure = 1f))
        assertTrue(l[60] > 90)
        assertTrue(l[230] < 255)      // i chiari non vanno a bianco pieno
        assertEquals(255, l[255])
        val grey = ColorAdjust.apply(ColorAdjust.matrix(PhotoEdit(saturation = -1f)), 200f, 40f, 40f)
        assertEquals(grey[0], grey[1], 0.5f); assertEquals(grey[1], grey[2], 0.5f)
    }

    @Test fun autoNonBruciaUnaFotoGiaLuminosa() {
        val px = IntArray(1000) { val v = 120 + it % 136; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        val e = AutoEnhance.suggest(px)
        assertTrue(e.exposure <= 0f)
        assertEquals(0f, e.whites)
        val l = ToneCurve.lut(e)
        assertTrue(l[240] <= 245)
    }

    @Test fun elenchiTag() {
        var l = TagLists().withTeam("Paolo Sasso").withTeam("paolo sasso").withAlbum("Gare 2026")
            .withAthlete(Athlete("Marco Rossi", "#188", "Paolo Sasso"))
        assertEquals(1, l.teams.size)
        assertEquals("188", l.athleteByBib("188")?.bib)
        assertEquals("Marco Rossi", l.athleteByBib("#188")?.name)
        l = l.learn(PhotoTags(album = "Gare 2026", team = "DAI", athlete = "Luca Bianchi", bib = "7", race = "Trofeo"))
        assertEquals(listOf("DAI", "Paolo Sasso"), l.teams)
        assertEquals(l, TagLists.decode(l.encode()))
        assertTrue(l.withoutAthlete("Marco Rossi").athletes.none { it.name == "Marco Rossi" })
    }

    @Test fun applicaATutteTieneIlCentroDiOgniFoto() {
        val mine = PhotoEdit(cx = 0.2f, cy = 0.8f)
        val style = PhotoEdit(exposure = 0.3f, aspect = CropAspect.SQUARE, cx = 0.9f)
        val r = mine.styleFrom(style)
        assertEquals(0.2f, r.cx); assertEquals(0.8f, r.cy); assertEquals(0.3f, r.exposure); assertEquals(CropAspect.SQUARE, r.aspect)
    }

    @Test fun curvaNeutraEIdentita() {
        val l = ToneCurve.lut(PhotoEdit())
        for (i in 0..255) assertEquals(i, l[i])
    }

    @Test fun ombreAlzanoISoloScuri() {
        val l = ToneCurve.lut(PhotoEdit(shadows = 1f))
        assertTrue(l[50] > 55)
        assertEquals(255, l[255]); assertEquals(0, l[0])
    }

    @Test fun nitidezzaAumentaIlContrastoDelBordo() {
        val w = 8; val h = 1
        val row = IntArray(w) { if (it < 4) 0xFF505050.toInt() else 0xFFB0B0B0.toInt() }
        val blurPx = IntArray(4) { 0xFF808080.toInt() }
        val pass = PixelPass(PhotoEdit(sharpen = 1f), w, h)
        pass.process(row, 0, 1, PixelPass.Blur(blurPx, 4, 1, w, h), null)
        assertTrue((row[0] and 0xFF) < 0x50)
        assertTrue((row[7] and 0xFF) > 0xB0)
    }

    @Test fun autoSchiarisceUnaFotoScura() {
        val px = IntArray(1000) { val v = 20 + it % 60; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        val e = AutoEnhance.suggest(px)
        assertTrue(e.exposure > 0f)
        assertTrue(e.sharpen > 0f)
        assertEquals("AUTO", e.look)
    }

    @Test fun tagDescrizioneENomeFile() {
        val t = PhotoTags(album = "Gare", team = "Paolo Sasso", athlete = "Marco Rossi", bib = "#188", race = "Trofeo")
        assertEquals("Marco Rossi · #188 · Trofeo · Paolo Sasso", t.description())
        assertEquals("188_Marco-Rossi", t.fileHint())
        assertEquals("IMG_1_188_Marco-Rossi_DD.jpg", Naming.outputName("IMG_1.jpg", "image/jpeg", t.fileHint()))
    }

    @Test fun raddrizzaIngrandisceQuantoBasta() {
        assertEquals(1f, EditGeometry.straightenScale(4000, 3000, 0f))
        assertTrue(EditGeometry.straightenScale(4000, 3000, 5f) > 1.05f)
    }

    @Test fun figurinaOndeSopraESotto() {
        val w = 1080; val h = 1350
        // In alto: spessa a sinistra (stemma). In basso: spessa a destra (nome).
        assertTrue(FigurinaGeometry.top(0f, w, h) > FigurinaGeometry.top(w.toFloat(), w, h))
        assertTrue(FigurinaGeometry.bottom(0f, w, h) < FigurinaGeometry.bottom(w.toFloat(), w, h))
        assertEquals(FigurinaGeometry.thick(w, h), FigurinaGeometry.top(0f, w, h), 0.01f)
        assertEquals(FigurinaClub.EXPRIVIA, FigurinaClub.guess("A.A. Exprivia DAI Optical"))
        assertEquals(FigurinaClub.PAOLO_SASSO, FigurinaClub.guess("Polisportiva Paolo Sasso"))
        assertEquals("100 METRI  ·  12\"45", FigurinaSpec(race = "100 METRI", time = "12\"45").infoLine)
        assertEquals(54f, FigurinaGeometry.side(w), 0.01f)
    }

    @Test fun formatoFigurina() {
        val c = EditGeometry.crop(6000, 4000, PhotoEdit(aspect = CropAspect.FIGURINA))
        assertEquals(4000, c.height)
        assertEquals(4.9f / 6.5f, c.width.toFloat() / c.height, 0.002f)
    }

    @Test fun fotoNitidaNonAmplificaLaGrana() {
        // Zona piatta con piccola grana (±2): non deve aumentare.
        val w = 8
        val row = IntArray(w) { val v = if (it % 2 == 0) 0x7E else 0x82; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        val flat = IntArray(4) { 0xFF808080.toInt() }
        val pass = PixelPass(PhotoEdit(sharpen = 1f), w, 1)
        pass.process(row, 0, 1, PixelPass.Blur(flat, 4, 1, w, 1), null, PixelPass.Blur(flat, 4, 1, w, 1))
        row.forEach { assertTrue(kotlin.math.abs((it and 0xFF) - 0x80) <= 2) }
    }

    @Test fun fotoWowNonSpostaIContorniEPulisceIlPiatto() {
        val w = 40; val h = 40
        // Metà scura e metà chiara, con un po' di grana.
        val px = IntArray(w * h) { i ->
            val x = i % w; val v = (if (x < 20) 60 else 190) + (if ((i * 7) % 3 == 0) 3 else -3)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val small = IntArray(10 * 10) { i -> val v = if (i % 10 < 5) 60 else 190; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        val out = WowEnhancer(1f).processTile(px, w, h, 0, 0, w, h, WowEnhancer.base(small, 10, 10))
        // Il bordo resta tra la colonna 19 e 20 (nessuna forma spostata): a sinistra scuro, a destra chiaro.
        for (y in 5 until 35) {
            assertTrue((out[y * w + 17] and 0xFF) < 128)
            assertTrue((out[y * w + 22] and 0xFF) > 128)
        }
        // Grana nella zona piatta: non aumenta.
        val flat = (5 until 35).map { out[it * w + 8] and 0xFF }
        assertTrue(flat.max() - flat.min() <= 8)
    }

    @Test fun lineeHdRendonoPiuNettoUnBordoSfocatoSenzaSpostarlo() {
        val w = 48; val h = 8
        // Bordo sfumato su 6 pixel tra 60 e 190.
        val px = IntArray(w * h) { i ->
            val x = i % w; val v = (60 + 130 * ((x - 21).coerceIn(0, 6) / 6f)).toInt()
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val out = HdDeconv(1.5f, 1f).processTile(px, w, h)
        val y = 4
        val before = (px[y * w + 25] and 0xFF) - (px[y * w + 23] and 0xFF)
        val after = (out[y * w + 25] and 0xFF) - (out[y * w + 23] and 0xFF)
        assertTrue(after > before)                              // transizione più ripida = linea più netta
        assertTrue((out[y * w + 5] and 0xFF) in 55..65)        // zone piatte invariate
        assertTrue((out[y * w + 42] and 0xFF) in 185..195)
        assertEquals(2.2f, HdDeconv.sigmaFor(6960), 0.01f)
    }
}
