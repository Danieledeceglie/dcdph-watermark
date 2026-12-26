package it.dd.watermark.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.dd.watermark.publish.SiteApi
import it.dd.watermark.publish.SiteAthlete
import it.dd.watermark.publish.SiteGallery
import it.dd.watermark.publish.SiteMessage
import it.dd.watermark.publish.SiteRequest
import it.dd.watermark.publish.SiteSupport
import it.dd.watermark.publish.SiteWatermark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun isoShort(iso: String) = runCatching {
    val d = java.time.OffsetDateTime.parse(iso)
    "%02d/%02d %02d:%02d".format(d.dayOfMonth, d.monthValue, d.hour, d.minute)
}.getOrElse { iso.take(10) }

private fun waNumber(phone: String): String {
    var d = phone.filter { it.isDigit() }
    if (d.length == 10 && d.startsWith("3")) d = "39$d"
    return d
}

private fun startSafe(ctx: Context, i: Intent) = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

private fun whatsapp(ctx: Context, phone: String, text: String, chooserTitle: String) {
    val d = waNumber(phone)
    if (d.length >= 11) startSafe(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$d?text=" + Uri.encode(text))))
    else startSafe(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), chooserTitle))
}

private fun copy(ctx: Context, text: String) {
    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("link", text))
}

// ------------------------------------------------------------------ Filigrana

@Composable
internal fun WatermarkSection(vm: MainViewModel, slug: String, current: SiteWatermark, onSaved: (SiteGallery) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var wm by remember(current) { mutableStateOf(current) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(wm) {
        delay(350)
        loading = true
        preview = SiteApi.wmPreview(ctx, slug, wm) ?: preview
        loading = false
    }
    Section("Filigrana delle anteprime", "Vale per tutte le foto dell'evento, anche quelle già caricate. Gli originali restano senza filigrana.") {
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 2f).clip(RoundedCornerShape(14.dp)).background(Pista.Navy), contentAlignment = Alignment.Center) {
            preview?.let { Image(it.asImageBitmap(), "Anteprima filigrana", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
            if (loading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("logo" to "Logo DCD", "text" to "Testo", "none" to "Nessuna").forEach { (k, l) ->
                FilterChip(wm.mode == k, { wm = wm.copy(mode = k) }, label = { Text(l) })
            }
        }
        if (wm.mode == "text") {
            OutlinedTextField(wm.text, { wm = wm.copy(text = it.take(60)) }, label = { Text("Testo della filigrana") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Polisportiva Paolo Sasso", "Atletica Puglia", "Aden Exprivia", "Daniele de Ceglie Foto").forEach { t ->
                    FilterChip(wm.text == t, { wm = wm.copy(text = t) }, label = { Text(t) })
                }
            }
        }
        if (wm.mode != "none") {
            Text("Posizione", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("tl" to "↖ In alto sx", "tr" to "↗ In alto dx", "center" to "● Centro", "bl" to "↙ In basso sx", "br" to "↘ In basso dx").forEach { (k, l) ->
                    FilterChip(wm.pos == k, { wm = wm.copy(pos = k) }, label = { Text(l) })
                }
            }
            Text("Grandezza e intensità", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("s" to "Piccola", "m" to "Media", "l" to "Grande").forEach { (k, l) -> FilterChip(wm.size == k, { wm = wm.copy(size = k) }, label = { Text(l) }) }
                Spacer(Modifier.width(8.dp))
                listOf(1 to "Leggera", 2 to "Media", 3 to "Forte").forEach { (k, l) -> FilterChip(wm.strength == k, { wm = wm.copy(strength = k) }, label = { Text(l) }) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Scritta piccola \"Solo anteprima\"", Modifier.weight(1f))
            Switch(wm.corner, { wm = wm.copy(corner = it) })
        }
        Text("Per le foto caricate dall'app, che hanno già il tuo logo, scegli «Nessuna».", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(
            enabled = !busy && wm != current && !(wm.mode == "text" && wm.text.isBlank()),
            onClick = {
                busy = true
                scope.launch {
                    SiteApi.saveWatermark(ctx, slug, wm).onSuccess { onSaved(it); vm.toast("Filigrana salvata: le anteprime si aggiornano da sole") }
                        .onFailure { vm.toast(it.message ?: "Errore") }
                    busy = false
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
        ) { Text(if (wm == current) "FILIGRANA SALVATA" else "SALVA LA FILIGRANA", fontWeight = FontWeight.Black) }
    }
}

// ------------------------------------------------------------------ Richieste, messaggi, atleti

@Composable
internal fun RequestsPage(vm: MainViewModel, athleteRow: @Composable (SiteAthlete, String) -> Unit) {
    val ctx = LocalContext.current
    val cs = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var data by remember { mutableStateOf<it.dd.watermark.publish.SiteRequests?>(null) }
    var messages by remember { mutableStateOf<List<SiteMessage>?>(null) }
    var athletes by remember { mutableStateOf<List<SiteAthlete>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val sending = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(reload) {
        SiteApi.requestsAll(ctx).onSuccess { data = it }.onFailure { vm.toast(it.message ?: "Errore"); data = it.dd.watermark.publish.SiteRequests(emptyList(), "manual", "") }
        SiteApi.messages(ctx).onSuccess { messages = it }.onFailure { messages = emptyList() }
        SiteApi.athletes(ctx).onSuccess { athletes = it }.onFailure { athletes = emptyList() }
    }
    val pending = data?.list?.count { it.sent == null } ?: 0
    val unreadMsg = messages?.count { !it.read } ?: 0
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(tab == 0, { tab = 0 }, label = { Text("Richieste originali" + if (pending > 0) " ($pending da inviare)" else "") })
        FilterChip(tab == 1, { tab = 1 }, label = { Text("Messaggi" + if (unreadMsg > 0) " ($unreadMsg nuovi)" else "") })
        FilterChip(tab == 2, { tab = 2 }, label = { Text("Atleti (${athletes?.size ?: 0})") })
    }
    when (tab) {
        0 -> {
            val d = data ?: return Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Pista.Red) }
            Section("Invio degli originali") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(d.mode != "auto", {
                        cs.launch { SiteApi.setDeliveryMode(ctx, false).onSuccess { reload++ }.onFailure { vm.toast(it.message ?: "Errore") } }
                    }, label = { Text("Lo decido io") })
                    FilterChip(d.mode == "auto", {
                        cs.launch { SiteApi.setDeliveryMode(ctx, true).onSuccess { reload++ }.onFailure { vm.toast(it.message ?: "Errore") } }
                    }, label = { Text("Automatico") })
                }
                Text(if (d.mode == "auto") "Chi chiede gli originali riceve subito l'email con il link allo ZIP."
                else "Controlli la richiesta e con «Invia foto» il sito prepara lo ZIP e manda l'email da ${d.from.ifBlank { "info@" }}.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (d.list.isEmpty()) Text("Nessuna richiesta.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            d.list.forEach { q ->
                RequestCard(q, sending[q.id] == true,
                    onSend = { email ->
                        sending[q.id] = true
                        cs.launch {
                            SiteApi.requestSend(ctx, q.id, email).onSuccess { s ->
                                vm.toast("${s.photos} foto nello ZIP" + when {
                                    !email -> ": manda il link su WhatsApp"
                                    s.mailed -> " · email inviata a ${q.email}"
                                    else -> " · l'email non è partita: manda il link su WhatsApp"
                                })
                                reload++
                            }.onFailure { vm.toast(it.message ?: "Errore") }
                            sending[q.id] = false
                        }
                    },
                    onRead = { cs.launch { SiteApi.markRead(ctx, q.id).onSuccess { reload++ } } },
                )
            }
        }
        1 -> {
            val m = messages ?: return Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Pista.Red) }
            Text("Dal modulo della pagina Contatti. Ti arrivano anche nella casella email del sito.", fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (unreadMsg > 0) TextButton(onClick = { cs.launch { SiteApi.messageRead(ctx, "", all = true).onSuccess { reload++ } } }) { Text("Segna tutti letti") }
            if (m.isEmpty()) Text("Nessun messaggio.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            m.forEach { msg ->
                MessageCard(msg,
                    onRead = { cs.launch { SiteApi.messageRead(ctx, msg.id).onSuccess { reload++ } } },
                    onDelete = { cs.launch { SiteApi.messageDelete(ctx, msg.id).onSuccess { vm.toast("Messaggio eliminato"); reload++ } } },
                )
            }
        }
        else -> {
            val a = athletes ?: return Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Pista.Red) }
            if (a.isEmpty()) Text("Nessun atleta iscritto.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            a.groupBy { it.event }.forEach { (event, list) -> Section("$event (${list.size})") { list.forEach { athleteRow(it, event) } } }
        }
    }
}

@Composable
private fun RequestCard(q: SiteRequest, busy: Boolean, onSend: (Boolean) -> Unit, onRead: () -> Unit) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    val s = q.sent
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(if (s == null) 2.dp else 0.dp, if (s == null) Pista.Red else Color.Transparent, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(q.name.ifBlank { q.email }, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Text(if (s == null) "DA INVIARE" else "✓ INVIATE ${isoShort(s.at)}", fontSize = 11.sp, fontWeight = FontWeight.Black,
                color = if (s == null) Color(0xFFE0A100) else Color(0xFF2FBF71))
        }
        Text(listOf("${q.photos} foto", q.event, isoShort(q.date)).joinToString(" · "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(listOf(q.email, q.phone).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 13.sp, color = Pista.Red)
        if (q.message.isNotBlank() && !q.message.startsWith("Cell:")) Text(q.message, fontSize = 13.sp)
        if (q.files.isNotEmpty() && q.event.isNotBlank()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            q.files.take(12).forEach { f -> RemoteThumb(q.event, f, Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)), 200) }
        }
        if (s == null) {
            Button(
                enabled = !busy, onClick = { onSend(true) }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Text("📦 INVIA FOTO (ZIP + EMAIL)", fontWeight = FontWeight.Black)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, onClick = { onSend(false) }) { Text("Solo link (WhatsApp)") }
                if (!q.read) TextButton(onClick = onRead) { Text("Segna letta") }
            }
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (q.phone.isNotBlank()) Button(onClick = { whatsapp(ctx, q.phone, s.whatsapp, "Invia il link a ${q.name}") },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F8F55), contentColor = Color.White)) { Text("WhatsApp con il link") }
                else Button(onClick = { whatsapp(ctx, "", s.whatsapp, "Invia il link a ${q.name}") },
                    colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White)) { Text("Condividi il link") }
                OutlinedButton(onClick = { copy(ctx, s.zip) }) { Text("Copia link") }
                OutlinedButton(enabled = !busy, onClick = { confirm = true }) { Text("Invia di nuovo") }
            }
            Text(if (s.mailed) "Email inviata · ${s.photos} foto nello ZIP" else "Email non inviata · ${s.photos} foto nello ZIP",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Inviare di nuovo?") },
        text = { Text("Creo un nuovo link con lo ZIP e lo rimando via email a ${q.email}.") },
        confirmButton = { Button(onClick = { confirm = false; onSend(true) }) { Text("Invia") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Annulla") } },
    )
}

@Composable
private fun MessageCard(m: SiteMessage, onRead: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    val first = m.name.trim().split(" ").firstOrNull().orEmpty()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(if (m.read) 0.dp else 2.dp, if (m.read) Color.Transparent else Pista.Red, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.name, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Text(isoShort(m.date), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(listOf(m.email, m.phone).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 13.sp, color = Pista.Red)
        Text(m.message, fontSize = 14.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                startSafe(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + m.email))
                    .putExtra(Intent.EXTRA_SUBJECT, "Re: il tuo messaggio a Daniele de Ceglie")
                    .putExtra(Intent.EXTRA_TEXT, "Ciao $first,\n\n"))
                if (!m.read) onRead()
            }, colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White)) { Text("Rispondi") }
            if (m.phone.isNotBlank()) OutlinedButton(onClick = { whatsapp(ctx, m.phone, "Ciao $first! ", "Scrivi a ${m.name}"); if (!m.read) onRead() }) { Text("WhatsApp") }
            if (!m.read) TextButton(onClick = onRead) { Text("Letto ✓") }
            TextButton(onClick = { confirm = true }) { Text("Elimina", color = Pista.Red) }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Eliminare il messaggio di ${m.name}?") },
        confirmButton = { Button(onClick = { confirm = false; onDelete() }) { Text("Elimina") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Annulla") } },
    )
}

// ------------------------------------------------------------------ Supportami

@Composable
internal fun SupportSection(vm: MainViewModel) {
    val ctx = LocalContext.current
    val cs = rememberCoroutineScope()
    var sup by remember { mutableStateOf<SiteSupport?>(null) }
    val values = remember { mutableStateMapOf<String, String>() }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        SiteApi.support(ctx).onSuccess { s -> sup = s; values.clear(); values.putAll(s.links); text = s.text }.onFailure { vm.toast(it.message ?: "Errore") }
    }
    val s = sup ?: return
    Section("Supportami", "I pulsanti compaiono solo nelle gallerie, quando chiedono gli originali, e nell'email con le foto. Lascia vuoto quello che non usi.") {
        s.methods.forEach { m ->
            OutlinedTextField(values[m.key].orEmpty(), { values[m.key] = it.trim() }, label = { Text(m.label) },
                placeholder = { Text(m.hint, fontSize = 12.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        }
        OutlinedTextField(text, { text = it }, label = { Text("Frase sopra i pulsanti (vuota = standard)") }, minLines = 2,
            modifier = Modifier.fillMaxWidth())
        Text("Standard: «${s.defaultText}»", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(
            enabled = !busy && (values.toMap() != s.links || text != s.text),
            onClick = {
                busy = true
                cs.launch {
                    SiteApi.saveSupport(ctx, values.toMap(), text).onSuccess {
                        vm.toast("Supportami aggiornato")
                        SiteApi.support(ctx).onSuccess { n -> sup = n; values.clear(); values.putAll(n.links); text = n.text }
                    }.onFailure { vm.toast(it.message ?: "Errore") }
                    busy = false
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
        ) { Text("SALVA", fontWeight = FontWeight.Black) }
    }
}
