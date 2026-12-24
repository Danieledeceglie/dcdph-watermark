package it.dd.watermark.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.dd.watermark.media.UsbCamera
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** L'accesso MTP non è concorrente: anteprime e copie passano una alla volta. */
private val mtpLock = Mutex()

private fun importedKeys(ctx: Context): Set<String> =
    ctx.getSharedPreferences("usb_camera", Context.MODE_PRIVATE).getStringSet("imported", emptySet()) ?: emptySet()

private fun addImported(ctx: Context, keys: Collection<String>) {
    val sp = ctx.getSharedPreferences("usb_camera", Context.MODE_PRIVATE)
    sp.edit().putStringSet("imported", (sp.getStringSet("imported", emptySet()) ?: emptySet()) + keys).apply()
}

/** Scarica le foto dalla reflex collegata con il cavo USB-C e le passa a Elabora. */
@Composable
internal fun CameraTab(vm: MainViewModel) {
    val ctx = LocalContext.current
    val cs = rememberCoroutineScope()
    var attempt by remember { mutableIntStateOf(0) }
    var session by remember { mutableStateOf<UsbCamera.Session?>(null) }
    var status by remember { mutableStateOf("Cerco la fotocamera…") }
    var photos by remember { mutableStateOf<List<UsbCamera.Photo>>(emptyList()) }
    var imported by remember { mutableStateOf(importedKeys(ctx)) }
    var onlyNew by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var open by remember { mutableStateOf<Set<String>>(emptySet()) }
    var perDay by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    LaunchedEffect(attempt) {
        session?.close(); session = null; photos = emptyList()
        val dev = UsbCamera.findCamera(ctx)
        if (dev == null) { status = ""; return@LaunchedEffect }
        status = "Fotocamera trovata: dai il permesso nella finestra del telefono…"
        if (!UsbCamera.requestPermission(ctx, dev)) { status = "Permesso USB negato. Premi Riprova e scegli Consenti."; return@LaunchedEffect }
        status = "Leggo la scheda…"
        val s = withContext(Dispatchers.IO) { mtpLock.withLock { UsbCamera.open(ctx, dev) } }
        if (s == null) { status = "Non riesco ad aprire la fotocamera. Spegnila e riaccendila, poi premi Riprova."; return@LaunchedEffect }
        session = s
        photos = withContext(Dispatchers.IO) {
            mtpLock.withLock {
                runCatching {
                    UsbCamera.listPhotos(s) { done, total ->
                        status = if (total == 0) "Leggo la scheda…" else "Leggo la scheda… $done di $total foto"
                    }
                }.getOrDefault(emptyList())
            }
        }
        // Già sul telefono (anche importate prima o in altro modo): segnate e non selezionate.
        val onPhone = withContext(Dispatchers.IO) { UsbCamera.existing(ctx) }
        val found = photos.filter { UsbCamera.sameFileKey(it) in onPhone }.map { UsbCamera.key(it) }
        if (found.isNotEmpty()) { addImported(ctx, found); imported = importedKeys(ctx) }
        // Nessuna selezione all'inizio: scegli tu i giorni (o le singole foto) da caricare.
        selected = emptySet()
        status = ""
    }
    DisposableEffect(Unit) { onDispose { session?.close() } }

    fun runImport(edit: Boolean) {
        val s = session ?: return
        val list = photos.filter { it.handle in selected }.sortedBy { it.taken }
        if (list.isEmpty()) return
        UsbCamera.rememberRoot(ctx, UsbCamera.cameraFolder(s))
        cs.launch {
            val uris = ArrayList<Uri>()
            val keys = ArrayList<String>()
            val onPhone = withContext(Dispatchers.IO) { UsbCamera.existing(ctx) }
            val skipped = list.count { UsbCamera.sameFileKey(it) in onPhone }
            list.forEachIndexed { i, p ->
                progress = i to list.size
                val u = withContext(Dispatchers.IO) { mtpLock.withLock { runCatching { UsbCamera.import(ctx, s, p, onPhone) }.getOrNull() } }
                if (u != null) { uris += u; keys += UsbCamera.key(p) }
            }
            progress = null
            addImported(ctx, keys)
            imported = importedKeys(ctx)
            selected = emptySet()
            val failed = list.size - uris.size
            val prefs = it.dd.watermark.data.Prefs(ctx)
            val cloud = prefs.cameraCloud && it.dd.watermark.publish.Publisher.davConfigured(ctx)
            if (cloud) it.dd.watermark.service.CameraCloud.enqueue(ctx, uris.filterNot { u -> u in onPhone.values })
            val days = list.map { UsbCamera.dayOf(it) }.distinct().size
            vm.toast("${uris.size} foto copiate in ${UsbCamera.cameraFolder(s).trimEnd('/')}, " +
                (if (days == 1) "cartella ${UsbCamera.dayOf(list.first())}" else "$days cartelle per data") +
                (if (failed > 0) " · $failed non riuscite" else "") +
                (if (skipped > 0) " · $skipped erano già sul telefono (non duplicate)" else "") +
                (if (cloud) " · copia su Nextcloud " + (if (prefs.cameraCloudWifiOnly) "appena c'è Wi-Fi" else "in corso") else ""))
            UsbCamera.imports.value++
            if (edit && uris.isNotEmpty()) vm.startEditor(uris.take(50))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val s = session
        if (s == null) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.CameraAlt, null, tint = Pista.Red, modifier = Modifier.size(36.dp))
                if (status.isNotBlank()) Text(status)
                else {
                    Text("Collega la reflex", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("1. Collega la Canon al telefono con un cavo USB-C ↔ micro-USB (la presa USB della 90D è micro-USB) o con un adattatore OTG.")
                    Text("2. Accendi la fotocamera. Se è attivo il Wi-Fi o il Bluetooth della Canon, spegnilo: con il cavo serve la connessione USB.")
                    Text("3. Se il telefono chiede quale app aprire, scegli DCD Watermark e consenti l'accesso.")
                    Text("Vengono lette le foto JPEG: se scatti solo in RAW, imposta RAW+JPEG.", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (status.isBlank() || status.startsWith("Permesso") || status.startsWith("Non riesco"))
                    Button(onClick = { attempt++ }, colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White)) { Text("RIPROVA") }
                else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (status.startsWith("Leggo")) {
                        Text("Con molte foto ci vuole un po' (circa un minuto ogni 1000). Tieni la fotocamera accesa: se si spegne da sola, " +
                            "aumenta lo spegnimento automatico nel menu della Canon.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { attempt++ }) { Text("Si è bloccato? Ricomincia") }
                    }
                }
            }
            return@Column
        }

        val newCount = photos.count { UsbCamera.key(it) !in imported }
        val list = if (onlyNew) photos.filter { UsbCamera.key(it) !in imported } else photos
        Text(s.label.uppercase(), fontWeight = FontWeight.Black, letterSpacing = 1.sp)
        Text("${photos.size} foto JPEG sulla scheda · $newCount nuove", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(onlyNew, { onlyNew = true }, { Text("Nuove ($newCount)") })
            FilterChip(!onlyNew, { onlyNew = false }, { Text("Tutte (${photos.size})") })
            Spacer(Modifier.weight(1f))
            if (selected.isNotEmpty()) TextButton(onClick = { selected = emptySet() }) { Text("Deseleziona") }
        }

        progress?.let { (i, n) ->
            Text("Copio ${i + 1} di $n…")
            LinearProgressIndicator(progress = { (i + 1f) / n }, modifier = Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { runImport(edit = true) }, enabled = selected.isNotEmpty() && progress == null,
                colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White)) {
                Text("IMPORTA ED ELABORA (${selected.size})")
            }
            OutlinedButton(onClick = { runImport(edit = false) }, enabled = selected.isNotEmpty() && progress == null) { Text("Solo importa") }
        }
        if (selected.size > 50) Text("Elabora apre le prime 50; le altre restano importate nella cartella della fotocamera.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (list.isEmpty()) Text(if (onlyNew) "Nessuna foto nuova: le hai già importate tutte." else "Nessuna foto JPEG sulla scheda.")
        if (list.isNotEmpty()) Text("Spunta un giorno per selezionarlo tutto, oppure tocca la freccia per aprirlo e scegliere le singole foto.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        list.groupBy { UsbCamera.dayOf(it) }.forEach { (day, dayList) ->
            val dayHandles = dayList.map { it.handle }.toSet()
            val nSel = dayHandles.count { it in selected }
            val isOpen = day in open
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable { open = if (isOpen) open - day else open + day }.padding(start = 4.dp, end = 8.dp)) {
                androidx.compose.material3.Checkbox(checked = nSel == dayHandles.size && nSel > 0,
                    onCheckedChange = { on -> selected = if (on) selected + dayHandles else selected - dayHandles })
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text(it.dd.watermark.core.Meet.itDate(day), fontWeight = FontWeight.Black)
                    Text("${dayList.size} foto" + if (nSel in 1 until dayHandles.size) " · $nSel selezionate" else if (nSel > 0) " · tutte selezionate" else "",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(if (isOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (isOpen) "Chiudi" else "Apri", modifier = Modifier.size(28.dp))
            }
            if (isOpen) {
                val limit = perDay[day] ?: 60
                dayList.take(limit).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { p ->
                            CameraThumb(s, p, p.handle in selected, UsbCamera.key(p) in imported, Modifier.weight(1f)) {
                                selected = if (p.handle in selected) selected - p.handle else selected + p.handle
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (dayList.size > limit) TextButton(onClick = { perDay = perDay + (day to limit + 60) }) {
                    Text("Mostra altre ${minOf(60, dayList.size - limit)} di questo giorno")
                }
            }
        }
    }
}

@Composable
private fun CameraThumb(s: UsbCamera.Session, p: UsbCamera.Photo, checked: Boolean, done: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var bmp by remember(p.handle) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(p.handle) { bmp = withContext(Dispatchers.IO) { mtpLock.withLock { UsbCamera.thumbnail(s, p) } } }
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .then(if (checked) Modifier.border(3.dp, Pista.Red, RoundedCornerShape(12.dp)) else Modifier)
        .clickable(onClick = onClick)) {
        bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (checked) Icon(Icons.Rounded.CheckCircle, null, tint = Pista.Red,
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).background(Color.White, CircleShape))
        if (done) Text("già importata", color = Color.White, fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomStart).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 5.dp, vertical = 2.dp))
        Text(p.name, color = Color.White, fontSize = 9.sp,
            modifier = Modifier.align(Alignment.BottomEnd).background(Color.Black.copy(alpha = 0.4f)).padding(horizontal = 4.dp))
        Spacer(Modifier.width(0.dp))
    }
}

/** Senza fili: Canon Camera Connect salva le foto sul telefono, l'automatico mette il logo. */
@Composable
internal fun WirelessCanonCard(vm: MainViewModel, ui: UiState, openAuto: () -> Unit) {
    val canon = remember(ui.albums) { vm.canonAlbums() }
    val active = canon.isNotEmpty() && canon.all { it.album.bucketId in ui.sources }
    Column(Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(20.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("SENZA FILI (WI-FI / BLUETOOTH)", fontWeight = FontWeight.Black, letterSpacing = 1.sp)
        Text("1. Installa Canon Camera Connect dal Play Store e abbina la 90D (menu Wi-Fi/Bluetooth della fotocamera → Connetti a smartphone).")
        Text("2. Nella fotocamera attiva «Invia a smartphone dopo scatto»: ogni foto arriva da sola sul telefono.")
        Text("3. Qui sotto collega la cartella di Camera Connect all'automatico: il logo viene messo appena la foto arriva.")
        when {
            canon.isEmpty() -> Text("Non vedo ancora foto di Camera Connect sul telefono: trasferiscine una e torna qui.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            active -> Text("✓ Collegata: ${canon.joinToString { it.album.name }}${if (ui.monitoring) "" else " · accendi l'automatico"}",
                color = Pista.Red, fontWeight = FontWeight.Bold)
            else -> Button(onClick = {
                val n = vm.addCanonSources()
                vm.toast(if (n > 0) "Cartella Canon collegata all'automatico" else "Nessuna cartella Canon trovata")
            }, colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White)) {
                Text("COLLEGA ${canon.first().album.name.uppercase()}")
            }
        }
        TextButton(onClick = openAuto) { Text("Apri Automatico") }
        Text("Il Wi-Fi è comodo durante la gara; il cavo è più veloce per scaricare tante foto a fine giornata.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Cartelle degli originali importati, una per giorno: si possono rinominare (es. "2026-12-24 Regionali Bari"). */
@Composable
internal fun CameraFoldersCard(vm: MainViewModel) {
    val ctx = LocalContext.current
    val cs = rememberCoroutineScope()
    val imports by UsbCamera.imports.collectAsState()
    var folders by remember { mutableStateOf<List<UsbCamera.Folder>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<UsbCamera.Folder?>(null) }
    val cloudPending by it.dd.watermark.service.CameraCloud.pending.collectAsState()
    LaunchedEffect(Unit) { it.dd.watermark.service.CameraCloud.refresh(ctx) }
    LaunchedEffect(imports, reload) { folders = withContext(Dispatchers.IO) { runCatching { UsbCamera.folders(ctx) }.getOrDefault(emptyList()) } }
    if (folders.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(20.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("CARTELLE IMPORTATE", fontWeight = FontWeight.Black, letterSpacing = 1.sp)
        Text("Una cartella per giorno di scatto. Rinominala con il nome della gara: le foto importate dopo per lo stesso giorno finiscono lì.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val prefs = remember { it.dd.watermark.data.Prefs(ctx) }
        if (prefs.cameraCloud && it.dd.watermark.publish.Publisher.davConfigured(ctx))
            Text(if (cloudPending > 0) "Nextcloud: $cloudPending foto in attesa di caricamento${if (prefs.cameraCloudWifiOnly) " (solo Wi-Fi)" else ""}"
                else "Nextcloud: tutto copiato in «${prefs.cameraCloudFolder}»", fontSize = 12.sp, color = Pista.Red)
        else Text("Per copiare gli originali anche su Nextcloud, configura il cloud in Impostazioni.", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        folders.forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    f.cover?.let { Thumb(it, 48.dp) {} }
                }
                Column(Modifier.weight(1f)) {
                    Text(f.name, fontWeight = FontWeight.Bold)
                    Text("${f.count} foto", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { editing = f }) { Text("Rinomina") }
            }
        }
    }
    editing?.let { f ->
        var name by remember(f) { mutableStateOf(if (f.day != null && f.name == f.day) "${f.day} " else f.name) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Rinomina cartella") },
            text = {
                androidx.compose.material3.OutlinedTextField(name, { name = it }, singleLine = true,
                    label = { Text("Nome") }, placeholder = { Text("es. 2026-12-24 Regionali Bari") })
            },
            confirmButton = {
                Button(onClick = {
                    val target = name
                    editing = null
                    cs.launch {
                        val n = withContext(Dispatchers.IO) { UsbCamera.renameFolder(ctx, f, target) }
                        val pr = it.dd.watermark.data.Prefs(ctx)
                        if (n > 0 && it.dd.watermark.publish.Publisher.davConfigured(ctx)) {
                            val newName = UsbCamera.folders(ctx).firstOrNull { it.count > 0 && it.path.endsWith("/" + target.trim() + "/", true) }?.name ?: target.trim()
                            it.dd.watermark.publish.Publisher.moveDav(ctx, "${pr.cameraCloudFolder}/${f.name}", "${pr.cameraCloudFolder}/$newName")
                        }
                        vm.toast(if (n > 0) "Cartella rinominata ($n foto)" else "Non sono riuscito a rinominare la cartella")
                        reload++
                    }
                }, enabled = name.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White)) { Text("SALVA") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Annulla") } },
        )
    }
}
