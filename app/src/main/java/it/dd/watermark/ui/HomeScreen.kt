package it.dd.watermark.ui

import androidx.compose.material.icons.rounded.Style
import android.graphics.BitmapFactory
import it.dd.watermark.core.FigurinaClub
import android.content.Intent
import android.net.Uri
import android.util.Size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.ui.unit.sp
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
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

private data class HomeAction(
    val tab: Tab?,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val warn: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

@Composable
internal fun HomeTab(
    vm: MainViewModel,
    ui: UiState,
    engine: EngineState,
    hasMedia: Boolean,
    perm: Int,
    onNewPhotos: () -> Unit = {},
    onFigurine: () -> Unit = {},
    navigate: (Tab) -> Unit,
) {
    val ctx = LocalContext.current
    val batteryOk = remember(perm) { SystemHelpers.ignoringBatteryOptimizations(ctx) }
    val canEnable = hasMedia && ui.logo != null && ui.sources.isNotEmpty()
    var sharing by remember { mutableStateOf<Uri?>(null) }
    sharing?.let { uri -> ShareDialog(vm, ui, uri, ui.tags[uri.toString()]) { sharing = null } }

    val main = listOf(
        HomeAction(null, "Elabora", "Modifica · tagga · logo", Icons.Rounded.AddPhotoAlternate, onClick = onNewPhotos),
        HomeAction(Tab.SHARE, "Tagga e invia", "WhatsApp · sito · Drive", Icons.AutoMirrored.Rounded.Send),
        HomeAction(Tab.WATERMARK, "Logo e stile", ui.activeLogo?.removeSuffix(".png") ?: "Scegli il logo",
            Icons.Rounded.Palette, warn = ui.logo == null),
        HomeAction(Tab.AUTO, "Automatico", if (ui.monitoring) "Attivo · ${ui.sources.size} album" else "In pausa",
            Icons.Rounded.AutoMode, warn = ui.sources.isEmpty()),
    )
    val more = listOf(
        HomeAction(Tab.SITE, "Il mio sito", if (ui.site.configured) "Gallerie · ${ui.siteEvents.size} eventi" else "danieledeceglie.it",
            Icons.Rounded.Language),
        HomeAction(Tab.HISTORY, "Storico", "${ui.processedCount} foto elaborate", Icons.Rounded.History),
        HomeAction(null, "Galleria", "Album \"${ui.outputAlbum}\"", Icons.Rounded.Collections) {
            runCatching {
                ctx.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { vm.toast("Nessuna app Galleria trovata") }
        },
        HomeAction(Tab.HYPEROS, "HyperOS", if (batteryOk) "Configurato" else "Da completare",
            Icons.Rounded.BatteryChargingFull, warn = !batteryOk),
        HomeAction(Tab.SETTINGS, "Impostazioni", "Sito, Drive, aggiornamenti", Icons.Rounded.Settings),
    )

    Column(verticalArrangement = Arrangement.spacedBy(28.dp)) {
        HeroPista(ui, engine, canEnable, onSettings = { navigate(Tab.SETTINGS) }) { enable ->
            when {
                enable && !canEnable -> vm.restartOnboarding()
                !vm.setMonitoring(enable) -> vm.toast("Android ha impedito l'avvio del servizio: riprova")
            }
        }

        val missing = !hasMedia || ui.logo == null || ui.sources.isEmpty()
        if (missing) Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker("Per partire")
            if (!hasMedia) CheckItem("Consenti l'accesso a tutte le foto", false) { ctx.startActivity(SystemHelpers.appDetails(ctx)) }
            if (ui.logo == null) CheckItem("Scegli il logo", false) { navigate(Tab.WATERMARK) }
            if (ui.sources.isEmpty()) CheckItem("Seleziona gli album da controllare", false) { navigate(Tab.AUTO) }
        }

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            main.chunked(2).forEachIndexed { row, pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEachIndexed { col, a ->
                        val i = row * 2 + col
                        ActionTile(a, accent = i == 0, index = i) { a.onClick?.invoke() ?: a.tab?.let(navigate) }
                    }
                }
            }
            FigurineBanner(onFigurine)
        }

        if (ui.recentOutputs.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.Bottom) {
                Text("ULTIME FOTO", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                Text("TUTTE →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { navigate(Tab.SHARE) }.padding(8.dp))
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(ui.recentOutputs.take(12), key = { it.toString() }) { uri ->
                    PhotoCard(uri, ui.tags[uri.toString()]?.first, ui.published[uri.toString()]) { sharing = uri }
                }
            }
        }

        Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
            more.forEachIndexed { i, a ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 68.dp))
                ListRow(a) { a.onClick?.invoke() ?: a.tab?.let(navigate) }
            }
        }
    }
}

@Composable
private fun Kicker(text: String) = Text(text.uppercase(), style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.secondary, letterSpacing = 2.sp)

/** Copertina della Home: l'ultima foto con il logo a tutto schermo, stato del servizio e interruttore. */
@Composable
private fun HeroPista(ui: UiState, engine: EngineState, canEnable: Boolean, onSettings: () -> Unit, onToggle: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val active = ui.monitoring
    val count by animateIntAsState(ui.processedCount, tween(900, easing = FastOutSlowInEasing), label = "conteggio")
    val cover = ui.recentOutputs.firstOrNull()
    var bg by remember(cover) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(cover) {
        bg = cover?.let { u ->
            withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.loadThumbnail(u, Size(1080, 1080), null).asImageBitmap() }.getOrNull()
            }
        }
    }
    val zoom = rememberInfiniteTransition(label = "kenburns")
    val scale by zoom.animateFloat(1f, 1.08f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "s")

    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)).background(Pista.Navy)
    ) {
        if (bg != null) {
            Image(bg!!, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().graphicsLayer { scaleX = scale; scaleY = scale })
        } else {
            // Nessuna foto ancora elaborata: una foto della Polisportiva come copertina.
            Image(painterResource(R.drawable.hero_default), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().graphicsLayer { scaleX = scale; scaleY = scale })
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Pista.Navy.copy(alpha = 0.7f), 0.3f to Pista.Navy.copy(alpha = 0.35f), 0.62f to Pista.Navy.copy(alpha = 0.85f), 1f to Pista.Navy)))

        Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.mipmap.ic_launcher_fg), contentDescription = null, Modifier.size(44.dp))
                Spacer(Modifier.width(6.dp))
                Text("DCD WATERMARK", color = Color.White, fontWeight = FontWeight.Black, letterSpacing = 2.sp, fontSize = 15.sp,
                    modifier = Modifier.weight(1f))
                IconButton(onClick = onSettings, modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Impostazioni", tint = Color.White)
                }
            }
            Spacer(Modifier.height(96.dp))
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).padding(start = 4.dp, end = 14.dp, top = 4.dp, bottom = 4.dp)) {
                PulseDot(active)
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        engine.running -> "ELABORAZIONE ${engine.done + 1} DI ${engine.total}"
                        active -> "LIVE · IN ATTESA DI SCATTI"
                        else -> "IN PAUSA"
                    },
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.5.sp
                )
            }
            Spacer(Modifier.height(14.dp))
            Text("OGNI SCATTO,", color = Color.White, fontFamily = Outfit, fontWeight = FontWeight.Black, fontSize = 44.sp, lineHeight = 42.sp)
            Text("IL TUO LOGO.", color = Pista.Red, fontFamily = Outfit, fontWeight = FontWeight.Black, fontSize = 44.sp, lineHeight = 42.sp)
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$count", color = Color.White, fontFamily = Outfit, fontWeight = FontWeight.Black, fontSize = 56.sp, lineHeight = 52.sp)
                Spacer(Modifier.width(10.dp))
                Text("FOTO\nCON IL LOGO", color = Pista.Mute, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 14.sp,
                    letterSpacing = 1.sp, modifier = Modifier.padding(bottom = 6.dp))
            }
            if (engine.running) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { if (engine.total == 0) 0f else engine.done.toFloat() / engine.total },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = Pista.Red, trackColor = Color.White.copy(alpha = 0.2f)
                )
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { onToggle(!active) },
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (active) Color.White else Pista.Red,
                    contentColor = if (active) Pista.Navy else Color.White,
                    disabledContainerColor = Color.White.copy(alpha = 0.12f),
                    disabledContentColor = Color.White.copy(alpha = 0.5f),
                )
            ) {
                Text(
                    when {
                        active -> "METTI IN PAUSA"
                        canEnable -> "ATTIVA IL WATERMARK"
                        else -> "CONFIGURA IN 1 MINUTO"
                    }, fontWeight = FontWeight.Black, letterSpacing = 1.sp, fontSize = 16.sp
                )
            }
        }
    }
}

@Composable
private fun RowScope.ActionTile(a: HomeAction, accent: Boolean, index: Int, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(60L * index)
        appear.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "press")
    val bg = if (accent) Pista.Red else cs.surfaceContainerLow
    val fg = if (accent) Color.White else cs.onSurface
    Card(
        onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
        interactionSource = interaction,
        modifier = Modifier.weight(1f).height(148.dp).graphicsLayer {
            alpha = appear.value
            translationY = (1f - appear.value) * 48.dp.toPx()
            scaleX = pressScale * (0.92f + 0.08f * appear.value)
            scaleY = scaleX
        },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = bg, contentColor = fg)
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(46.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (accent) Color.White.copy(alpha = 0.2f) else Pista.Red.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) { Icon(a.icon, contentDescription = null, tint = if (accent) Color.White else Pista.Red, modifier = Modifier.size(26.dp)) }
                Spacer(Modifier.weight(1f))
                if (a.warn) Box(Modifier.size(10.dp).clip(CircleShape).background(if (accent) Color.White else cs.error))
            }
            Column {
                Text(a.title.uppercase(), fontWeight = FontWeight.Black, fontSize = 17.sp, lineHeight = 18.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(a.subtitle, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.75f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ListRow(a: HomeAction, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center) { Icon(a.icon, contentDescription = null, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(a.title, fontWeight = FontWeight.Bold)
            Text(a.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (a.warn) Box(Modifier.padding(end = 8.dp).size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Foto grande del carosello, con soggetto e stato di pubblicazione. */
@Composable
private fun PhotoCard(uri: Uri, subject: String?, published: Pair<Boolean, Boolean>?, onClick: () -> Unit) {
    Box(Modifier.size(width = 168.dp, height = 224.dp).clip(RoundedCornerShape(18.dp))) {
        Thumb(uri, null, onClick)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Pista.Navy.copy(alpha = 0.9f))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            if (!subject.isNullOrBlank()) Text(subject, color = Color.White, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull("SITO".takeIf { published?.first == true }, "DRIVE".takeIf { published?.second == true })
                    .joinToString(" · ").ifEmpty { "TOCCA PER INVIARE" },
                color = if (published?.first == true || published?.second == true) Pista.Live else Pista.Mute,
                fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp
            )
        }
    }
}

/** Tutte le copie recenti in griglia: tocca per taggare e inviare. */
@Composable
internal fun ShareTab(vm: MainViewModel, ui: UiState) {
    var sharing by remember { mutableStateOf<Uri?>(null) }
    sharing?.let { uri -> ShareDialog(vm, ui, uri, ui.tags[uri.toString()]) { sharing = null } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section("Le tue foto", "Tocca una foto per taggarla, inviarla su WhatsApp, pubblicarla sul sito o su Aruba Drive.") {
            if (ui.recentOutputs.isEmpty()) {
                Text("Non ci sono ancora foto con il logo.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ui.recentOutputs.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { uri ->
                        Column(Modifier.weight(1f)) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                                Thumb(uri, null) { sharing = uri }
                            }
                            Text(ui.tags[uri.toString()]?.first?.takeIf { it.isNotBlank() }?.let { "@ $it" } ?: " ",
                                style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CheckItem(label: String, ok: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cs.surfaceContainerLow)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(if (ok) Icons.Default.CheckCircle else Icons.Default.Warning, contentDescription = null,
            tint = if (ok) cs.tertiary else cs.error, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = cs.onSurfaceVariant)
    }
}

/** Ingresso all'area Figurine: metà rosso Paolo Sasso, metà blu Exprivia, con i due stemmi. */
@Composable
private fun FigurineBanner(onClick: () -> Unit) {
    val ctx = LocalContext.current
    val logos = remember {
        FigurinaClub.entries.map { c -> runCatching { ctx.assets.open(c.logoAsset).use { BitmapFactory.decodeStream(it) }.asImageBitmap() }.getOrNull() }
    }
    Box(
        Modifier.fillMaxWidth().height(116.dp).clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick)
            .drawBehind {
                drawRect(Color(FigurinaClub.PAOLO_SASSO.color))
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(size.width * 0.62f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(size.width * 0.48f, size.height); close()
                }
                drawPath(p, Color(FigurinaClub.EXPRIVIA.color))
            }
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Column(Modifier.align(Alignment.CenterStart)) {
            Text("FIGURINE", color = Color.White, fontWeight = FontWeight.Black, fontSize = 30.sp, letterSpacing = 1.sp)
            Text("Atleta · gara · tempo · data", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
        }
        Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            logos.forEach { b -> if (b != null) Image(b, null, modifier = Modifier.height(64.dp)) }
        }
    }
}

@Composable
internal fun MoreTab(ui: UiState, perm: Int, onNewPhotos: () -> Unit, onFigurine: () -> Unit = {}, navigate: (Tab) -> Unit) {
    val ctx = LocalContext.current
    val batteryOk = remember(perm) { SystemHelpers.ignoringBatteryOptimizations(ctx) }
    var tidy by remember { mutableStateOf(false) }
    if (tidy) TidyDialog(onDone = { msg ->
        tidy = false
        android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
    }, onDismiss = { tidy = false })
    val groups = listOf(
        "Foto" to listOf(
            HomeAction(null, "Elabora", "Seleziona foto, modifica, tagga e salva", Icons.Rounded.AddPhotoAlternate, onClick = onNewPhotos),
            HomeAction(null, "Figurine", "Paolo Sasso · Exprivia DAI Optical", Icons.Rounded.Style, onClick = onFigurine),
            HomeAction(Tab.BATCH, "Elabora album interi", "Logo su tutte le foto di un album", Icons.Rounded.Collections),
            HomeAction(null, "Riordina la galleria", "Originali separati, doppioni nel cestino", Icons.Rounded.CleaningServices) { tidy = true },
            HomeAction(Tab.HISTORY, "Storico", "${ui.processedCount} foto elaborate", Icons.Rounded.History),
            HomeAction(null, "Apri la Galleria del telefono", "Elaborate in Pictures › DCD Watermark", Icons.Rounded.PhotoLibrary) {
                runCatching {
                    ctx.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            },
        ),
        "Watermark" to listOf(
            HomeAction(Tab.WATERMARK, "Logo e stile", ui.activeLogo?.removeSuffix(".png") ?: "Scegli il logo", Icons.Rounded.Palette,
                warn = ui.logo == null),
            HomeAction(Tab.AUTO, "Automatico", if (ui.monitoring) "Attivo · ${ui.sources.size} album" else "In pausa",
                Icons.Rounded.AutoMode, warn = ui.sources.isEmpty()),
        ),
        "App" to listOf(
            HomeAction(Tab.HYPEROS, "HyperOS", if (batteryOk) "Configurato" else "Da completare", Icons.Rounded.BatteryChargingFull,
                warn = !batteryOk),
            HomeAction(Tab.SETTINGS, "Elenchi tag", "Società, album, atleti, gare", Icons.Rounded.Settings),
            HomeAction(Tab.SETTINGS, "Impostazioni", "Sito, Drive, album, aggiornamenti", Icons.Rounded.Settings),
        ),
    )
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        groups.forEach { (title, actions) ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Kicker(title)
                Column(Modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                    actions.forEachIndexed { i, a ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 68.dp))
                        ListRow(a) { a.onClick?.invoke() ?: a.tab?.let(navigate) }
                    }
                }
            }
        }
        Text("DCD Watermark ${it.dd.watermark.BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
internal fun Thumb(uri: Uri, size: Dp?, onClick: () -> Unit) {
    val ctx = LocalContext.current
    var bmp by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri) {
        bmp = withContext(Dispatchers.IO) {
            runCatching { ctx.contentResolver.loadThumbnail(uri, Size(320, 320), null).asImageBitmap() }.getOrNull()
        }
    }
    Box(
        (if (size != null) Modifier.size(size) else Modifier.fillMaxSize()).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick)
    ) {
        bmp?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

private fun defaultCaption(subject: String) =
    "📷 Daniele de Ceglie" + (subject.trim().takeIf { it.isNotEmpty() }?.let { "\nEcco la tua foto, $it!" } ?: "")

@Composable
private fun ShareDialog(vm: MainViewModel, ui: UiState, uri: Uri, existing: Pair<String, String?>?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var subject by remember { mutableStateOf(existing?.first ?: "") }
    var phone by remember { mutableStateOf(existing?.second ?: "") }
    var customCaption by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var siteMenu by remember { mutableStateOf(false) }
    val whatsapp = remember { WhatsAppShare.isAvailable(ctx) }
    var sendAfterPick by remember { mutableStateOf(false) }
    val send: (String) -> Unit = { number ->
        scope.launch {
            val intent = vm.tagAndShare(uri, subject, number.ifBlank { null }, customCaption ?: defaultCaption(subject))
            runCatching { ctx.startActivity(intent) }.onFailure { vm.toast("Impossibile aprire WhatsApp") }
            onDismiss()
        }
    }
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.data?.let { WhatsAppShare.readPickedPhone(ctx, it) }?.let { c ->
            if (subject.isBlank()) subject = c.name ?: ""
            phone = c.phone ?: ""
            if (sendAfterPick) send(phone)
        }
        sendAfterPick = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tagga, pubblica e invia") },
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
                val pub = ui.published[uri.toString()]
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(
                            enabled = busy == null,
                            onClick = {
                                if (!ui.site.configured) { vm.toast("Collega il sito in Impostazioni"); return@OutlinedButton }
                                vm.loadSiteEvents()
                                siteMenu = true
                            }, modifier = Modifier.fillMaxWidth()
                        ) { Text(if (busy == "sito") "Invio…" else if (pub?.first == true) "Sul sito ✓" else "Sul sito ▾") }
                        DropdownMenu(expanded = siteMenu, onDismissRequest = { siteMenu = false }) {
                            val publish: (String?) -> Unit = { slug ->
                                siteMenu = false
                                busy = "sito"
                                scope.launch {
                                    vm.toast(vm.publishSite(uri, slug, subject, customCaption ?: defaultCaption(subject)))
                                    busy = null
                                }
                            }
                            DropdownMenuItem(text = { Text("Portfolio (pubblico)") }, onClick = { publish(null) })
                            if (ui.siteEvents.isEmpty()) DropdownMenuItem(text = { Text("Carico gli eventi…") }, onClick = {}, enabled = false)
                            ui.siteEvents.forEach { ev ->
                                DropdownMenuItem(
                                    text = { Text("Evento: ${ev.title}" + if (ev.date.isNotBlank()) " · ${ev.date}" else "") },
                                    onClick = { publish(ev.slug) })
                            }
                        }
                    }
                    OutlinedButton(
                        enabled = busy == null,
                        onClick = {
                            if (!ui.drive.configured) { vm.toast("Configura Aruba Drive in Impostazioni"); return@OutlinedButton }
                            busy = "drive"
                            scope.launch { vm.toast(vm.saveToDrive(uri)); busy = null }
                        }, modifier = Modifier.weight(1f)
                    ) { Text(if (busy == "drive") "Invio…" else if (pub?.second == true) "Drive ✓" else "Su Drive") }
                }
                Text(
                    if (!whatsapp) "WhatsApp non trovato: si aprirà la condivisione di sistema."
                    else if (PhoneNumbers.forWhatsApp(phone) != null) "Si aprirà direttamente la chat di questo numero."
                    else "Tocca Invia su WhatsApp: si apre la rubrica per scegliere il destinatario.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (whatsapp && PhoneNumbers.forWhatsApp(phone) == null) {
                    sendAfterPick = true
                    runCatching { contactPicker.launch(WhatsAppShare.contactPickerIntent()) }.onFailure { send(phone) }
                } else send(phone)
            }) { Text(if (whatsapp) "Invia su WhatsApp" else "Condividi") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Chiudi") } }
    )
}

@Composable
private fun PulseDot(active: Boolean) {
    val color = if (active) Color(0xFF7BD88F) else BrandAmber
    val t = rememberInfiniteTransition(label = "pulse")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "p")
    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
        if (active) Box(
            Modifier.size(22.dp).graphicsLayer { scaleX = 0.4f + p * 0.6f; scaleY = scaleX; alpha = 1f - p }
                .clip(CircleShape).background(color)
        )
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
    }
}
