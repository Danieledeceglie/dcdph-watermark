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
        assertTrue(Naming.isOwnOutput("DCIM/DD Watermark/"))
        assertTrue(Naming.isOwnOutput("dcim/dd watermark"))
        assertFalse(Naming.isOwnOutput("DCIM/Camera/"))
        assertFalse(Naming.isOwnOutput(null))
    }

    @Test fun sourceKey_isStableAndDistinct() {
        assertEquals(Naming.sourceKey("a.jpg", 10, 5), Naming.sourceKey("a.jpg", 10, 5))
        assertNotEquals(Naming.sourceKey("a.jpg", 10, 5), Naming.sourceKey("a.jpg", 11, 5))
    }
}
