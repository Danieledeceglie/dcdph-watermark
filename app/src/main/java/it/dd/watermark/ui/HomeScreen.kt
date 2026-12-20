package it.dd.watermark.ui

import android.content.Intent
import android.net.Uri
import android.util.Size
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import it.dd.watermark.core.PhoneNumbers
import it.dd.watermark.share.WhatsAppShare
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.dd.watermark.R
import it.dd.watermark.core.EngineState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun HomeTab(
    vm: MainViewModel,
    ui: UiState,
    engine: EngineState,
    hasMedia: Boolean,
    perm: Int,
    navigate: (Tab) -> Unit,
) {
    val ctx = LocalContext.current
    val batteryOk = remember(perm) { SystemHelpers.ignoringBatteryOptimizations(ctx) }
    val canEnable = hasMedia && ui.logo != null && ui.sources.isNotEmpty()
    var sharing by remember { mutableStateOf<Uri?>(null) }
    sharing?.let { uri -> ShareDialog(vm, uri, ui.tags[uri.toString()]) { sharing = null } }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        HeroCard(ui, engine, canEnable) { enable ->
            if (!vm.setMonitoring(enable)) vm.toast("Android ha impedito l'avvio del servizio: riprova")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Foto elaborate", ui.processedCount.toString())
            StatTile("Album sorgente", ui.sources.size.toString())
            StatTile("Destinazione", ui.outputAlbum, small = true)
        }

        Section("Ultime foto con logo", "Tocca una foto per taggare il soggetto e inviarla su WhatsApp.") {
            if (ui.recentOutputs.isEmpty()) {
                Text("Le copie con il logo compariranno qui. Scatta una foto o elabora quelle esistenti.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ui.recentOutputs, key = { it.toString() }) { uri ->
                        Column(Modifier.width(104.dp)) {
                            Thumb(uri, 104.dp) { sharing = uri }
                            ui.tags[uri.toString()]?.first?.takeIf { it.isNotBlank() }?.let {
                                Text("@ $it", style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }

        Section("Configurazione") {
            CheckItem("Logo scelto", ui.logo != null) { navigate(Tab.WATERMARK) }
            CheckItem("Accesso a tutte le foto", hasMedia) { ctx.startActivity(SystemHelpers.appDetails(ctx)) }
            CheckItem("Album sorgente selezionati", ui.sources.isNotEmpty()) { navigate(Tab.AUTO) }
            CheckItem("Monitoraggio attivo", ui.monitoring) { navigate(Tab.AUTO) }
            CheckItem("Batteria senza restrizioni (HyperOS)", batteryOk) { navigate(Tab.AUTO) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onClick = { navigate(Tab.BATCH) }, modifier = Modifier.weight(1f)) { Text("Elabora foto") }
            OutlinedButton(onClick = { navigate(Tab.WATERMARK) }, modifier = Modifier.weight(1f)) { Text("Modifica logo") }
        }
    }
}

@Composable
private fun HeroCard(ui: UiState, engine: EngineState, canEnable: Boolean, onToggle: (Boolean) -> Unit) {
    val active = ui.monitoring
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(BrandDark, Color(0xFF3A2C1E))))
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.mipmap.ic_launcher_fg), contentDescription = null, Modifier.size(68.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("DCD Watermark", color = Color.White, style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold)
                    Text("Il tuo logo su ogni scatto", color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (active) Color(0xFF7BD88F) else BrandAmber))
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        engine.running -> "Elaborazione ${engine.done + 1} di ${engine.total}"
                        active -> "Monitoraggio attivo · in attesa di nuove foto"
                        else -> "Monitoraggio in pausa"
                    },
                    color = Color.White, style = MaterialTheme.typography.bodyMedium
                )
            }
            if (engine.running) {
                LinearProgressIndicator(
                    progress = { if (engine.total == 0) 0f else engine.done.toFloat() / engine.total },
                    modifier = Modifier.fillMaxWidth(), color = BrandAmber, trackColor = Color.White.copy(alpha = 0.2f)
                )
                engine.current?.let {
                    Text(it, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else engine.lastMessage?.let {
                Text(it, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Button(
                onClick = { onToggle(!active) },
                enabled = active || canEnable,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (active) Color.White.copy(alpha = 0.14f) else BrandAmber,
                    contentColor = if (active) Color.White else BrandDark,
                    disabledContainerColor = Color.White.copy(alpha = 0.08f),
                    disabledContentColor = Color.White.copy(alpha = 0.4f),
                )
            ) {
                Text(if (active) "Metti in pausa" else "Attiva watermark automatico", fontWeight = FontWeight.SemiBold)
            }
            if (!active && !canEnable) {
                Text("Completa la configurazione qui sotto per attivarlo.", color = Color.White.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun RowScope.StatTile(label: String, value: String, small: Boolean = false) {
    Card(
        Modifier.weight(1f),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, style = if (small) MaterialTheme.typography.titleSmall else MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CheckItem(label: String, ok: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(if (ok) Icons.Default.CheckCircle else Icons.Default.Warning, contentDescription = null,
            tint = if (ok) cs.tertiary else cs.error, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = cs.onSurfaceVariant)
    }
}

@Composable
private fun Thumb(uri: Uri, size: Dp, onClick: () -> Unit) {
    val ctx = LocalContext.current
    var bmp by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri) {
        bmp = withContext(Dispatchers.IO) {
            runCatching { ctx.contentResolver.loadThumbnail(uri, Size(320, 320), null).asImageBitmap() }.getOrNull()
        }
    }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick)
    ) {
        bmp?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

private fun defaultCaption(subject: String) =
    "📷 Daniele de Ceglie" + (subject.trim().takeIf { it.isNotEmpty() }?.let { "\nEcco la tua foto, $it!" } ?: "")

@Composable
private fun ShareDialog(vm: MainViewModel, uri: Uri, existing: Pair<String, String?>?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var subject by remember { mutableStateOf(existing?.first ?: "") }
    var phone by remember { mutableStateOf(existing?.second ?: "") }
    var customCaption by remember { mutableStateOf<String?>(null) }
    val whatsapp = remember { WhatsAppShare.isAvailable(ctx) }
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.data?.let { WhatsAppShare.readPickedPhone(ctx, it) }?.let { c ->
            if (subject.isBlank()) subject = c.name ?: ""
            phone = c.phone ?: ""
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tagga e invia") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Thumb(uri, 200.dp) {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/*")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                OutlinedTextField(subject, { subject = it }, label = { Text("Soggetto (nome)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it }, label = { Text("Numero WhatsApp (facoltativo)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                TextButton(onClick = {
                    runCatching {
                        contactPicker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
                    }
                }) { Text("Scegli dalla rubrica") }
                OutlinedTextField(customCaption ?: defaultCaption(subject), { customCaption = it },
                    label = { Text("Messaggio") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Text(
                    if (!whatsapp) "WhatsApp non trovato: si aprirà la condivisione di sistema."
                    else if (PhoneNumbers.forWhatsApp(phone) != null) "Si aprirà direttamente la chat di questo numero."
                    else "Senza numero WhatsApp ti chiederà a chi inviarla.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                scope.launch {
                    val intent = vm.tagAndShare(uri, subject, phone.ifBlank { null }, customCaption ?: defaultCaption(subject))
                    runCatching { ctx.startActivity(intent) }
                        .onFailure { vm.toast("Impossibile aprire WhatsApp") }
                    onDismiss()
                }
            }) { Text(if (whatsapp) "Invia su WhatsApp" else "Condividi") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Chiudi") } }
    )
}
