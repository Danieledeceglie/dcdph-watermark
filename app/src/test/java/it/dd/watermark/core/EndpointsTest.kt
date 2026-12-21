package it.dd.watermark.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EndpointsTest {
    @Test fun siteApiVariants() {
        assertEquals("https://www.danieledeceglie.it/api/dcd-app.php", Endpoints.siteApi("www.danieledeceglie.it"))
        assertEquals("https://www.danieledeceglie.it/api/dcd-app.php", Endpoints.siteApi("https://www.danieledeceglie.it/"))
        assertEquals("https://sito.it/api/dcd-app.php", Endpoints.siteApi(" https://sito.it/api/dcd-app.php "))
        assertNull(Endpoints.siteApi(""))
        assertNull(Endpoints.siteApi("https://"))
        assertNull(Endpoints.siteApi("localhost"))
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
