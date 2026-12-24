package it.dd.watermark.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagListsTest {
    private val regionali = Meet("Regionali", "2026-09-12", "Bari")
    private val awards = Meet("4 Awards", "2026-12-21", "Molfetta")

    @Test fun pettoraleEGaraCambianoPerEvento() {
        val l = TagLists()
            .withMeet(regionali).withMeet(awards)
            .withEntry(Entry(regionali.id, "Marco Rossi", "188", "80 m"), "Paolo Sasso")
            .withEntry(Entry(awards.id, "Marco Rossi", "12", "Lungo"))
        assertEquals("188", l.entry(regionali.id, "marco rossi")?.bib)
        assertEquals("Lungo", l.entry(awards.id, "Marco Rossi")?.race)
        assertEquals("Marco Rossi", l.athleteByBib("12", awards.id)?.name)
        assertNull(l.athleteByBib("188", awards.id))
        assertEquals("Paolo Sasso", l.athletes.single().team)
        assertEquals(listOf(awards, regionali), l.meetsByDate)
    }

    @Test fun salvataggioERilettura() {
        val l = TagLists().withMeet(regionali).withEntry(Entry(regionali.id, "Anna Verdi", "7", "60 hs"), "DAI")
        val back = TagLists.decode(l.encode())
        assertEquals(l.meets, back.meets)
        assertEquals(l.entries, back.entries)
        assertEquals("12/09/2026 · Regionali · Bari", back.meets.single().label)
    }

    @Test fun rinominareEventoTieneGliIscritti() {
        val l = TagLists().withMeet(regionali).withEntry(Entry(regionali.id, "Anna Verdi", "7"))
        val moved = l.withMeet(Meet("Regionali indoor", "2026-09-12", "Bari"), replacing = regionali.id)
        assertEquals(1, moved.entriesFor(Meet("Regionali indoor", "2026-09-12").id).size)
        assertEquals(0, moved.withoutMeet(Meet("Regionali indoor", "2026-09-12").id).entries.size)
    }

    @Test fun imparaDallaFoto() {
        val l = TagLists().withMeet(awards)
            .learn(PhotoTags(athlete = "Luca Bianchi", bib = "33", race = "150 m", event = awards.id, team = "DAI"))
        assertEquals("33", l.entry(awards.id, "Luca Bianchi")?.bib)
        assertEquals("", l.athletes.single().bib)
    }
}
