package it.dd.watermark

import it.dd.watermark.publish.CloudEvents
import org.junit.Assert.assertEquals
import org.junit.Test

class CloudEventsTest {
    @Test fun cartellaPerAnnoEData() {
        assertEquals("2026/2026-12-20 Taranto Indoor", CloudEvents.folderFor("Taranto Indoor", "2026-12-20"))
    }
    @Test fun caratteriVietatiTolti() {
        assertEquals("2026/2026-06-01 Gara A B", CloudEvents.folderFor("Gara A/B", "2026-06-01"))
    }
    @Test fun senzaData() {
        assertEquals("Senza data/Open day", CloudEvents.folderFor("  Open   day ", ""))
    }
}
