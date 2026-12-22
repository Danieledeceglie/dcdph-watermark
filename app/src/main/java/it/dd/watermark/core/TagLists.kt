package it.dd.watermark.core

/** Atleta in elenco: scegliendolo si compilano anche pettorale e società. */
data class Athlete(val name: String, val bib: String = "", val team: String = "") {
    val label get() = listOf(name, bib.takeIf { it.isNotBlank() }?.let { "#$it" }, team.takeIf { it.isNotBlank() })
        .filterNotNull().joinToString(" · ")
}

/** Elenchi per i menu a tendina dei tag. Salvati come testo semplice (una voce per riga, campi separati da tab). */
data class TagLists(
    val teams: List<String> = emptyList(),
    val albums: List<String> = emptyList(),
    val athletes: List<Athlete> = emptyList(),
    val races: List<String> = emptyList(),
) {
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
        if (t.athlete.isNotBlank()) l = l.withAthlete(Athlete(t.athlete, t.bib, t.team))
        return l
    }

    fun encode(): String = buildString {
        teams.forEach { append("T\t").append(clean(it)).append('\n') }
        albums.forEach { append("A\t").append(clean(it)).append('\n') }
        races.forEach { append("G\t").append(clean(it)).append('\n') }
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
            s.lineSequence().forEach { line ->
                val f = line.split('\t')
                when (f[0]) {
                    "T" -> l = l.withTeam(f.getOrElse(1) { "" })
                    "A" -> l = l.withAlbum(f.getOrElse(1) { "" })
                    "G" -> l = l.withRace(f.getOrElse(1) { "" })
                    "P" -> l = l.withAthlete(Athlete(f.getOrElse(1) { "" }, f.getOrElse(2) { "" }, f.getOrElse(3) { "" }))
                }
            }
            return l
        }
    }
}
