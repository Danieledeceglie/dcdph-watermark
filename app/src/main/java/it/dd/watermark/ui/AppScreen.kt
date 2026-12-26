package it.dd.watermark.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.IconButton
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import it.dd.watermark.publish.Publisher
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import it.dd.watermark.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.dd.watermark.core.AdaptiveTone
import it.dd.watermark.core.Anchor
import it.dd.watermark.core.LogoColor
import android.content.Intent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import it.dd.watermark.core.PatternGeometry
import it.dd.watermark.core.Placement
import it.dd.watermark.core.ToneSampler
import it.dd.watermark.core.EngineState
import it.dd.watermark.core.WatermarkConfig
import it.dd.watermark.core.WatermarkEngine
import it.dd.watermark.core.WatermarkGeometry
import it.dd.watermark.data.ThemeMode
import it.dd.watermark.update.UpdateState
import it.dd.watermark.update.Updater
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

internal enum class Tab(val label: String) {
    HOME("Home"), WATERMARK("Logo e stile"), AUTO("Automatico"), BATCH("Elabora foto"), SHARE("Tagga e invia"),
    HISTORY("Storico"), CAMERA("Reflex USB"), HYPEROS("Configura HyperOS"), SETTINGS("Impostazioni"), SITE("Il mio sito"), MORE("Altro");

    /** Pagine raggiungibili dalla barra in basso: niente freccia indietro. */
    val isRoot get() = this == HOME || this == SHARE || this == SITE || this == MORE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(vm: MainViewModel, ui: UiState) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    val engine by WatermarkEngine.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var perm by remember { mutableIntStateOf(0) } // forza la rilettura dei permessi

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { perm++ }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { perm++ }
    LaunchedEffect(perm) { vm.onPermissionsChanged(SystemHelpers.hasFullMediaAccess(ctx)) }
    LaunchedEffect(Unit) { vm.checkUpdates(manual = false) }
    val usbAttached by it.dd.watermark.media.UsbCamera.attached.collectAsStateWithLifecycle()
    LaunchedEffect(usbAttached) { if (usbAttached > 0) tab = Tab.CAMERA }
    val openReq by it.dd.watermark.service.SiteNotifyWorker.openRequests.collectAsStateWithLifecycle()
    LaunchedEffect(openReq) { if (openReq) tab = Tab.SITE }
    LaunchedEffect(Unit) {
        if (ui.onboardingDone && !SystemHelpers.hasFullMediaAccess(ctx)) permLauncher.launch(SystemHelpers.requestedPermissions())
    }
    LaunchedEffect(ui.message) {
        ui.message?.let { snackbar.showSnackbar(it); vm.toast(null) }
    }

    BackHandler(enabled = tab != Tab.HOME && ui.editor == null) { tab = if (tab in MORE_TABS) Tab.MORE else Tab.HOME }

    // Nuove foto: scegli → modifica → tag → salva
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { vm.startEditor(it) }
    val pickPhotos = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    // Area Figurine: stesso flusso, ma ogni foto parte come figurina
    val figPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { vm.startEditor(it, figurine = true) }
    val pickFigurine = { figPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    // Aggiornamento pronto: la richiesta di installazione parte da qui, con l'app in primo piano.
    val update by Updater.state.collectAsStateWithLifecycle()
    LaunchedEffect(update) {
        when (val s = update) {
            is UpdateState.NeedsConfirm -> runCatching { ctx.startActivity(s.intent) }
            is UpdateState.ReadyManual -> Updater.manualInstallIntent(ctx)?.let { runCatching { ctx.startActivity(it) } }
            else -> Unit
        }
    }

    ui.pendingConnect?.let { (site, _) ->
        val host = Uri.parse(site).host ?: site
        AlertDialog(
            onDismissRequest = { vm.confirmConnect(false) },
            title = { Text("Collegare il sito?") },
            text = {
                Text("L'app pubblicherà le foto che scegli su:\n\n$host\n\nConferma solo se hai appena toccato " +
                    "\"Collega l'app\" nella TUA area admin.")
            },
            confirmButton = { TextButton(onClick = { vm.confirmConnect(true); tab = Tab.SETTINGS }) { Text("Collega") } },
            dismissButton = { TextButton(onClick = { vm.confirmConnect(false) }) { Text("Annulla") } }
        )
    }

    val hasMediaTop = remember(perm) { SystemHelpers.hasFullMediaAccess(ctx) }
    if (!ui.onboardingDone) {
        Onboarding(vm, ui, hasMediaTop, perm) { permLauncher.launch(SystemHelpers.requestedPermissions()) }
        return
    }
    ui.editor?.let { session ->
        EditorScreen(vm, ui, session, onMore = if (session.figurine) pickFigurine else pickPhotos, onGallery = { tab = Tab.SHARE })
        return
    }

    Scaffold(
        topBar = {
            if (tab != Tab.HOME) CenterAlignedTopAppBar(
                navigationIcon = {
                    if (!tab.isRoot) IconButton(onClick = { tab = if (tab in MORE_TABS) Tab.MORE else Tab.HOME }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Indietro")
                    }
                },
                title = {
                    if (tab == Tab.HOME) Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(BrandDark), contentAlignment = Alignment.Center) {
                            Image(painterResource(R.mipmap.ic_launcher_fg), contentDescription = null, Modifier.size(32.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("DCD Watermark", fontWeight = FontWeight.SemiBold)
                    } else Text(tab.label.uppercase(), fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { BottomBar(tab, onTab = { tab = it }, onNew = pickPhotos) },
    ) { pad ->
        val hasMedia = remember(perm) { SystemHelpers.hasFullMediaAccess(ctx) }
        val partial = remember(perm) { SystemHelpers.hasPartialAccess(ctx) }
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                val forward = !targetState.isRoot || (initialState == Tab.HOME && targetState != Tab.HOME)
                (slideInHorizontally(tween(320)) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(320)))
                    .togetherWith(slideOutHorizontally(tween(260)) { if (forward) -it / 6 else it / 6 } + fadeOut(tween(200)))
            },
            label = "pagine"
        ) { page ->
            LazyColumn(
                Modifier.fillMaxSize().padding(pad),
                contentPadding = if (page == Tab.HOME) PaddingValues(bottom = 32.dp) else PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!hasMedia && page != Tab.HOME) item {
                    Box(Modifier.padding(horizontal = if (page == Tab.HOME) 16.dp else 0.dp).padding(top = if (page == Tab.HOME) 40.dp else 0.dp)) {
                    PermissionCard(partial,
                        onRequest = { permLauncher.launch(SystemHelpers.requestedPermissions()) },
                        onSettings = { ctx.startActivity(SystemHelpers.appDetails(ctx)) })
                    }
                }
                when (page) {
                    Tab.HOME -> item { HomeTab(vm, ui, engine, hasMedia, perm, onNewPhotos = pickPhotos, onFigurine = pickFigurine) { tab = it } }
                    Tab.WATERMARK -> item { WatermarkTab(vm, ui) }
                    Tab.AUTO -> item { AutoTab(vm, ui, engine, hasMedia, perm) }
                    Tab.BATCH -> item { BatchTab(vm, ui, engine, hasMedia) }
                    Tab.SHARE -> item { ShareTab(vm, ui) }
                    Tab.HISTORY -> item { HistoryTab(vm, ui) }
                    Tab.CAMERA -> { item { CameraTab(vm) }; item { CameraFoldersCard(vm) }; item { WirelessCanonCard(vm, ui) { tab = Tab.AUTO } } }
                    Tab.HYPEROS -> item { HyperOsTab(perm) }
                    Tab.SETTINGS -> item { SettingsTab(vm, ui) }
                    Tab.SITE -> item { SiteTab(vm, ui) { tab = it } }
                    Tab.MORE -> item { MoreTab(ui, perm, onNewPhotos = pickPhotos, onFigurine = pickFigurine) { tab = it } }
                }
            }
        }
    }
}

internal val BrandDark = Color(0xFF1F1B18)
internal val BrandAmber = Color(0xFFE0A458)

@Composable
internal fun Section(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title.uppercase(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            content()
        }
    }
}

@Composable
private fun PermissionCard(partial: Boolean, onRequest: () -> Unit, onSettings: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Accesso alle foto necessario", style = MaterialTheme.typography.titleMedium)
            Text(
                if (partial) "Hai concesso l'accesso solo ad alcune foto. Per rilevare automaticamente i nuovi scatti scegli \"Consenti tutto\"."
                else "Senza il permesso Foto l'app non può vedere i nuovi scatti né salvare le copie con logo.",
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRequest) { Text("Concedi") }
                OutlinedButton(onClick = onSettings) { Text("Impostazioni app") }
            }
        }
    }
}

// ---------------------------------------------------------------- Watermark

@Composable
internal fun WatermarkTab(vm: MainViewModel, ui: UiState) {
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let(vm::importLogo)
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        uri?.let(vm::setPreviewPhoto)
    }
    val cfg = ui.config
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    confirmDelete?.let { name ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Eliminare il logo?") },
            text = { Text("\"${name.removeSuffix(".png")}\" verrà rimosso dalla libreria dell'app. Le foto già elaborate non cambiano.") },
            confirmButton = { TextButton(onClick = { vm.deleteLogo(name); confirmDelete = null }) { Text("Elimina") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Annulla") } }
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section("Loghi", "PNG con sfondo trasparente, applicato alla risoluzione originale. Tocca un logo per usarlo.") {
            if (ui.logos.isEmpty()) Text("Nessun logo nella libreria.", style = MaterialTheme.typography.bodySmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ui.logos, key = { it.name }) { item ->
                    val selected = item.name == ui.activeLogo
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
                        Box(
                            Modifier.size(88.dp).clip(RoundedCornerShape(8.dp)).background(Checker)
                                .border(if (selected) 3.dp else 0.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    RoundedCornerShape(8.dp))
                                .clickable { vm.selectLogo(item.name) },
                            contentAlignment = Alignment.Center
                        ) { Image(item.thumb, contentDescription = item.name, Modifier.padding(6.dp).fillMaxSize()) }
                        Text(item.name.removeSuffix(".png"), style = MaterialTheme.typography.labelSmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${item.width}×${item.height}", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (ui.logo != null && !ui.logoHasAlpha) Text("Attenzione: il logo selezionato non ha trasparenza",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { logoPicker.launch(arrayOf("image/png")) }) { Text("Importa PNG") }
                ui.activeLogo?.let { active ->
                    OutlinedButton(onClick = { confirmDelete = active }) { Text("Elimina selezionato") }
                }
            }
        }
        Section("Anteprima") {
            WatermarkPreview(ui.preview, ui.logo, cfg)
            OutlinedButton(onClick = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text("Scegli foto di anteprima") }
        }
        Section("Colore del logo",
            "Automatico: bianco sugli sfondi scuri, scuro su quelli chiari, deciso foto per foto analizzando lo sfondo sotto il logo.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LogoColor.entries.forEach { c ->
                    FilterChip(selected = cfg.color == c, onClick = { vm.updateConfig(cfg.copy(color = c)) },
                        label = { Text(c.label) })
                }
            }
        }
        Section("Modalità", if (cfg.placement == Placement.PATTERN)
            "Il logo viene ripetuto su tutta la foto con posizioni e rotazioni casuali, diverse per ogni foto." else null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Placement.entries.forEach { p ->
                    FilterChip(selected = cfg.placement == p, onClick = { vm.updateConfig(cfg.copy(placement = p)) },
                        label = { Text(p.label) })
                }
            }
        }
        if (cfg.placement == Placement.PATTERN) {
            Section("Motivo") {
                LabeledSlider("Dimensione di ogni logo", "${cfg.patternSizePercent.roundToInt()}%", cfg.patternSizePercent,
                    PatternGeometry.MIN_SIZE..PatternGeometry.MAX_SIZE) { vm.updateConfig(cfg.copy(patternSizePercent = it)) }
                LabeledSlider("Densità", listOf("Rada", "Bassa", "Media", "Alta", "Fitta")[cfg.density.coerceIn(1, 5) - 1],
                    cfg.density.toFloat(), 1f..5f, steps = 3) { vm.updateConfig(cfg.copy(density = it.roundToInt())) }
                LabeledSlider("Opacità", "${(cfg.opacity * 100).roundToInt()}%", cfg.opacity, 0.05f..1f) {
                    vm.updateConfig(cfg.copy(opacity = it))
                }
                Text("Suggerimento: per il motivo un'opacità tra 20% e 40% protegge la foto senza coprirla.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
        Section("Posizione", cfg.anchor.label) {
            AnchorPicker(cfg.anchor) { vm.updateConfig(cfg.copy(anchor = it)) }
        }
        Section("Dimensione, opacità e margine") {
            LabeledSlider("Dimensione", "${cfg.sizePercent.roundToInt()}% del lato corto", cfg.sizePercent,
                WatermarkConfig.MIN_SIZE..WatermarkConfig.MAX_SIZE) { vm.updateConfig(cfg.copy(sizePercent = it)) }
            LabeledSlider("Opacità", "${(cfg.opacity * 100).roundToInt()}%", cfg.opacity, 0.05f..1f) {
                vm.updateConfig(cfg.copy(opacity = it))
            }
            LabeledSlider("Margine", "${"%.1f".format(cfg.marginPercent)}%", cfg.marginPercent,
                0f..WatermarkConfig.MAX_MARGIN) { vm.updateConfig(cfg.copy(marginPercent = it)) }
        }
        }
    }
}

/** Selettore visivo: un fotogramma con 9 punti di ancoraggio. */
@Composable
private fun AnchorPicker(selected: Anchor, onSelect: (Anchor) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(16.dp))
            .background(cs.surfaceVariant).padding(12.dp)
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Anchor.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { a ->
                        val sel = a == selected
                        Box(
                            Modifier.size(width = 60.dp, height = 38.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (sel) cs.primary else cs.surface)
                                .border(1.dp, if (sel) cs.primary else cs.outlineVariant, RoundedCornerShape(10.dp))
                                .clickable { onSelect(a) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (sel) Text("DCD", color = cs.onPrimary, style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private val Checker = Brush.linearGradient(listOf(Color(0xFFE8E8E8), Color(0xFFBDBDBD)))

@Composable
private fun LabeledSlider(label: String, value: String, v: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = v, onValueChange = onChange, valueRange = range, steps = steps)
    }
}

private const val PREVIEW_SEED = 2026L

/**
 * Anteprima in tempo reale: usa lo stesso calcolo geometrico dell'elaborazione a piena risoluzione.
 * Con il confronto attivo, trascinando la barra si vede a sinistra la foto con il logo e a destra l'originale.
 */
@Composable
private fun WatermarkPreview(base: ImageBitmap?, logo: ImageBitmap?, cfg: WatermarkConfig) {
    val ratio = base?.let { it.width.toFloat() / it.height } ?: (4f / 3f)
    var compare by rememberSaveable { mutableStateOf(false) }
    var split by remember { mutableFloatStateOf(0.5f) }
    val shownSplit by animateFloatAsState(if (compare) split else 1f, label = "split")
    // Il colore adattivo richiede di leggere i pixel: lo calcoliamo solo quando cambiano foto, logo o stile.
    val stamps = remember(base, logo, cfg) { logo?.let { computeStamps(base, it, cfg) } ?: emptyList() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            Canvas(
                Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(16.dp))
                    .pointerInput(compare) {
                        if (compare) detectHorizontalDragGestures { change, _ ->
                            split = (change.position.x / size.width).coerceIn(0.02f, 0.98f)
                        }
                    }
            ) {
                val w = size.width.roundToInt().coerceAtLeast(1)
                val h = size.height.roundToInt().coerceAtLeast(1)
                if (base != null) drawImage(base, dstSize = IntSize(w, h), filterQuality = FilterQuality.Medium)
                else drawRect(Brush.linearGradient(listOf(Color(0xFF4E6175), Color(0xFFD8A878))))
                if (logo != null) {
                    val s = size.width / (base?.width ?: 4000)
                    clipRect(right = size.width * shownSplit) {
                        stamps.forEach { st ->
                            rotate(st.rotation, pivot = Offset(st.cx * s, st.cy * s)) {
                                drawImage(
                                    logo,
                                    dstOffset = IntOffset(((st.cx - st.width / 2) * s).roundToInt(), ((st.cy - st.height / 2) * s).roundToInt()),
                                    dstSize = IntSize((st.width * s).roundToInt().coerceAtLeast(1), (st.height * s).roundToInt().coerceAtLeast(1)),
                                    alpha = cfg.opacity,
                                    colorFilter = st.tint?.let { ColorFilter.tint(Color(it), BlendMode.SrcIn) },
                                    filterQuality = FilterQuality.High
                                )
                            }
                        }
                    }
                }
                if (shownSplit < 0.999f) {
                    val x = size.width * shownSplit
                    drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 3.dp.toPx())
                    drawCircle(Color.White, radius = 14.dp.toPx(), center = Offset(x, size.height / 2))
                    drawCircle(BrandDark, radius = 5.dp.toPx(), center = Offset(x, size.height / 2))
                }
            }
            if (compare) {
                PreviewLabel("Con logo", Modifier.align(Alignment.TopStart).padding(8.dp))
                PreviewLabel("Originale", Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
        }
        FilterChip(selected = compare, onClick = { compare = !compare; split = 0.5f },
            label = { Text(if (compare) "Confronto attivo: trascina sulla foto" else "Confronta prima / dopo") })
    }
}

@Composable
private fun PreviewLabel(text: String, modifier: Modifier) {
    Text(text, modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.55f))
        .padding(horizontal = 8.dp, vertical = 3.dp), color = Color.White, style = MaterialTheme.typography.labelSmall)
}

private class PreviewStamp(val cx: Float, val cy: Float, val width: Float, val height: Float, val rotation: Float, val tint: Int?)

/** Posizioni (in pixel della foto) e colori del logo per l'anteprima: logo singolo = un solo elemento non ruotato. */
private fun computeStamps(base: ImageBitmap?, logo: ImageBitmap, cfg: WatermarkConfig): List<PreviewStamp> {
    val imgW = base?.width ?: 4000
    val imgH = base?.height ?: 3000
    val baseBmp = base?.asAndroidBitmap()
    val logoBmp = logo.asAndroidBitmap()
    return if (cfg.placement == Placement.PATTERN) {
        PatternGeometry.compute(imgW, imgH, logo.width, logo.height, cfg, PREVIEW_SEED).map { st ->
            val t = if (baseBmp != null) ToneSampler.tintFor(baseBmp, logoBmp, st.box(), cfg.color, grid = 8)
            else AdaptiveTone.tint(cfg.color, null)
            PreviewStamp(st.cx, st.cy, st.width, st.height, st.rotation, t)
        }
    } else {
        val r = WatermarkGeometry.compute(imgW, imgH, logo.width, logo.height, cfg)
        val t = if (baseBmp != null) ToneSampler.tintFor(baseBmp, logoBmp, r, cfg.color) else AdaptiveTone.tint(cfg.color, null)
        listOf(PreviewStamp(r.left + r.width / 2, r.top + r.height / 2, r.width, r.height, 0f, t))
    }
}

// ---------------------------------------------------------------- Automatico

@Composable
internal fun AutoTab(vm: MainViewModel, ui: UiState, engine: EngineState, hasMedia: Boolean, perm: Int) {
    val ctx = LocalContext.current
    val notifOk = remember(perm) { SystemHelpers.hasNotifications(ctx) }
    val locationOk = remember(perm) { SystemHelpers.hasLocationAccess(ctx) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section("Monitoraggio automatico",
            "Ogni nuova foto negli album selezionati viene copiata con il logo nell'album \"${ui.outputAlbum}\". L'originale non viene toccato.") {
            val canEnable = hasMedia && ui.logo != null && ui.sources.isNotEmpty()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (ui.monitoring) "Attivo" else "Disattivato", Modifier.weight(1f))
                Switch(checked = ui.monitoring, enabled = ui.monitoring || canEnable, onCheckedChange = {
                    if (!vm.setMonitoring(it)) vm.toast("Android ha impedito l'avvio del servizio: riapri l'app e riprova")
                })
            }
            when {
                ui.logo == null -> Hint("Scegli prima il logo in \"Logo e stile\".")
                ui.sources.isEmpty() -> Hint("Seleziona almeno un album sorgente qui sotto.")
                !notifOk -> Hint("Notifiche disattivate: il servizio funziona, ma Android nasconde la notifica di stato.")
            }
            if (!locationOk && hasMedia) Hint("Permesso \"Posizione nei contenuti multimediali\" negato: le copie non conterranno le coordinate GPS.")
            engine.lastMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }

        Section("Album sorgente",
            "Fotocamera Xiaomi: \"Camera\" (DCIM/Camera). Reflex: seleziona la cartella in cui l'app del produttore " +
                "salva le foto trasferite (es. SnapBridge, Canon Camera Connect, Imaging Edge, Lumix Sync). " +
                "L'album compare dopo il primo trasferimento.") {
            if (ui.albums.isEmpty()) Text(if (hasMedia) "Nessun album trovato." else "Concedi l'accesso alle foto.",
                style = MaterialTheme.typography.bodySmall)
            ui.albums.forEach { a ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = a.album.bucketId in ui.sources, onCheckedChange = { vm.toggleSource(a.album.bucketId) })
                    Column(Modifier.weight(1f)) {
                        Text(a.album.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${a.album.relativePath} · ${a.album.count} foto", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            TextButton(onClick = { vm.refreshAlbums() }) { Text("Aggiorna elenco") }
        }

    }
}

@Composable
internal fun HyperOsTab(perm: Int) {
    val ctx = LocalContext.current
    val batteryOk = remember(perm) { SystemHelpers.ignoringBatteryOptimizations(ctx) }
    val notifOk = remember(perm) { SystemHelpers.hasNotifications(ctx) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section("Configurazione HyperOS",
            "HyperOS chiude in modo aggressivo le app in background. Per un monitoraggio affidabile completa tutti i passaggi.") {
            StepRow("1. Batteria: nessuna restrizione", batteryOk) {
                if (SystemHelpers.isXiaomi()) SystemHelpers.openXiaomiBatterySaver(ctx) else SystemHelpers.requestIgnoreBattery(ctx)
            }
            if (!batteryOk) TextButton(onClick = { SystemHelpers.requestIgnoreBattery(ctx) }) {
                Text("Escludi dall'ottimizzazione batteria Android")
            }
            StepRow("2. Avvio automatico", null) { SystemHelpers.openAutostart(ctx) }
            StepRow("3. Notifiche consentite", notifOk) { ctx.startActivity(SystemHelpers.appDetails(ctx)) }
            Text("4. Apri le app recenti, tieni premuta la scheda di DCD Watermark e tocca il lucchetto.",
                style = MaterialTheme.typography.bodyMedium)
        }

    }
}

@Composable
internal fun SettingsTab(vm: MainViewModel, ui: UiState) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutputAlbumSection(ui.outputAlbum, vm::setOutputAlbum)
        TagListsSection(vm, ui.tagLists)
        SiteSection(ui.site, vm)
        DriveSection(ui.drive, vm)
        UpdateSection(ui.autoUpdate, vm)
        Section("Impostazioni") {
            LabeledSlider("Qualità JPEG", "${ui.jpegQuality}", ui.jpegQuality.toFloat(), 80f..100f) { vm.setQuality(it.roundToInt()) }
            Text("Tema", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { t ->
                    FilterChip(selected = ui.theme == t, onClick = { vm.setTheme(t) }, label = { Text(t.label) })
                }
            }
        }
    }
}

@Composable
private fun SiteSection(current: SiteSettings, vm: MainViewModel) {
    val ctx = LocalContext.current
    var url by rememberSaveable(current.url) { mutableStateOf(current.url) }
    var token by rememberSaveable(current.token) { mutableStateOf(current.token) }
    var maxSide by rememberSaveable(current.maxSide) { mutableIntStateOf(current.maxSide) }
    Section("Sito danieledeceglie.it",
        if (current.configured) "Collegato: puoi pubblicare nel Portfolio e nelle gallerie evento."
        else "Dal telefono apri l'area admin del sito → Impostazioni → \"Collega l'app\" e tocca il pulsante: l'app si configura da sola.") {
        if (!current.configured) OutlinedButton(onClick = {
            runCatching {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.danieledeceglie.it/admin/settings.php"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }) { Text("Apri area admin") }
        OutlinedTextField(url, { url = it }, label = { Text("Sito") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        OutlinedTextField(token, { token = it }, label = { Text("Token (da Admin → Impostazioni)") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Text("Foto per le gallerie evento", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Risoluzione piena", 2560 to "2560 px").forEach { (v, l) ->
                FilterChip(selected = maxSide == v, onClick = { maxSide = v }, label = { Text(l) })
            }
        }
        Text("Il Portfolio riceve sempre 2560 px. Sul sito non vengono mai inviati i dati GPS.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = { vm.saveSite(SiteSettings(url, token, maxSide)); vm.testSite(); vm.loadSiteEvents()
            if (it.dd.watermark.data.Prefs(ctx).siteNotify) it.dd.watermark.service.SiteNotifyWorker.schedule(ctx) },
            enabled = url.isNotBlank() && token.isNotBlank()) { Text("Salva e prova") }
        var notify by remember { mutableStateOf(it.dd.watermark.data.Prefs(ctx).siteNotify) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Notifiche dal sito")
                Text("Avviso sul telefono quando qualcuno chiede gli originali o ti scrive dal modulo Contatti (controllo ogni 15 minuti).",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = notify, onCheckedChange = { on ->
                notify = on
                it.dd.watermark.data.Prefs(ctx).siteNotify = on
                if (on) it.dd.watermark.service.SiteNotifyWorker.schedule(ctx) else it.dd.watermark.service.SiteNotifyWorker.cancel(ctx)
            })
        }
    }
}

@Composable
private fun DriveSection(current: DriveSettings, vm: MainViewModel) {
    var url by rememberSaveable(current.url) { mutableStateOf(current.url) }
    var user by rememberSaveable(current.user) { mutableStateOf(current.user) }
    var pass by rememberSaveable(current.pass) { mutableStateOf(current.pass) }
    var folder by rememberSaveable(current.folder) { mutableStateOf(current.folder) }
    val ctx = LocalContext.current
    val prefs = remember { it.dd.watermark.data.Prefs(ctx) }
    var camCloud by remember { mutableStateOf(prefs.cameraCloud) }
    var camWifi by remember { mutableStateOf(prefs.cameraCloudWifiOnly) }
    var camFolder by rememberSaveable { mutableStateOf(prefs.cameraCloudFolder) }
    Section("Cloud: Nextcloud / Aruba Drive",
        "Indirizzo WebDAV: in Nextcloud lo trovi in File → Impostazioni file (in basso a sinistra), di solito " +
            "https://<server>/remote.php/dav/files/<utente>/. Usa il nome utente e una password per app " +
            "(Impostazioni personali → Sicurezza). Le foto vengono salvate a piena risoluzione.") {
        var tree by remember { mutableStateOf(it.dd.watermark.publish.CloudFolder.label(ctx)) }
        val pickTree = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { u ->
            if (u != null) {
                it.dd.watermark.publish.CloudFolder.set(ctx, u)
                tree = it.dd.watermark.publish.CloudFolder.label(ctx).ifBlank { "cartella scelta" }
                vm.toast("Cloud collegato tramite l'app Nextcloud")
            }
        }
        Text("Con l'app Nextcloud (consigliato per Aruba Drive)", fontWeight = FontWeight.Bold)
        Hint("Installa e accedi all'app ufficiale Nextcloud. Poi tocca qui sotto, nel menu ☰ del selettore scegli Nextcloud e la cartella di destinazione: DCD Watermark ci scrive, il caricamento lo fa l'app Nextcloud.")
        if (tree.isNotBlank()) {
            Text("✓ Collegato: $tree", color = Color(0xFF3FBF6F), fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickTree.launch(null) }) { Text("Cambia cartella") }
                TextButton(onClick = { it.dd.watermark.publish.CloudFolder.clear(ctx); tree = "" }) { Text("Scollega") }
            }
        } else Button(onClick = { pickTree.launch(null) }) { Text("Scegli cartella Nextcloud") }
        Spacer(Modifier.height(8.dp))
        Text("Oppure con WebDAV", fontWeight = FontWeight.Bold)

        OutlinedTextField(url, { url = it }, label = { Text("Indirizzo WebDAV") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(user, { user = it }, label = { Text("Nome utente") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(pass, { pass = it }, label = { Text("Password per app") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(folder, { folder = it }, label = { Text("Cartella nel Drive") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
        val focus = androidx.compose.ui.platform.LocalFocusManager.current
        val cs = rememberCoroutineScope()
        var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
        var testing by remember { mutableStateOf(false) }
        Button(onClick = {
            focus.clearFocus()
            vm.saveDrive(DriveSettings(url.trim(), user.trim(), pass.trim(), folder))
            testing = true; result = null
            cs.launch {
                result = Publisher.pingDrive(ctx).fold({ true to it }, { false to (it.message ?: "errore di connessione") })
                testing = false
            }
        }, enabled = !testing && url.isNotBlank() && user.isNotBlank() && pass.isNotBlank()) {
            Text(if (testing) "Verifico…" else "Salva e prova")
        }
        if (url.isBlank() || user.isBlank() || pass.isBlank())
            Hint("Compila indirizzo, nome utente e password per app per attivare il pulsante.")
        result?.let { (ok, msg) ->
            Text((if (ok) "✓ " else "✗ ") + msg, color = if (ok) Color(0xFF3FBF6F) else Pista.Red, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text("Originali della reflex", fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Copia su Nextcloud le foto importate", Modifier.weight(1f))
            Switch(checked = camCloud, onCheckedChange = { camCloud = it; prefs.cameraCloud = it })
        }
        var camFree by remember { mutableStateOf(prefs.cameraCloudFreeSpace) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Originali solo su Nextcloud")
                Text("Dopo il caricamento l'originale importato col cavo viene tolto dal telefono: sul telefono restano le foto web di Camera Connect.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = camFree, onCheckedChange = { camFree = it; prefs.cameraCloudFreeSpace = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Solo con Wi-Fi (niente consumo di giga)", Modifier.weight(1f))
            Switch(checked = camWifi, onCheckedChange = { camWifi = it; prefs.cameraCloudWifiOnly = it })
        }
        OutlinedTextField(camFolder, { camFolder = it; prefs.cameraCloudFolder = it },
            label = { Text("Cartella su Nextcloud per gli originali") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Hint("Dentro questa cartella ne viene creata una per giorno, con lo stesso nome della cartella sul telefono.")
        Spacer(Modifier.height(8.dp))
        Text("Cartelle degli eventi", fontWeight = FontWeight.Bold)
        var evFolders by remember { mutableStateOf(prefs.eventFolders) }
        var evRoot by remember { mutableStateOf(prefs.eventFoldersRoot) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Crea una cartella per ogni evento del sito")
                Text("Quando crei un evento (dall'app o dal sito) compare su Nextcloud: $evRoot/anno/data titolo.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = evFolders, onCheckedChange = { evFolders = it; prefs.eventFolders = it })
        }
        OutlinedTextField(evRoot, { evRoot = it; prefs.eventFoldersRoot = it },
            label = { Text("Cartella principale degli eventi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = {
            vm.loadSiteEventsThen { list -> vm.syncEventFolders(list, force = true) }
        }) { Text("Crea adesso le cartelle degli eventi") }
    }
}

@Composable
private fun UpdateSection(auto: Boolean, vm: MainViewModel) {
    val ctx = LocalContext.current
    val state by Updater.state.collectAsStateWithLifecycle()
    val canInstall = remember(state) { Updater.canInstall(ctx) }
    Section("Aggiornamenti", "Versione installata: ${Updater.currentVersion}. L'app controlla GitHub ogni 12 ore e all'apertura.") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Aggiornamento automatico", Modifier.weight(1f))
            Switch(checked = auto, onCheckedChange = vm::setAutoUpdate)
        }
        if (!canInstall) {
            Hint("Per installare gli aggiornamenti consenti a DCD Watermark di installare app sconosciute.")
            OutlinedButton(onClick = { SystemHelpers.openInstallPermission(ctx) }) { Text("Consenti installazione") }
        }
        Text(when (val s = state) {
            UpdateState.Idle -> ""
            UpdateState.Checking -> "Controllo in corso…"
            UpdateState.UpToDate -> "Hai l'ultima versione."
            is UpdateState.Available -> "Disponibile la versione ${s.info.version}."
            is UpdateState.Downloading -> "Download ${s.percent}%…"
            UpdateState.Installing -> "Installazione in corso…"
            is UpdateState.NeedsConfirm -> "Conferma l'installazione nella finestra di Android."
            is UpdateState.ReadyManual -> "Versione ${s.version} scaricata e verificata: tocca Installa."
            is UpdateState.Error -> "Errore aggiornamento: ${s.message}"
        }, style = MaterialTheme.typography.bodySmall)
        (state as? UpdateState.ReadyManual)?.let {
            Button(onClick = { Updater.manualInstallIntent(ctx)?.let { i -> runCatching { ctx.startActivity(i) } } }) {
                Text("Installa aggiornamento")
            }
        }
        (state as? UpdateState.NeedsConfirm)?.let { s ->
            Button(onClick = { runCatching { ctx.startActivity(s.intent) } }) { Text("Conferma installazione") }
        }
        FilledTonalButton(enabled = state !is UpdateState.Checking && state !is UpdateState.Downloading,
            onClick = { vm.checkUpdates(manual = true) }) { Text("Controlla ora") }
    }
}

@Composable
internal fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)

@Composable
private fun StepRow(label: String, ok: Boolean?, onOpen: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            (when (ok) { true -> "✓ "; false -> "✗ "; null -> "" }) + label,
            Modifier.weight(1f),
            color = when (ok) { true -> MaterialTheme.colorScheme.primary; false -> MaterialTheme.colorScheme.error; null -> Color.Unspecified }
        )
        FilledTonalButton(onClick = onOpen) { Text("Apri") }
    }
}

// ---------------------------------------------------------------- Elabora

@Composable
private fun OutputAlbumSection(current: String, onSave: (String) -> Unit) {
    var text by rememberSaveable(current) { mutableStateOf(current) }
    Section("Album di destinazione",
        "Le copie con il logo vengono salvate in ${it.dd.watermark.core.Naming.relativePathFor(current).trimEnd('/')}, separate dagli originali, e compaiono nella Galleria come album \"$current\". " +
            "L'album viene creato con la prima foto elaborata.") {
        OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true,
            label = { Text("Nome album") }, modifier = Modifier.fillMaxWidth())
        Button(enabled = text.trim().isNotEmpty() && text.trim() != current, onClick = { onSave(text) }) {
            Text("Usa questo album")
        }
    }
}

@Composable
internal fun BatchTab(vm: MainViewModel, ui: UiState, engine: EngineState, hasMedia: Boolean) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        vm.startEditor(uris)
    }
    val canRun = ui.logo != null && !engine.running
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (engine.running) Section("Elaborazione in corso") {
            LinearProgressIndicator(
                progress = { if (engine.total == 0) 0f else engine.done.toFloat() / engine.total },
                modifier = Modifier.fillMaxWidth()
            )
            Text("${engine.done + 1} di ${engine.total} · ${engine.current ?: ""}", style = MaterialTheme.typography.bodySmall)
        }
        if (ui.logo == null) Hint("Scegli prima il logo in \"Logo e stile\".")
        Section("Elabora", "Scegli le foto: per ognuna modifiche, tag e logo, poi la successiva.") {
            Button(enabled = canRun, onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text("Seleziona foto…") }
        }
        Section("Interi album") {
            if (!hasMedia) Text("Concedi l'accesso alle foto.", style = MaterialTheme.typography.bodySmall)
            else if (ui.albums.isEmpty()) Text("Nessun album con foto trovato. Scatta o trasferisci una foto e torna qui.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ui.albums.forEach { a ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.album.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${a.pending} da elaborare su ${a.album.count}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(enabled = canRun && a.pending > 0, onClick = { vm.processAlbum(a.album.bucketId) }) {
                        Text("Elabora")
                    }
                }
            }
        }
    }
}

@Composable
internal fun HistoryTab(vm: MainViewModel, ui: UiState) {
    var confirmClear by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section("Storico", "${ui.processedCount} foto elaborate") {
            val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
            ui.log.take(30).forEach { e ->
                Text("${if (e.ok) "✓" else "✗"} ${e.name} · ${fmt.format(Date(e.at))}" + (e.message?.let { " – $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (e.ok) Color.Unspecified else MaterialTheme.colorScheme.error)
            }
            HorizontalDivider()
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = { confirmClear = true }) { Text("Azzera storico duplicati") }
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Azzerare lo storico?") },
        text = { Text("Le foto già elaborate potranno essere elaborate di nuovo, creando altre copie. Le copie esistenti non vengono cancellate.") },
        confirmButton = { TextButton(onClick = { confirmClear = false; vm.clearHistory() }) { Text("Azzera") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Annulla") } }
    )
}
