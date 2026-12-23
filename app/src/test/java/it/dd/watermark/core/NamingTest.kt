package it.dd.watermark.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NamingTest {
    @Test fun outputName_jpegAndHeic() {
        assertEquals("IMG_20261220_091100_DD.jpg", Naming.outputName("IMG_20261220_091100.jpg", "image/jpeg"))
        assertEquals("IMG_1_DD.jpg", Naming.outputName("IMG_1.HEIC", "image/heic"))
        assertEquals("DSC_0042_DD.jpg", Naming.outputName("DSC_0042.JPG", "image/jpeg"))
    }

    @Test fun outputName_pngKeepsPng() {
        assertEquals("schermata_DD.png", Naming.outputName("schermata.png", "image/png"))
        assertEquals("image/png", Naming.outputMime("image/png"))
        assertEquals("image/jpeg", Naming.outputMime("image/webp"))
    }

    @Test fun supportedMime() {
        assertTrue(Naming.isSupportedMime("image/jpeg"))
        assertTrue(Naming.isSupportedMime("IMAGE/HEIC"))
        assertFalse(Naming.isSupportedMime("image/x-nikon-nef"))
        assertFalse(Naming.isSupportedMime("image/x-adobe-dng"))
        assertFalse(Naming.isSupportedMime(null))
    }

    @Test fun ownOutputDetection() {
        val own = setOf("DD Watermark", "DanieledeCeglie")
        assertTrue(Naming.isOwnOutput("DCIM/DD Watermark/", own))
        assertTrue(Naming.isOwnOutput("dcim/danieledeceglie", own))
        assertFalse(Naming.isOwnOutput("DCIM/Camera/", own))
        assertFalse(Naming.isOwnOutput(null, own))
    }

    @Test fun albumNameSanitizing() {
        assertEquals("DanieledeCeglie", Naming.sanitizeAlbum("  DanieledeCeglie  "))
        assertEquals("Foto Instagram", Naming.sanitizeAlbum("Foto/Instagram"))
        assertEquals("A B", Naming.sanitizeAlbum("A:*?  B"))
        assertEquals(Naming.DEFAULT_ALBUM, Naming.sanitizeAlbum("  /// "))
        assertEquals(Naming.DEFAULT_ALBUM, Naming.sanitizeAlbum(null))
        assertEquals("Pictures/DCD Watermark/Viaggi 2026/", Naming.relativePathFor("Viaggi 2026"))
        assertEquals("Pictures/DCD Watermark/", Naming.relativePathFor("DCD Watermark"))
        assertEquals("Viaggi 2026", Naming.albumOf("Pictures/DCD Watermark/Viaggi 2026/"))
        assertEquals("4 awards", Naming.albumOf("DCIM/4 awards/"))
        assertTrue(Naming.isOwnOutput("Pictures/DCD Watermark/4 awards/", emptyList()))
    }

    @Test fun sourceKey_isStableAndDistinct() {
        assertEquals(Naming.sourceKey("a.jpg", 10, 5), Naming.sourceKey("a.jpg", 10, 5))
        assertNotEquals(Naming.sourceKey("a.jpg", 10, 5), Naming.sourceKey("a.jpg", 11, 5))
    }
}
