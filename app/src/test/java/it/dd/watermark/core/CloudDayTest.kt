package it.dd.watermark.core

import it.dd.watermark.service.CameraCloud
import org.junit.Assert.assertEquals
import org.junit.Test

class CloudDayTest {
    @Test fun cartellaDelGiorno() {
        assertEquals("2026-12-24", CameraCloud.dayFolder("DCIM/Canon EOS 90D/2026-12-24/", 0))
        assertEquals("2026-12-24 Regionali Bari", CameraCloud.dayFolder("DCIM/Canon EOS 90D/2026-12-24 Regionali Bari/", 0))
        val t = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ITALY).parse("2026-12-23 10:00")!!.time
        assertEquals("2026-12-23", CameraCloud.dayFolder("DCIM/Canon EOS 90D/", t))
    }
}
