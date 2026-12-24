package it.dd.watermark.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import it.dd.watermark.core.Athlete
import it.dd.watermark.core.Entry
import it.dd.watermark.core.Meet
import it.dd.watermark.core.TagLists

private enum class ListKind(val label: String, val one: String) {
    MEETS("Eventi", "evento"), TEAMS("Società", "società"), ALBUMS("Album", "album"), ATHLETES("Atleti", "atleta"), RACES("Gare", "gara")
}

/** Impostazioni → elenchi che popolano i menu a tendina dei tag nella sezione Elabora. */
@Composable
internal fun TagListsSection(vm: MainViewModel, lists: TagLists) {
    var kind by remember { mutableStateOf(ListKind.MEETS) }
    var name by remember { mutableStateOf("") }
    var bib by remember { mutableStateOf("") }
    var team by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<String?>(null) }
    var bulk by remember { mutableStateOf(false) }
    var bulkText by remember { mutableStateOf("") }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Un file di testo o CSV (es. elenco atleti ricevuto dalla società) finisce nella casella "Incolla elenco".
    val pickFile = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        }.onSuccess { text -> bulkText = text.removePrefix("\uFEFF").trim(); bulk = true }
            .onFailure { vm.toast("Non riesco a leggere il file") }
    }

    fun clear() { name = ""; bib = ""; team = ""; editing = null }

    fun add() {
        val n = name.trim()
        if (n.isEmpty()) return
        vm.updateTagLists { l ->
            when (kind) {
                ListKind.MEETS -> l
                ListKind.TEAMS -> l.withTeam(n)
                ListKind.ALBUMS -> l.withAlbum(n)
                ListKind.RACES -> l.withRace(n)
                ListKind.ATHLETES -> {
                    val base = editing?.let { l.withoutAthlete(it) } ?: l
                    val withTeam = if (team.isNotBlank()) base.withTeam(team) else base
                    withTeam.withAthlete(Athlete(n, bib, team))
                }
            }
        }
        clear()
    }

    fun addBulk() {
        val lines = bulkText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        vm.updateTagLists { start ->
            lines.fold(start) { l, line ->
                when (kind) {
                    ListKind.MEETS -> l
                    ListKind.TEAMS -> l.withTeam(line)
                    ListKind.ALBUMS -> l.withAlbum(line)
                    ListKind.RACES -> l.withRace(line)
                    ListKind.ATHLETES -> {
                        val f = line.split(';', '\t', ',').map { it.trim() }
                        val t = f.getOrElse(2) { "" }
                        (if (t.isNotBlank()) l.withTeam(t) else l).withAthlete(Athlete(f[0], f.getOrElse(1) { "" }, t))
                    }
                }
            }
        }
        vm.toast("${lines.size} voci aggiunte")
        bulkText = ""; bulk = false
    }

    Section("Elenchi per i tag", "Eventi con data e luogo, e per ogni evento gli atleti iscritti con pettorale e gara. Popolano i menu a tendina in Elabora.") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ListKind.entries.forEach { k ->
                val n = when (k) {
                    ListKind.MEETS -> lists.meets.size
                    ListKind.TEAMS -> lists.teams.size
                    ListKind.ALBUMS -> lists.albums.size
                    ListKind.ATHLETES -> lists.athletes.size
                    ListKind.RACES -> lists.races.size
                }
                FilterChip(selected = kind == k, onClick = { kind = k; clear(); bulk = false }, label = { Text("${k.label} ($n)") })
            }
        }

        if (kind == ListKind.MEETS) { MeetsPanel(vm, lists); return@Section }
        if (!bulk) {
            OutlinedTextField(
                name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(if (kind == ListKind.ATHLETES) "Nome e cognome" else "Nuova ${kind.one}") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            if (kind == ListKind.ATHLETES) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(bib, { bib = it }, singleLine = true, label = { Text("Pettorale") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(0.4f))
                OutlinedTextField(team, { team = it }, singleLine = true, label = { Text("Società") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), modifier = Modifier.weight(0.6f))
            }
            if (kind == ListKind.ATHLETES && lists.teams.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    lists.teams.forEach { t -> FilterChip(selected = team == t, onClick = { team = t }, label = { Text(t) }) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = ::add, enabled = name.isNotBlank()) { Text(if (editing != null) "Salva modifiche" else "Aggiungi") }
                if (editing != null) TextButton(onClick = ::clear) { Text("Annulla") }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { bulk = true }) { Text("Incolla elenco") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { pickFile.launch(arrayOf("text/*", "application/csv", "application/octet-stream")) }) { Text("Importa da file") }
                if (kind == ListKind.RACES) TextButton(onClick = {
                    vm.updateTagLists { l -> STANDARD_RACES.fold(l) { acc, r -> acc.withRace(r) } }
                    vm.toast("Gare di atletica aggiunte (${STANDARD_RACES.size})")
                }) { Text("Carica gare di atletica") }
            }
        } else {
            OutlinedTextField(
                bulkText, { bulkText = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                label = { Text("Una voce per riga") },
                placeholder = {
                    Text(if (kind == ListKind.ATHLETES) "Marco Rossi;188;Paolo Sasso\nLuca Bianchi;7;DAI" else "Una ${kind.one} per riga")
                },
            )
            if (kind == ListKind.ATHLETES) Text("Atleti: nome;pettorale;società (pettorale e società facoltativi). Va bene anche un elenco copiato da Excel.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row {
                Button(onClick = ::addBulk, enabled = bulkText.isNotBlank()) { Text("Aggiungi tutte") }
                TextButton(onClick = { bulk = false }) { Text("Annulla") }
            }
        }

        val items: List<Pair<String, String>> = when (kind) {
            ListKind.MEETS -> emptyList()
            ListKind.TEAMS -> lists.teams.map { it to it }
            ListKind.ALBUMS -> lists.albums.map { it to it }
            ListKind.RACES -> lists.races.map { it to it }
            ListKind.ATHLETES -> lists.athletes.map { it.label to it.name }
        }
        if (items.isEmpty()) Text("Elenco vuoto.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else Column(Modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            items.forEachIndexed { i, (label, key) ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = kind == ListKind.ATHLETES) {
                        val a = lists.athletes.firstOrNull { it.name == key } ?: return@clickable
                        name = a.name; bib = a.bib; team = a.team; editing = a.name
                    }.padding(start = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, modifier = Modifier.weight(1f), fontWeight = if (editing == key) FontWeight.Bold else FontWeight.Normal)
                    IconButton(onClick = {
                        vm.updateTagLists { l ->
                            when (kind) {
                                ListKind.MEETS -> l
                                ListKind.TEAMS -> l.withoutTeam(key)
                                ListKind.ALBUMS -> l.withoutAlbum(key)
                                ListKind.RACES -> l.withoutRace(key)
                                ListKind.ATHLETES -> l.withoutAthlete(key)
                            }
                        }
                    }) { Icon(Icons.Rounded.Close, contentDescription = "Elimina $label", modifier = Modifier.size(18.dp)) }
                }
            }
        }
        if (kind == ListKind.ATHLETES && items.isNotEmpty()) Text("Tocca un atleta per modificarlo.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Eventi (data · nome · luogo) e, per ciascuno, gli iscritti con pettorale e gara di quel giorno. */
@Composable
private fun MeetsPanel(vm: MainViewModel, lists: TagLists) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Meet?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    Button(onClick = { creating = true }) { Text("Nuovo evento") }
    if (creating) MeetDialog(Meet("", java.time.LocalDate.now().toString()), onDismiss = { creating = false }) { m ->
        vm.updateTagLists { it.withMeet(m) }; creating = false; open = Meet(m.name.trim(), m.date.trim()).id
    }
    editing?.let { old ->
        MeetDialog(old, title = "Modifica evento", onDismiss = { editing = null }) { m ->
            vm.updateTagLists { it.withMeet(m, replacing = old.id) }; editing = null; open = Meet(m.name.trim(), m.date.trim()).id
        }
    }
    if (lists.meets.isEmpty()) Text("Nessun evento. Creane uno con data e luogo, poi iscrivi gli atleti con pettorale e gara.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        lists.meetsByDate.forEachIndexed { i, m ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val n = lists.entriesFor(m.id).size
            Row(Modifier.fillMaxWidth().clickable { open = if (open == m.id) null else m.id }.padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text(m.name, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(Meet.itDate(m.date), m.place.takeIf { it.isNotBlank() }, "$n iscritti").joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { editing = m }) { Text("Modifica") }
                IconButton(onClick = { vm.updateTagLists { it.withoutMeet(m.id) } }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Elimina ${m.name}", modifier = Modifier.size(18.dp))
                }
            }
            if (open == m.id) EntriesEditor(vm, lists, m)
        }
    }
}

@Composable
private fun EntriesEditor(vm: MainViewModel, lists: TagLists, m: Meet) {
    var athlete by remember(m.id) { mutableStateOf("") }
    var bib by remember(m.id) { mutableStateOf("") }
    var race by remember(m.id) { mutableStateOf("") }
    var team by remember(m.id) { mutableStateOf("") }
    var bulk by remember(m.id) { mutableStateOf(false) }
    var bulkText by remember(m.id) { mutableStateOf("") }
    val entries = lists.entriesFor(m.id)
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!bulk) {
            OutlinedTextField(athlete, { v ->
                athlete = v
                lists.athletes.firstOrNull { it.name.equals(v.trim(), true) }?.let { if (team.isBlank()) team = it.team }
            }, singleLine = true, label = { Text("Atleta (nome e cognome)") }, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
            val q = athlete.trim()
            val sugg = if (q.length < 2) emptyList() else lists.athletes.filter { it.name.contains(q, true) && !it.name.equals(q, true) }.take(6)
            if (sugg.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                sugg.forEach { a -> FilterChip(false, { athlete = a.name; if (team.isBlank()) team = a.team }, { Text(a.name) }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(bib, { bib = it }, singleLine = true, label = { Text("Pettorale") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(0.4f))
                OutlinedTextField(race, { race = it }, singleLine = true, label = { Text("Gara") },
                    placeholder = { Text("80 m · Lungo") }, modifier = Modifier.weight(0.6f))
            }
            if (lists.races.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                lists.races.forEach { r -> FilterChip(race == r, { race = r }, { Text(r) }) }
            }
            OutlinedTextField(team, { team = it }, singleLine = true, label = { Text("Società (facoltativa)") }, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    vm.updateTagLists { it.withEntry(Entry(m.id, athlete, bib, race), team) }
                    athlete = ""; bib = ""; race = ""; team = ""
                }, enabled = athlete.isNotBlank()) { Text("Iscrivi") }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { bulk = true }) { Text("Incolla elenco") }
                }
            }
        } else {
            OutlinedTextField(bulkText, { bulkText = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                label = { Text("Un atleta per riga") }, placeholder = { Text("Marco Rossi;188;80 m;Paolo Sasso\nLuca Bianchi;7;Lungo") })
            Text("nome;pettorale;gara;società (gli ultimi tre facoltativi). Va bene anche l'elenco iscritti copiato da Excel.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row {
                Button(onClick = {
                    val lines = bulkText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    vm.updateTagLists { start ->
                        lines.fold(start) { l, line ->
                            val f = line.split(';', '\t').map { it.trim() }
                            l.withEntry(Entry(m.id, f[0], f.getOrElse(1) { "" }, f.getOrElse(2) { "" }), f.getOrElse(3) { "" })
                        }
                    }
                    vm.toast("${lines.size} atleti iscritti a ${m.name}")
                    bulkText = ""; bulk = false
                }, enabled = bulkText.isNotBlank()) { Text("Iscrivi tutti") }
                TextButton(onClick = { bulk = false }) { Text("Annulla") }
            }
        }
        if (entries.isEmpty()) Text("Nessun iscritto.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        entries.forEach { e ->
            Row(Modifier.fillMaxWidth().clickable {
                athlete = e.athlete; bib = e.bib; race = e.race; team = lists.athletes.firstOrNull { it.name.equals(e.athlete, true) }?.team ?: ""
                bulk = false
            }, verticalAlignment = Alignment.CenterVertically) {
                Text(listOfNotNull(e.athlete, e.bib.takeIf { it.isNotBlank() }?.let { "#$it" }, e.race.takeIf { it.isNotBlank() }).joinToString(" · "),
                    modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.updateTagLists { it.withoutEntry(m.id, e.athlete) } }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Togli ${e.athlete}", modifier = Modifier.size(16.dp))
                }
            }
        }
        if (entries.isNotEmpty()) Text("Tocca un iscritto per correggere pettorale o gara, poi premi Iscrivi.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Specialità di atletica per Ragazzi, Cadetti e Allievi (pista, indoor e cross). */
internal val STANDARD_RACES = listOf(
    "60 m", "80 m", "100 m", "200 m", "300 m", "400 m", "600 m", "800 m", "1000 m", "1500 m", "2000 m", "3000 m",
    "60 hs", "80 hs", "100 hs", "110 hs", "200 hs", "300 hs", "400 hs", "1200 siepi", "2000 siepi",
    "Alto", "Asta", "Lungo", "Triplo", "Peso", "Disco", "Martello", "Giavellotto", "Vortex", "Marcia",
    "4x100", "4x400", "3x1000", "Pentathlon", "Esathlon", "Eptathlon", "Decathlon", "Cross",
)
