package it.dd.watermark.core

/** Atleta in elenco: scegliendolo si compilano anche pettorale e società. */
data class Athlete(val name: String, val bib: String = "", val team: String = "") {
    val label get() = listOf(name, bib.takeIf { it.isNotBlank() }?.let { "#$it" }, team.takeIf { it.isNotBlank() })
        .filterNotNull().joinToString(" · ")
}

/** Evento (manifestazione) in una data e in un luogo: es. "4 Awards", 2026-12-21, Bari. */
data class Meet(val name: String, val date: String = "", val place: String = "") {
    /** Chiave stabile: data + nome. */
    val id get() = "${date.trim()}|${name.trim().lowercase()}"
    val label get() = listOfNotNull(itDate(date).takeIf { it.isNotBlank() }, name, place.takeIf { it.isNotBlank() }).joinToString(" · ")

    companion object {
        fun itDate(iso: String): String {
            val p = iso.trim().split('-')
            return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else iso.trim()
        }
    }
}

/** Iscrizione di un atleta a un evento: pettorale e gara cambiano da evento a evento. */
data class Entry(val meetId: String, val athlete: String, val bib: String = "", val race: String = "")

/** Elenchi per i menu a tendina dei tag. Salvati come testo semplice (una voce per riga, campi separati da tab). */
data class TagLists(
    val teams: List<String> = emptyList(),
    val albums: List<String> = emptyList(),
    val athletes: List<Athlete> = emptyList(),
    val races: List<String> = emptyList(),
    val meets: List<Meet> = emptyList(),
    val entries: List<Entry> = emptyList(),
) {
    /** Eventi dal più recente. */
    val meetsByDate get() = meets.sortedWith(compareByDescending<Meet> { it.date }.thenBy { it.name.lowercase() })

    fun meet(id: String): Meet? = meets.firstOrNull { it.id == id }

    fun withMeet(m: Meet, replacing: String? = null): TagLists {
        val clean = Meet(m.name.trim(), m.date.trim(), m.place.trim())
        if (clean.name.isEmpty()) return this
        val old = replacing ?: clean.id
        val moved = if (old != clean.id) entries.map { if (it.meetId == old) it.copy(meetId = clean.id) else it } else entries
        return copy(meets = meets.filterNot { it.id == old || it.id == clean.id } + clean, entries = moved)
    }

    fun withoutMeet(id: String) = copy(meets = meets.filterNot { it.id == id }, entries = entries.filterNot { it.meetId == id })

    fun entriesFor(meetId: String) = entries.filter { it.meetId == meetId }.sortedBy { it.athlete.lowercase() }

    fun entry(meetId: String, athlete: String) =
        entries.firstOrNull { it.meetId == meetId && it.athlete.equals(athlete.trim(), true) }

    /** Iscrive (o aggiorna) un atleta a un evento; l'atleta entra anche nell'elenco generale. */
    fun withEntry(e: Entry, team: String = ""): TagLists {
        val name = e.athlete.trim()
        if (name.isEmpty() || meet(e.meetId) == null) return this
        val old = entry(e.meetId, name)
        val merged = Entry(e.meetId, name, e.bib.trim().removePrefix("#").ifBlank { old?.bib ?: "" }, e.race.trim().ifBlank { old?.race ?: "" })
        var l = copy(entries = entries.filterNot { it.meetId == e.meetId && it.athlete.equals(name, true) } + merged)
        if (merged.race.isNotBlank()) l = l.withRace(merged.race)
        if (team.isNotBlank()) l = l.withTeam(team)
        return l.withAthlete(Athlete(name, "", team))
    }

    fun withoutEntry(meetId: String, athlete: String) =
        copy(entries = entries.filterNot { it.meetId == meetId && it.athlete.equals(athlete, true) })

    /** Atleta con quel pettorale: prima tra gli iscritti all'evento, poi nell'elenco generale. */
    fun athleteByBib(bib: String, meetId: String): Athlete? {
        val b = bib.trim().removePrefix("#")
        if (b.isEmpty()) return null
        if (meetId.isNotBlank()) entries.firstOrNull { it.meetId == meetId && it.bib == b }?.let { e ->
            return athletes.firstOrNull { it.name.equals(e.athlete, true) } ?: Athlete(e.athlete)
        }
        return athleteByBib(b)
    }

    fun withTeam(v: String) = copy(teams = addTo(teams, v))
    fun withAlbum(v: String) = copy(albums = addTo(albums, v))
    fun withRace(v: String) = copy(races = addTo(races, v))
    fun withAthlete(a: Athlete): TagLists {
        val name = a.name.trim()
        if (name.isEmpty()) return this
        val clean = Athlete(name, a.bib.trim().removePrefix("#"), a.team.trim())
        val old = athletes.firstOrNull { it.name.equals(name, true) }
        // Tiene i dati già noti se la nuova voce non li ha.
        val merged = if (old == null) clean else Athlete(name, clean.bib.ifBlank { old.bib }, clean.team.ifBlank { old.team })
        return copy(athletes = (athletes.filterNot { it.name.equals(name, true) } + merged).sortedBy { it.name.lowercase() })
    }

    fun withoutTeam(v: String) = copy(teams = teams - v)
    fun withoutAlbum(v: String) = copy(albums = albums - v)
    fun withoutRace(v: String) = copy(races = races - v)
    fun withoutAthlete(name: String) = copy(athletes = athletes.filterNot { it.name == name })

    fun athleteByBib(bib: String): Athlete? {
        val b = bib.trim().removePrefix("#")
        return if (b.isEmpty()) null else athletes.firstOrNull { it.bib == b }
    }

    /** Aggiunge agli elenchi i valori usati in una foto. */
    fun learn(t: PhotoTags): TagLists {
        var l = this
        if (t.team.isNotBlank()) l = l.withTeam(t.team)
        if (t.album.isNotBlank()) l = l.withAlbum(t.album)
        if (t.race.isNotBlank()) l = l.withRace(t.race)
        if (t.athlete.isNotBlank()) l = if (t.event.isNotBlank() && l.meet(t.event) != null)
            l.withEntry(Entry(t.event, t.athlete, t.bib, t.race), t.team)
        else l.withAthlete(Athlete(t.athlete, t.bib, t.team))
        return l
    }

    fun encode(): String = buildString {
        teams.forEach { append("T\t").append(clean(it)).append('\n') }
        albums.forEach { append("A\t").append(clean(it)).append('\n') }
        races.forEach { append("G\t").append(clean(it)).append('\n') }
        meets.forEach { append("E\t").append(clean(it.name)).append('\t').append(clean(it.date)).append('\t').append(clean(it.place)).append('\n') }
        entries.forEach { append("I\t").append(clean(it.meetId)).append('\t').append(clean(it.athlete)).append('\t').append(clean(it.bib)).append('\t').append(clean(it.race)).append('\n') }
        athletes.forEach { append("P\t").append(clean(it.name)).append('\t').append(clean(it.bib)).append('\t').append(clean(it.team)).append('\n') }
    }

    companion object {
        private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').trim()
        private fun addTo(list: List<String>, v: String): List<String> {
            val t = v.trim()
            if (t.isEmpty() || list.any { it.equals(t, true) }) return list
            return (list + t).sortedBy { it.lowercase() }
        }

        fun decode(s: String?): TagLists {
            if (s.isNullOrBlank()) return TagLists()
            var l = TagLists()
            val pending = ArrayList<Entry>()
            s.lineSequence().forEach { line ->
                val f = line.split('\t')
                when (f[0]) {
                    "T" -> l = l.withTeam(f.getOrElse(1) { "" })
                    "A" -> l = l.withAlbum(f.getOrElse(1) { "" })
                    "G" -> l = l.withRace(f.getOrElse(1) { "" })
                    "P" -> l = l.withAthlete(Athlete(f.getOrElse(1) { "" }, f.getOrElse(2) { "" }, f.getOrElse(3) { "" }))
                    "E" -> l = l.withMeet(Meet(f.getOrElse(1) { "" }, f.getOrElse(2) { "" }, f.getOrElse(3) { "" }))
                    "I" -> pending += Entry(f.getOrElse(1) { "" }, f.getOrElse(2) { "" }, f.getOrElse(3) { "" }, f.getOrElse(4) { "" })
                }
            }
            val known = l.meets.map { it.id }.toSet()
            return l.copy(entries = pending.filter { it.meetId in known && it.athlete.isNotBlank() }
                .distinctBy { it.meetId + "|" + it.athlete.lowercase() })
        }
    }
}
