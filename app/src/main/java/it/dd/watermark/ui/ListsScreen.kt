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
import it.dd.watermark.core.TagLists

private enum class ListKind(val label: String, val one: String) {
    TEAMS("Società", "società"), ALBUMS("Album", "album"), ATHLETES("Atleti", "atleta"), RACES("Gare", "gara")
}

/** Impostazioni → elenchi che popolano i menu a tendina dei tag nella sezione Elabora. */
@Composable
internal fun TagListsSection(vm: MainViewModel, lists: TagLists) {
    var kind by remember { mutableStateOf(ListKind.TEAMS) }
    var name by remember { mutableStateOf("") }
    var bib by remember { mutableStateOf("") }
    var team by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<String?>(null) }
    var bulk by remember { mutableStateOf(false) }
    var bulkText by remember { mutableStateOf("") }

    fun clear() { name = ""; bib = ""; team = ""; editing = null }

    fun add() {
        val n = name.trim()
        if (n.isEmpty()) return
        vm.updateTagLists { l ->
            when (kind) {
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

    Section("Elenchi per i tag", "Popolano i menu a tendina di Album, Società, Atleta e Gara nella sezione Elabora.") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ListKind.entries.forEach { k ->
                val n = when (k) {
                    ListKind.TEAMS -> lists.teams.size
                    ListKind.ALBUMS -> lists.albums.size
                    ListKind.ATHLETES -> lists.athletes.size
                    ListKind.RACES -> lists.races.size
                }
                FilterChip(selected = kind == k, onClick = { kind = k; clear(); bulk = false }, label = { Text("${k.label} ($n)") })
            }
        }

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
