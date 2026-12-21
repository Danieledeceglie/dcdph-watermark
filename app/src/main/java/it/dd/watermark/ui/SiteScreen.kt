package it.dd.watermark.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.dd.watermark.publish.NewGallery
import it.dd.watermark.publish.SiteEvent
import it.dd.watermark.share.WhatsAppShare
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val DEFAULT_SITE = "https://www.danieledeceglie.it"

private fun siteBase(ui: UiState) = ui.site.url.trim().ifBlank { DEFAULT_SITE }
    .let { if (it.startsWith("http")) it else "https://$it" }.trimEnd('/')

private fun open(ctx: Context, url: String) = runCatching {
    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Testo da mandare agli atleti: link della galleria (+ password se la conosciamo). */
private fun inviteText(e: SiteEvent, password: String?) = buildString {
    append("📸 Le foto di ").append(e.title).append(" sono online!\n").append(e.page)
    if (!password.isNullOrBlank()) append("\nPassword: ").append(password)
    append("\nRegistrati con il tuo nome e il tuo pettorale per trovare subito le tue foto.")
}

private fun shareText(ctx: Context, text: String) {
    val base = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    val wa = WhatsAppShare.installedPackage(ctx)
    val intent = if (wa != null) Intent.createChooser(base, "Invia l'invito") else Intent.createChooser(base, "Condividi")
    ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** "Il mio sito": collegamento a danieledeceglie.it, gallerie evento e creazione di nuove gallerie. */
@Composable
internal fun SiteTab(vm: MainViewModel, ui: UiState, navigate: (Tab) -> Unit) {
    val ctx = LocalContext.current
    var creating by remember { mutableStateOf(false) }
    var created by remember { mutableStateOf<NewGallery?>(null) }
    LaunchedEffect(ui.site.configured) { if (ui.site.configured) vm.loadSiteEvents() }

    if (creating) NewGalleryDialog(vm, onDismiss = { creating = false }) { g -> creating = false; created = g }
    created?.let { g -> CreatedDialog(g) { created = null } }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Copertina in stile sito: navy + rosso
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Pista.Navy).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("DANIELEDECEGLIE.IT", color = Pista.Red, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, fontSize = 12.sp)
            Text("LE TUE GALLERIE,\nDAL TELEFONO.", color = Color.White, fontWeight = FontWeight.Black, fontSize = 28.sp, lineHeight = 30.sp)
            Text("Crea l'evento, pubblica le foto con il logo e manda il link agli atleti.",
                color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { if (ui.site.configured) creating = true else navigate(Tab.SETTINGS) },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
            ) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(8.dp))
                Text(if (ui.site.configured) "NUOVA GALLERIA" else "COLLEGA IL SITO", fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            }
            OutlinedButton(
                onClick = { open(ctx, siteBase(ui)) },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("APRI IL SITO", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
        }

        if (!ui.site.configured) {
            Section("Collega l'app") {
                Text("Sul sito: Admin → Impostazioni → App DCD Watermark → \"Collega l'app\". Apri quella pagina dal telefono e tocca il pulsante: l'app si configura da sola.",
                    style = MaterialTheme.typography.bodyMedium)
            }
            return@Column
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("GALLERIE EVENTO", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            IconButton(onClick = { vm.loadSiteEvents() }) { Icon(Icons.Rounded.Refresh, contentDescription = "Aggiorna") }
        }
        if (ui.siteEvents.isEmpty()) Text("Nessuna galleria ancora: creane una con NUOVA GALLERIA.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ui.siteEvents.forEach { e -> EventRow(e, base = siteBase(ui)) }
    }
}

@Composable
private fun EventRow(e: SiteEvent, base: String) {
    val ctx = LocalContext.current
    val page = e.page.ifBlank { "$base/evento.php?slug=${Uri.encode(e.slug)}" }
    val ev = e.copy(page = page)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(e.title.uppercase(), fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
        Text(listOfNotNull(e.date.takeIf { it.isNotBlank() }?.let(::itDate), "${e.photos} foto").joinToString(" · "),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { open(ctx, page) }, shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Apri")
            }
            OutlinedButton(onClick = { shareText(ctx, inviteText(ev, null)) }, shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Invia link")
            }
        }
    }
}

private fun itDate(iso: String) = runCatching {
    val d = LocalDate.parse(iso.take(10)); "%02d/%02d/%d".format(d.dayOfMonth, d.monthValue, d.year)
}.getOrDefault(iso)

@Composable
private fun NewGalleryDialog(vm: MainViewModel, onDismiss: () -> Unit, onCreated: (NewGallery) -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var password by remember { mutableStateOf("") }
    var partner by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Nuova galleria", fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Nome evento") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(date, { date = it }, label = { Text("Data (AAAA-MM-GG)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(password, { password = it }, label = { Text("Password (vuota = generata)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(partner, { partner = it }, label = { Text("Società / partner (facoltativo)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && title.trim().length >= 3,
                onClick = {
                    busy = true; error = null
                    scope.launch {
                        vm.createGallery(title, date, password, partner)
                            .onSuccess(onCreated)
                            .onFailure { error = it.message ?: "Errore" }
                        busy = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp) else Text("CREA", fontWeight = FontWeight.Black)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Annulla") } },
    )
}

@Composable
private fun CreatedDialog(g: NewGallery, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val text = inviteText(g.event, g.password)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Galleria creata ✓", fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(g.event.title, fontWeight = FontWeight.Bold)
                Text(g.event.page, style = MaterialTheme.typography.bodySmall)
                Text("Password: ${g.password}", fontWeight = FontWeight.Bold, color = Pista.Red)
                Text("Pubblica le foto da Tagga e invia → Sito → questo evento.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { clip.setText(AnnotatedString(text)) }) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Copia invito")
                }
            }
        },
        confirmButton = {
            Button(onClick = { shareText(ctx, text) }, colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White)) {
                Text("INVIA INVITO", fontWeight = FontWeight.Black)
            }
        },
        dismissButton = { TextButton(onClick = { open(ctx, g.event.page); onDismiss() }) { Text("Apri") } },
    )
}
