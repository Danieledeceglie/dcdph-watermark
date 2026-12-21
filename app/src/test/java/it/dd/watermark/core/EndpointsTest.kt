package it.dd.watermark.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EndpointsTest {
    @Test fun siteUploadVariants() {
        assertEquals("https://www.danieledeceglie.it/galleria/upload.php", Endpoints.siteUpload("www.danieledeceglie.it/galleria"))
        assertEquals("https://sito.it/galleria/upload.php", Endpoints.siteUpload("https://sito.it/galleria/"))
        assertEquals("https://sito.it/x/upload.php", Endpoints.siteUpload(" https://sito.it/x/upload.php "))
        assertEquals("https://sito.it/galleria/", Endpoints.siteGallery("sito.it/galleria"))
        assertNull(Endpoints.siteUpload(""))
        assertNull(Endpoints.siteUpload("https://"))
    }

    @Test fun davPaths() {
        val base = "https://drive.example.it/remote.php/dav/files/daniele/"
        assertEquals("https://drive.example.it/remote.php/dav/files/daniele/DCD%20Watermark/", Endpoints.davFolder(base, "DCD Watermark"))
        assertEquals("https://drive.example.it/remote.php/dav/files/daniele/Foto/DCD%20Watermark/IMG_1_DD.jpg",
            Endpoints.davFile(base, "/Foto/DCD Watermark/", "IMG_1_DD.jpg"))
        assertEquals(listOf(
            "https://drive.example.it/remote.php/dav/files/daniele/Foto/",
            "https://drive.example.it/remote.php/dav/files/daniele/Foto/DCD/"), Endpoints.davFolderChain(base, "Foto/DCD"))
        assertEquals("https://drive.example.it/remote.php/dav/files/daniele/a/", Endpoints.davFolder(base, "../a"))
    }
}
