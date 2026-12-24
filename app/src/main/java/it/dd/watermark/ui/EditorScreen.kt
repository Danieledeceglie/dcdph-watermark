package it.dd.watermark.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.dd.watermark.core.AutoEnhance
import it.dd.watermark.core.CropAspect
import it.dd.watermark.core.EditGeometry
import it.dd.watermark.core.EditRenderer
import it.dd.watermark.core.Look
import it.dd.watermark.core.PhotoEdit
import it.dd.watermark.core.PhotoTags
import it.dd.watermark.core.WatermarkConfig
import it.dd.watermark.core.WatermarkRenderer
import it.dd.watermark.core.FigurinaSpec
import it.dd.watermark.core.FigurinaRenderer
import it.dd.watermark.core.FigurinaClub
import androidx.exifinterface.media.ExifInterface
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import it.dd.watermark.core.TextStamp
import it.dd.watermark.core.TextStampRenderer
import it.dd.watermark.core.Athlete
import it.dd.watermark.core.Meet
import it.dd.watermark.core.TagLists
import it.dd.watermark.core.Anchor
import it.dd.watermark.core.LogoColor
import it.dd.watermark.core.Placement
import it.dd.watermark.share.WhatsAppShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class Tool(val label: String, val icon: ImageVector) {
    AUTO("Auto", Icons.Rounded.AutoAwesome),
    CROP("Taglia", Icons.Rounded.Crop),
    ADJUST("Regola", Icons.Rounded.Tune),
    SIZE("Misura", Icons.Rounded.PhotoSizeSelectLarge),
    TAG("Tag", Icons.AutoMirrored.Rounded.Label),
    LOGO("Logo", Icons.Rounded.WaterDrop),
    CARD("Figurina", Icons.Rounded.Style),
}

/** Cursori della scheda Regola, come in Google Foto. */
private enum class Adj(val label: String, val min: Float, val get: (PhotoEdit) -> Float, val set: (PhotoEdit, Float) -> PhotoEdit) {
    EXPOSURE("Luminosità", -1f, { it.exposure }, { e, v -> e.copy(exposure = v) }),
    CONTRAST("Contrasto", -1f, { it.contrast }, { e, v -> e.copy(contrast = v) }),
    HIGHLIGHTS("Alte luci", -1f, { it.highlights }, { e, v -> e.copy(highlights = v) }),
    SHADOWS("Ombre", -1f, { it.shadows }, { e, v -> e.copy(shadows = v) }),
    WHITES("Bianchi", -1f, { it.whites }, { e, v -> e.copy(whites = v) }),
    BLACKS("Neri", -1f, { it.blacks }, { e, v -> e.copy(blacks = v) }),
    SATURATION("Saturazione", -1f, { it.saturation }, { e, v -> e.copy(saturation = v) }),
    WARMTH("Calore", -1f, { it.warmth }, { e, v -> e.copy(warmth = v) }),
    TINT("Tinta", -1f, { it.tint }, { e, v -> e.copy(tint = v) }),
    SHARPEN("Nitidezza", 0f, { it.sharpen }, { e, v -> e.copy(sharpen = v) }),
    CLARITY("Definizione", -1f, { it.clarity }, { e, v -> e.copy(clarity = v) }),
    VIGNETTE("Vignettatura", 0f, { it.vignette }, { e, v -> e.copy(vignette = v) }),
}

private val SIZES = listOf(0 to "Originale", 4096 to "4096 px", 2560 to "2560 px", 2048 to "2048 px", 1600 to "1600 px", 1080 to "1080 px")

private const val PREVIEW_SIDE = 1200

/** Sezione ELABORA a tutto schermo: una foto alla volta, poi la successiva. */
@Composable
internal fun EditorScreen(
    vm: MainViewModel,
    ui: UiState,
    s: EditorSession,
    onMore: () -> Unit,
    onGallery: () -> Unit,
) {
    BackHandler {
        if (s.step == EditorStep.DONE) vm.closeEditor()
        else if (s.index > 0) vm.editorSelect(s.index - 1) else vm.closeEditor()
    }
    Box(Modifier.fillMaxSize().background(Pista.Deep).statusBarsPadding().navigationBarsPadding().imePadding()) {
        when (s.step) {
            EditorStep.EDIT -> EditStep(vm, ui, s)
            EditorStep.DONE -> DoneStep(vm, s, onMore, onGallery)
        }
    }
}

// ------------------------------------------------------------------ Foto per foto

@Composable
private fun EditStep(vm: MainViewModel, ui: UiState, s: EditorSession) {
    val ctx = LocalContext.current
    var tool by remember { mutableStateOf(if (s.figurine) Tool.CARD else Tool.AUTO) }
    var showOriginal by remember { mutableStateOf(false) }
    val item = s.current
    val edit = item.edit
    var base by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
    var orig by remember(item.uri) { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(item.uri) {
        showOriginal = false
        withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, item.uri)) { d, info, _ ->
                    orig = IntSize(info.size.width, info.size.height)
                    val sc = max(info.size.width, info.size.height) / PREVIEW_SIDE.toFloat()
                    if (sc > 1f) d.setTargetSize((info.size.width / sc).roundToInt(), (info.size.height / sc).roundToInt())
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.getOrNull()
        }?.let { base = it }
    }
    val logoThumb = item.logo?.let { n -> ui.logos.firstOrNull { it.name == n }?.thumb }

    Column(Modifier.fillMaxSize()) {
        // Barra in alto
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::closeEditor) { Icon(Icons.Rounded.Close, contentDescription = "Chiudi", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(if (s.figurine) "FIGURINE" else "ELABORA", color = Color.White, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Text("Foto ${s.index + 1} di ${s.items.size}", color = Pista.Mute, fontSize = 12.sp)
            }
            IconButton(onClick = { showOriginal = !showOriginal }) {
                Icon(if (showOriginal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = "Originale", tint = if (showOriginal) Pista.Red else Color.White)
            }
            Button(
                onClick = vm::saveAndNext, shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
                Text(if (s.isLast) "SALVA" else "SUCCESSIVA", fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                Spacer(Modifier.width(4.dp))
                Icon(if (s.isLast) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
            }
        }
        // Anteprima: tocca per vedere l'originale
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp)
                .pointerInput(Unit) { detectTapGestures(onTap = { showOriginal = !showOriginal }) },
            contentAlignment = Alignment.Center,
        ) {
            val b = base
            when {
                b == null -> CircularProgressIndicator(color = Pista.Red)
                showOriginal -> Image(b.asImageBitmap(), contentDescription = "Originale", contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize())
                else -> PreviewCanvas(b, edit, cropMode = tool == Tool.CROP, logo = logoThumb, cfg = item.cfg, text = item.text,
                    figurina = item.figurinaSpec(), panZoom = item.figurina, onEdit = vm::updateEdit)
            }
            Text(
                if (showOriginal) "ORIGINALE · tocca per tornare" else "Tocca la foto per vedere l'originale",
                color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp).clip(CircleShape)
                    .background((if (showOriginal) Pista.Red else Color.Black).copy(alpha = 0.6f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        // Striscia delle foto
        if (s.items.size > 1) LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(s.items, key = { _, it -> it.uri.toString() }) { i, it ->
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(10.dp))
                        .border(BorderStroke(if (i == s.index) 3.dp else 0.dp, Pista.Red), RoundedCornerShape(10.dp))
                ) {
                    Thumb(it.uri, 52.dp) { vm.editorSelect(i) }
                    StateBadge(it.state, Modifier.align(Alignment.BottomEnd).padding(3.dp))
                }
            }
        }
        // Pannello dello strumento
        Column(
            Modifier.fillMaxWidth().background(Pista.Navy).heightIn(max = 300.dp).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (tool) {
                Tool.AUTO -> AutoPanel(edit, base, vm::updateEdit)
                Tool.CROP -> CropPanel(edit, vm::updateEdit)
                Tool.ADJUST -> AdjustPanel(edit, vm::updateEdit)
                Tool.SIZE -> SizePanel(edit, orig, vm::updateEdit)
                Tool.TAG -> TagPanel(vm, ui, item.tags)
                Tool.LOGO -> LogoPanel(vm, ui, item, s.items.size > 1)
                Tool.CARD -> FigurinaPanel(vm, ui, item, edit, s.items.size > 1)
            }
            if (s.items.size > 1 && (tool == Tool.AUTO || tool == Tool.ADJUST)) {
                TextButton(onClick = vm::applyLookToAll, contentPadding = PaddingValues(0.dp)) {
                    Text("Applica questa luce a tutte le foto", color = Pista.RedSoft, fontWeight = FontWeight.Bold)
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(Pista.Navy).padding(bottom = 6.dp)) {
            Tool.entries.forEach { t ->
                val on = t == tool
                Column(
                    Modifier.weight(1f).clickable { tool = t; showOriginal = false }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(t.icon, null, tint = if (on) Pista.Red else Pista.Mute)
                    Text(t.label.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp,
                        color = if (on) Color.White else Pista.Mute, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun StateBadge(state: ItemState, modifier: Modifier) {
    when (state) {
        ItemState.SALVATA -> Icon(Icons.Rounded.CheckCircle, null, tint = Pista.Live,
            modifier = modifier.size(16.dp).clip(CircleShape).background(Color.White))
        ItemState.IN_SALVATAGGIO -> CircularProgressIndicator(modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
        ItemState.ERRORE -> Icon(Icons.Rounded.ErrorOutline, null, tint = Pista.Red,
            modifier = modifier.size(16.dp).clip(CircleShape).background(Color.White))
        ItemState.DA_FARE -> Unit
    }
}

/**
 * Anteprima: in modalità ritaglio la foto intera con il riquadro (trascina per spostare, pizzica per ingrandire);
 * altrimenti il risultato finale con il logo.
 */
@Composable
private fun PreviewCanvas(
    base: Bitmap,
    edit: PhotoEdit,
    cropMode: Boolean,
    logo: ImageBitmap?,
    cfg: WatermarkConfig,
    text: TextStamp,
    figurina: FigurinaSpec,
    panZoom: Boolean = false,
    onEdit: (PhotoEdit) -> Unit,
) {
    val ctx = LocalContext.current
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    // Spostamento/zoom "provvisori" mentre le dita si muovono: la foto vera si ridisegna appena possibile.
    var gScale by remember { mutableStateOf(1f) }
    var gOff by remember { mutableStateOf(Offset.Zero) }
    val renderKey = if (cropMode) edit.copy(cx = 0.5f, cy = 0.5f, zoom = 1f, aspect = CropAspect.ORIGINAL, maxSide = 0) else edit.copy(maxSide = 0)
    LaunchedEffect(base, renderKey, cropMode, logo, cfg, text, figurina) {
        delay(40)
        shown = withContext(Dispatchers.Default) {
            val r = EditRenderer.render(base, renderKey, crop = !cropMode, maxSideOverride = 0)
            if (!cropMode && figurina.enabled) FigurinaRenderer.draw(r, figurina, FigurinaRenderer.assets(ctx))
            if (!cropMode && logo != null) WatermarkRenderer.draw(r, logo.asAndroidBitmap(), cfg, 7L)
            if (!cropMode) TextStampRenderer.draw(r, text)
            r.asImageBitmap()
        }
        gScale = 1f; gOff = Offset.Zero
    }
    val img = shown ?: return
    val current by rememberUpdatedState(edit)
    Canvas(
        Modifier.fillMaxSize().pointerInput(cropMode, panZoom, img.width, img.height) {
            if (!cropMode && panZoom) {
                // Figurina: pizzica per ingrandire, trascina per centrare la foto nella cornice.
                detectTransformGestures { _, pan, zoom, _ ->
                    val e = current
                    val (rw, rh) = EditGeometry.rotatedSize(base.width, base.height, e.turns)
                    val c = EditGeometry.crop(rw, rh, e)
                    val fit = min(size.width / img.width.toFloat(), size.height / img.height.toFloat())
                    val nz = (e.zoom * zoom).coerceIn(1f, 5f)
                    onEdit(e.copy(
                        zoom = nz,
                        cx = (e.cx - pan.x / (img.width * fit) * c.width / rw).coerceIn(0f, 1f),
                        cy = (e.cy - pan.y / (img.height * fit) * c.height / rh).coerceIn(0f, 1f),
                    ))
                    gScale *= nz / e.zoom
                    gOff += pan
                }
                return@pointerInput
            }
            if (!cropMode) return@pointerInput
            detectTransformGestures { _, pan, zoom, _ ->
                val fit = min(size.width / img.width.toFloat(), size.height / img.height.toFloat())
                val e = current
                onEdit(e.copy(
                    cx = (e.cx + pan.x / (img.width * fit)).coerceIn(0f, 1f),
                    cy = (e.cy + pan.y / (img.height * fit)).coerceIn(0f, 1f),
                    zoom = (e.zoom * zoom).coerceIn(1f, 5f),
                ))
            }
        }
    ) {
        val fit = min(size.width / img.width, size.height / img.height)
        val dw = img.width * fit
        val dh = img.height * fit
        val ox = (size.width - dw) / 2
        val oy = (size.height - dh) / 2
        clipRect(ox, oy, ox + dw, oy + dh) {
            withTransform({
                translate(gOff.x, gOff.y)
                scale(gScale, gScale, Offset(ox + dw / 2, oy + dh / 2))
            }) {
                drawImage(img, dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                    dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)), filterQuality = FilterQuality.Medium)
            }
        }
        if (cropMode) {
            val c = EditGeometry.crop(img.width, img.height, edit)
            val l = ox + c.left * fit
            val t = oy + c.top * fit
            val w = c.width * fit
            val h = c.height * fit
            val dim = Color.Black.copy(alpha = 0.6f)
            drawRect(dim, Offset(ox, oy), Size(dw, t - oy))
            drawRect(dim, Offset(ox, t + h), Size(dw, oy + dh - t - h))
            drawRect(dim, Offset(ox, t), Size(l - ox, h))
            drawRect(dim, Offset(l + w, t), Size(ox + dw - l - w, h))
            for (k in 1..2) {
                drawLine(Color.White.copy(alpha = 0.45f), Offset(l + w * k / 3, t), Offset(l + w * k / 3, t + h), 1.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.45f), Offset(l, t + h * k / 3), Offset(l + w, t + h * k / 3), 1.dp.toPx())
            }
            drawRect(Color.White, Offset(l, t), Size(w, h), style = Stroke(2.dp.toPx()))
            val k = 18.dp.toPx()
            val sw = 4.dp.toPx()
            listOf(Offset(l, t) to Offset(1f, 1f), Offset(l + w, t) to Offset(-1f, 1f),
                Offset(l, t + h) to Offset(1f, -1f), Offset(l + w, t + h) to Offset(-1f, -1f)).forEach { (p, d) ->
                drawLine(Pista.Red, p, Offset(p.x + d.x * k, p.y), sw)
                drawLine(Pista.Red, p, Offset(p.x, p.y + d.y * k), sw)
            }
        }
    }
}

@Composable
private fun ChipsRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun PistaChip(label: String, selected: Boolean, dot: Boolean = false, onClick: () -> Unit) = FilterChip(
    selected = selected, onClick = onClick,
    label = { Text(if (dot) "$label •" else label, fontWeight = FontWeight.Bold) },
    colors = FilterChipDefaults.filterChipColors(
        containerColor = Pista.Card, labelColor = if (dot) Color.White else Pista.Mute,
        selectedContainerColor = Pista.Red, selectedLabelColor = Color.White,
    ),
    border = null,
)

@Composable
private fun AutoPanel(e: PhotoEdit, base: Bitmap?, onEdit: (PhotoEdit) -> Unit) {
    // Foto WOW: nitidezza pulita, profondità, luce e colori; volti e forme restano identici.
    Button(
        onClick = { onEdit(if (e.wow > 0f) e.copy(wow = 0f, hd = 0f) else e.copy(wow = 1f, hd = 1f)) },
        modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (e.wow > 0f) Pista.Live else Pista.Red, contentColor = Color.White),
    ) {
        Icon(Icons.Rounded.AutoAwesome, null)
        Spacer(Modifier.width(8.dp))
        Text(if (e.wow > 0f) "FOTO WOW ATTIVA ✓" else "FOTO WOW", fontWeight = FontWeight.Black, letterSpacing = 1.sp, fontSize = 16.sp)
    }
    if (e.wow > 0f) ChipsRow {
        listOf("Naturale" to 0.55f, "Wow" to 1f).forEach { (label, v) -> PistaChip(label, abs(e.wow - v) < 0.01f) { onEdit(e.copy(wow = v, hd = if (v < 1f) 0.6f else 1f)) } }
    }
    Text("Linee HD, più profondità, ombre e luci bilanciate, colori vivi. Volti e forme restano identici.",
        color = Pista.Mute, fontSize = 12.sp)
    Text("ALTRO", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 1.sp)
    OutlinedButton(
        enabled = base != null,
        onClick = {
            val b = base ?: return@OutlinedButton
            val small = Bitmap.createScaledBitmap(b, 256, (256f * b.height / b.width).roundToInt().coerceAtLeast(1), true)
            val px = IntArray(small.width * small.height)
            small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
            onEdit(AutoEnhance.suggest(px, e))
        },
        modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (e.look == "AUTO") Pista.Live else Pista.Red, contentColor = Color.White),
    ) {
        Icon(Icons.Rounded.AutoAwesome, null)
        Spacer(Modifier.width(8.dp))
        Text(if (e.look == "AUTO") "MIGLIORATA ✓" else "MIGLIORA AUTOMATICAMENTE", fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
    }
    Text("Luce, colori e nitidezza calcolati sulla foto. Poi puoi ritoccare in Regola.", color = Pista.Mute, fontSize = 12.sp)
    // Nitidezza rapida: dettagli fini (nitidezza) + un po' di contrasto locale (definizione).
    Text("LINEE HD", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 1.sp)
    Text("Recupera la nitidezza persa per la leggera sfocatura dell'obiettivo: linee definite, senza inventare nulla.",
        color = Pista.Mute, fontSize = 12.sp)
    ChipsRow {
        listOf("No" to 0f, "Leggero" to 0.6f, "HD" to 1f, "Massimo" to 1.4f).forEach { (label, v) ->
            PistaChip(label, abs(e.hd - v) < 0.01f) { onEdit(e.copy(hd = v)) }
        }
    }
    Text("FOTO NITIDA", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 1.sp)
    Text("Contorni più netti senza aumentare la grana.", color = Pista.Mute, fontSize = 12.sp)
    ChipsRow {
        listOf(Triple("No", 0f, 0f), Triple("Leggera", 0.35f, 0.05f), Triple("Media", 0.65f, 0.1f), Triple("Forte", 1f, 0.15f))
            .forEach { (label, sh, cl) ->
                PistaChip(label, abs(e.sharpen - sh) < 0.01f) { onEdit(e.copy(sharpen = sh, clarity = if (sh == 0f) 0f else maxOf(e.clarity, cl))) }
            }
    }
    Text("STILI", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 1.sp)
    ChipsRow {
        Look.entries.forEach { l ->
            PistaChip(l.label, e.look == l.name || (l == Look.NONE && e.look.isEmpty() && !e.hasPixelWork)) { onEdit(l.apply(e)) }
        }
    }
}

@Composable
private fun CropPanel(e: PhotoEdit, onEdit: (PhotoEdit) -> Unit) {
    ChipsRow {
        CropAspect.entries.forEach { a ->
            PistaChip(a.label, e.aspect == a) { onEdit(e.copy(aspect = a, zoom = 1f, cx = 0.5f, cy = 0.5f)) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallTool("Sinistra", Icons.AutoMirrored.Rounded.RotateLeft) { onEdit(e.copy(quarterTurns = e.turns + 3, cx = 0.5f, cy = 0.5f)) }
        SmallTool("Destra", Icons.AutoMirrored.Rounded.RotateRight) { onEdit(e.copy(quarterTurns = e.turns + 1, cx = 0.5f, cy = 0.5f)) }
        SmallTool(if (e.flip) "Specchiata" else "Specchia", Icons.Rounded.Flip) { onEdit(e.copy(flip = !e.flip)) }
    }
    ValueSlider("Raddrizza", e.straighten / 15f, min = -1f, suffix = { "${"%.1f".format(it * 15f)}°" }) { onEdit(e.copy(straighten = it * 15f)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Trascina il riquadro per spostarlo, pizzica per ingrandire", color = Pista.Mute, fontSize = 12.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = { onEdit(e.copy(aspect = CropAspect.ORIGINAL, zoom = 1f, cx = 0.5f, cy = 0.5f, straighten = 0f, quarterTurns = 0, flip = false)) }) {
            Text("Ripristina", color = Color.White)
        }
    }
}

@Composable
private fun RowScope.SmallTool(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Pista.Card).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AdjustPanel(e: PhotoEdit, onEdit: (PhotoEdit) -> Unit) {
    var sel by remember { mutableStateOf(Adj.EXPOSURE) }
    ChipsRow { Adj.entries.forEach { a -> PistaChip(a.label, a == sel, dot = a.get(e) != 0f) { sel = a } } }
    ValueSlider(sel.label, sel.get(e), min = sel.min) { onEdit(sel.set(e, it).copy(look = "")) }
    if (e.hasPixelWork) TextButton(onClick = { onEdit(e.resetLight()) }, contentPadding = PaddingValues(0.dp)) {
        Text("Azzera tutte le regolazioni", color = Color.White)
    }
}

@Composable
private fun ValueSlider(
    label: String,
    value: Float,
    min: Float,
    suffix: (Float) -> String = { v -> (v * 100).roundToInt().let { if (it > 0) "+$it" else "$it" } },
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(92.dp))
        Slider(
            value = value, onValueChange = { onChange(if (abs(it) < 0.03f) 0f else it) }, valueRange = min..1f,
            modifier = Modifier.weight(1f).height(36.dp),
            colors = SliderDefaults.colors(thumbColor = Pista.Red, activeTrackColor = Pista.Red, inactiveTrackColor = Pista.Card),
        )
        Text(suffix(value), color = Pista.Mute, fontSize = 12.sp, modifier = Modifier.width(44.dp))
    }
}

@Composable
private fun SizePanel(e: PhotoEdit, orig: IntSize, onEdit: (PhotoEdit) -> Unit) {
    ChipsRow { SIZES.forEach { (px, label) -> PistaChip(label, e.maxSide == px) { onEdit(e.copy(maxSide = px)) } } }
    val outText = if (orig.width > 0) {
        val (w, h) = EditGeometry.outputSize(orig.width, orig.height, e)
        "Questa foto: ${w}×${h} px · ${"%.1f".format(w * h / 1_000_000f)} MP"
    } else ""
    Text("Lato lungo massimo, vale per tutte le foto. $outText", color = Pista.Mute, fontSize = 12.sp)
}

// ------------------------------------------------------------------ Tag con menu a tendina

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Pista.Red,
    unfocusedBorderColor = Pista.Card, focusedLabelColor = Pista.Red, unfocusedLabelColor = Pista.Mute, cursorColor = Pista.Red,
    focusedTrailingIconColor = Color.White, unfocusedTrailingIconColor = Pista.Mute,
)

/** Voce di un menu a tendina: testo mostrato, valore, eliminabile dall'elenco. */
private data class Option(val label: String, val value: String, val removable: Boolean = true)

/**
 * Campo con menu a tendina: mostra l'elenco (filtrato mentre scrivi), permette di aggiungere
 * la voce scritta all'elenco e di toglierne una con la ×.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DropdownField(
    label: String,
    value: String,
    options: List<Option>,
    onValue: (String) -> Unit,
    onPick: (Option) -> Unit = { onValue(it.value) },
    onAdd: ((String) -> Unit)?,
    onRemove: ((Option) -> Unit)?,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    var open by remember { mutableStateOf(false) }
    val q = value.trim()
    val shown = options.filter { q.isEmpty() || it.label.contains(q, true) }.take(30)
    val canAdd = onAdd != null && q.isNotEmpty() && options.none { it.value.equals(q, true) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
        OutlinedTextField(
            value, { onValue(it); open = true }, label = { Text(label) }, singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = KeyboardCapitalization.Words),
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
        )
        if (shown.isNotEmpty() || canAdd) ExposedDropdownMenu(
            expanded = open, onDismissRequest = { open = false },
            modifier = Modifier.heightIn(max = 280.dp), containerColor = Pista.CardHigh,
        ) {
            if (canAdd) DropdownMenuItem(
                text = { Text("+ Aggiungi «$q» all'elenco", color = Pista.RedSoft, fontWeight = FontWeight.Bold) },
                onClick = { onAdd?.invoke(q); open = false },
            )
            shown.forEach { o ->
                DropdownMenuItem(
                    text = { Text(o.label, color = Color.White) },
                    onClick = { onPick(o); open = false },
                    trailingIcon = if (onRemove != null && o.removable) ({
                        IconButton(onClick = { onRemove(o) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Togli dall'elenco", tint = Pista.Mute, modifier = Modifier.size(16.dp))
                        }
                    }) else null,
                )
            }
        }
    }
}

/** Scelta dell'evento (data · nome · luogo) con creazione al volo. */
@Composable
private fun EventField(vm: MainViewModel, lists: TagLists, t: PhotoTags, onMeet: (Meet?) -> Unit) {
    var creating by remember { mutableStateOf<String?>(null) }
    val current = lists.meet(t.event)
    var text by remember(current?.label) { mutableStateOf(current?.label ?: "") }
    DropdownField("Evento (data · nome · luogo)", text, lists.meetsByDate.map { Option(it.label, it.id) },
        onValue = { typed -> text = typed; if (typed.isBlank() && current != null) onMeet(null) },
        onPick = { o -> onMeet(lists.meet(o.value)) },
        onAdd = { v -> creating = v },
        onRemove = { o -> vm.updateTagLists { it.withoutMeet(o.value) } })
    creating?.let { start ->
        MeetDialog(Meet(start, java.time.LocalDate.now().toString()), onDismiss = { creating = null }) { m ->
            vm.updateTagLists { it.withMeet(m) }
            creating = null
            onMeet(Meet(m.name.trim(), m.date.trim(), m.place.trim()))
        }
    }
}

@Composable
internal fun MeetDialog(start: Meet, title: String = "Nuovo evento", onDismiss: () -> Unit, onSave: (Meet) -> Unit) {
    var name by remember { mutableStateOf(start.name) }
    var date by remember { mutableStateOf(start.date) }
    var place by remember { mutableStateOf(start.place) }
    val dateOk = Regex("""\d{4}-\d{2}-\d{2}""").matches(date.trim())
    androidx.compose.material3.AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Nome evento") },
                    placeholder = { Text("es. Campionati regionali") })
                OutlinedTextField(date, { date = it }, singleLine = true, label = { Text("Data (AAAA-MM-GG)") },
                    isError = date.isNotBlank() && !dateOk)
                OutlinedTextField(place, { place = it }, singleLine = true, label = { Text("Luogo") },
                    placeholder = { Text("es. Bari, Stadio della Vittoria") })
            }
        },
        confirmButton = { Button(onClick = { onSave(Meet(name, date, place)) }, enabled = name.isNotBlank() && dateOk) { Text("Salva") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } })
}

/** Atleta scelto: pettorale e gara vengono dall'iscrizione all'evento, se c'è. */
private fun withAthlete(lists: TagLists, t: PhotoTags, name: String): PhotoTags {
    val a = lists.athletes.firstOrNull { it.name.equals(name, true) }
    val e = if (t.event.isNotBlank()) lists.entry(t.event, name) else null
    return t.copy(athlete = name,
        bib = e?.bib?.ifBlank { null } ?: if (t.event.isBlank()) a?.bib?.ifBlank { t.bib } ?: t.bib else "",
        race = e?.race?.ifBlank { null } ?: t.race,
        team = a?.team?.ifBlank { t.team } ?: t.team)
}

/** Atleti dell'evento per primi (con pettorale e gara), poi quelli della società, poi gli altri. */
private fun athleteOptions(lists: TagLists, t: PhotoTags): List<Option> {
    val entries = if (t.event.isNotBlank()) lists.entriesFor(t.event) else emptyList()
    val inMeet = entries.map { e ->
        Option(listOfNotNull(e.athlete, e.bib.takeIf { it.isNotBlank() }?.let { "#$it" }, e.race.takeIf { it.isNotBlank() }).joinToString(" · "), e.athlete)
    }
    val others = lists.athletes.filter { a -> entries.none { it.athlete.equals(a.name, true) } }
        .sortedBy { if (t.team.isNotBlank() && it.team.equals(t.team, true)) 0 else 1 }
        .map { Option(if (t.event.isNotBlank()) listOfNotNull(it.name, it.team.takeIf { s -> s.isNotBlank() }).joinToString(" · ") else it.label, it.name) }
    return inMeet + others
}

@Composable
private fun TagPanel(vm: MainViewModel, ui: UiState, t: PhotoTags) {
    val lists = ui.tagLists
    EventField(vm, lists, t) { m ->
        vm.updateTags(if (m == null) t.copy(event = "") else {
            val base = t.copy(event = m.id, album = m.name)
            if (base.athlete.isNotBlank()) withAthlete(lists, base, base.athlete) else base
        })
    }
    val phoneAlbums = ui.albums.map { it.album.name }
    val albumOptions = (lists.albums.map { Option(it, it) } +
        (listOf(ui.outputAlbum) + phoneAlbums).filter { a -> lists.albums.none { it.equals(a, true) } }.distinct().map { Option(it, it, removable = false) })
    DropdownField("Album", t.album, albumOptions, onValue = { vm.updateTags(t.copy(album = it)) },
        onAdd = { v -> vm.updateTagLists { it.withAlbum(v) }; vm.updateTags(t.copy(album = v)) },
        onRemove = { o -> vm.updateTagLists { it.withoutAlbum(o.value) } })
    DropdownField("Società", t.team, lists.teams.map { Option(it, it) }, onValue = { vm.updateTags(t.copy(team = it)) },
        onAdd = { v -> vm.updateTagLists { it.withTeam(v) }; vm.updateTags(t.copy(team = v)) },
        onRemove = { o -> vm.updateTagLists { it.withoutTeam(o.value) } })
    DropdownField("Atleta", t.athlete, athleteOptions(lists, t),
        onValue = { vm.updateTags(t.copy(athlete = it)) },
        onPick = { o -> vm.updateTags(withAthlete(lists, t, o.value)) },
        onAdd = { v -> vm.updateTagLists { it.withAthlete(Athlete(v, if (t.event.isBlank()) t.bib else "", t.team)) }; vm.updateTags(t.copy(athlete = v)) },
        onRemove = { o -> vm.updateTagLists { it.withoutAthlete(o.value) } })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            t.bib, { b ->
                // Se il pettorale è di un atleta in elenco, compila nome e società.
                val a = lists.athleteByBib(b, t.event)
                vm.updateTags(if (a != null && t.athlete.isBlank()) withAthlete(lists, t.copy(bib = b), a.name).copy(bib = b) else t.copy(bib = b))
            },
            label = { Text("Pettorale") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = fieldColors(),
            modifier = Modifier.weight(0.4f),
        )
        DropdownField("Gara", t.race, lists.races.map { Option(it, it) }, onValue = { vm.updateTags(t.copy(race = it)) },
            onAdd = { v -> vm.updateTagLists { it.withRace(v) }; vm.updateTags(t.copy(race = v)) },
            onRemove = { o -> vm.updateTagLists { it.withoutRace(o.value) } },
            modifier = Modifier.weight(0.6f))
    }
    Text("Scegli prima l'evento: gli atleti iscritti compaiono per primi e scegliendoli si compilano pettorale e gara di quell'evento. " +
        "Quello che inserisci viene ricordato per l'evento. Gli elenchi si gestiscono in Impostazioni → Elenchi per i tag.",
        color = Pista.Mute, fontSize = 12.sp)
}

// ------------------------------------------------------------------ Logo e testo

@Composable
private fun LogoPanel(vm: MainViewModel, ui: UiState, item: EditItem, many: Boolean) {
    val cfg = item.cfg
    var importing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) { importing = true; vm.importLogo(uri) }
    }
    LaunchedEffect(ui.activeLogo) { if (importing) { vm.setItemLogo(ui.activeLogo); importing = false } }

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LogoTile("Nessuno", item.logo == null, onClick = { vm.setItemLogo(null) }) {
            Icon(Icons.Rounded.Block, null, tint = Pista.Mute, modifier = Modifier.size(30.dp))
        }
        ui.logos.forEach { l ->
            LogoTile(l.name.removeSuffix(".png"), item.logo == l.name, onClick = { vm.setItemLogo(l.name) }) {
                Image(l.thumb, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
            }
        }
        LogoTile("Aggiungi", false, onClick = { picker.launch("image/png") }) {
            Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }
    if (item.logo != null) {
        val pattern = cfg.placement == Placement.PATTERN
        ChipsRow {
            PistaChip("Singolo", !pattern) { vm.setItemCfg(cfg.copy(placement = Placement.SINGLE)) }
            PistaChip("Ripetuto su tutta la foto", pattern) { vm.setItemCfg(cfg.copy(placement = Placement.PATTERN)) }
        }
        val size = if (pattern) cfg.patternSizePercent else cfg.sizePercent
        fun setSize(v: Float) {
            val c = v.coerceIn(WatermarkConfig.MIN_SIZE, if (pattern) 40f else WatermarkConfig.MAX_SIZE)
            vm.setItemCfg(if (pattern) cfg.copy(patternSizePercent = c) else cfg.copy(sizePercent = c))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Grandezza", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(84.dp))
            RoundButton("−") { setSize(size - 2f) }
            Slider(
                value = size, onValueChange = ::setSize,
                valueRange = WatermarkConfig.MIN_SIZE..(if (pattern) 40f else WatermarkConfig.MAX_SIZE),
                modifier = Modifier.weight(1f).height(36.dp),
                colors = SliderDefaults.colors(thumbColor = Pista.Red, activeTrackColor = Pista.Red, inactiveTrackColor = Pista.Card),
            )
            RoundButton("+") { setSize(size + 2f) }
        }
        ValueSlider("Opacità", cfg.opacity, min = 0.1f, suffix = { "${(it * 100).roundToInt()}%" }) { vm.setItemCfg(cfg.copy(opacity = it.coerceAtLeast(0.1f))) }
        if (!pattern) AnchorGrid("Posizione", cfg.anchor) { vm.setItemCfg(cfg.copy(anchor = it)) }
        ChipsRow { LogoColor.entries.forEach { c -> PistaChip(c.label, cfg.color == c) { vm.setItemCfg(cfg.copy(color = c)) } } }
    }

    // Testo sulla foto
    val t = item.text
    Text("TESTO SULLA FOTO", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 1.sp,
        modifier = Modifier.padding(top = 6.dp))
    OutlinedTextField(
        t.text, { vm.setItemText(t.copy(text = it)) }, singleLine = true, colors = fieldColors(),
        placeholder = { Text("es. © Daniele de Ceglie") }, label = { Text("Testo") }, modifier = Modifier.fillMaxWidth(),
        trailingIcon = { if (t.text.isNotEmpty()) IconButton(onClick = { vm.setItemText(t.copy(text = "")) }) { Icon(Icons.Rounded.Close, "Cancella") } },
    )
    val athlete = item.tags.athlete.trim()
    if (athlete.isNotEmpty() || item.tags.race.isNotBlank()) ChipsRow {
        if (athlete.isNotEmpty()) PistaChip("Usa: $athlete", false) { vm.setItemText(t.copy(text = athlete)) }
        val race = item.tags.race.trim()
        if (race.isNotEmpty()) PistaChip("Usa: $race", false) { vm.setItemText(t.copy(text = race)) }
        PistaChip("© Daniele de Ceglie", false) { vm.setItemText(t.copy(text = "© Daniele de Ceglie")) }
    }
    if (!t.isEmpty) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Grandezza", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(84.dp))
            RoundButton("−") { vm.setItemText(t.copy(sizePercent = (t.sizePercent - 0.5f).coerceAtLeast(1.5f))) }
            Slider(
                value = t.sizePercent, onValueChange = { vm.setItemText(t.copy(sizePercent = it)) }, valueRange = 1.5f..12f,
                modifier = Modifier.weight(1f).height(36.dp),
                colors = SliderDefaults.colors(thumbColor = Pista.Red, activeTrackColor = Pista.Red, inactiveTrackColor = Pista.Card),
            )
            RoundButton("+") { vm.setItemText(t.copy(sizePercent = (t.sizePercent + 0.5f).coerceAtMost(12f))) }
        }
        AnchorGrid("Posizione testo", t.anchor) { vm.setItemText(t.copy(anchor = it)) }
        ChipsRow { listOf(LogoColor.AUTO, LogoColor.LIGHT, LogoColor.DARK).forEach { c -> PistaChip(c.label, t.color == c) { vm.setItemText(t.copy(color = c)) } } }
    }
    Row {
        if (many) TextButton(onClick = vm::applyLogoToAll, contentPadding = PaddingValues(0.dp), modifier = Modifier.weight(1f)) {
            Text("Applica a tutte le foto", color = Pista.RedSoft, fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = { vm.updateConfig(cfg); vm.toast("Impostazioni del logo salvate come predefinite") }, contentPadding = PaddingValues(0.dp)) {
            Text("Salva come predefinito", color = Color.White)
        }
    }
}

@Composable
private fun RoundButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(Pista.Card).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp) }
}

/** Griglia 3×3 per scegliere la posizione. */
@Composable
private fun AnchorGrid(label: String, selected: Anchor, onSelect: (Anchor) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(120.dp))
        Column(
            Modifier.clip(RoundedCornerShape(10.dp)).background(Pista.Card).padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Anchor.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { a ->
                        Box(
                            Modifier.size(width = 34.dp, height = 24.dp).clip(RoundedCornerShape(6.dp))
                                .background(if (a == selected) Pista.Red else Pista.Navy).clickable { onSelect(a) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LogoTile(label: String, selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(84.dp)) {
        Box(
            Modifier.size(72.dp).clip(RoundedCornerShape(16.dp)).background(Pista.Card)
                .border(BorderStroke(if (selected) 3.dp else 0.dp, Pista.Red), RoundedCornerShape(16.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { content() }
        Text(label, color = if (selected) Color.White else Pista.Mute, fontSize = 11.sp, maxLines = 1, fontWeight = FontWeight.Bold)
    }
}


// ------------------------------------------------------------------ Figurina

@Composable
private fun FigurinaPanel(vm: MainViewModel, ui: UiState, item: EditItem, edit: PhotoEdit, many: Boolean) {
    val ctx = LocalContext.current
    // Data dello scatto (EXIF), per compilare la data della figurina.
    var shotDate by remember(item.uri) { mutableStateOf("") }
    LaunchedEffect(item.uri) {
        shotDate = withContext(Dispatchers.IO) {
            runCatching {
                ctx.contentResolver.openInputStream(item.uri)!!.use { ExifInterface(it) }
                    .getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?.let { d -> "${d.substring(8, 10)}/${d.substring(5, 7)}/${d.substring(0, 4)}" }
            }.getOrNull() ?: java.time.LocalDate.now().let { "%02d/%02d/%d".format(it.dayOfMonth, it.monthValue, it.year) }
        }
        if (item.figurina && item.date.isBlank()) vm.updateItem { it.copy(date = shotDate) }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (item.figurina) Color(item.club.color) else Pista.Card)
            .clickable {
                val on = !item.figurina
                vm.updateItem {
                    it.copy(figurina = on, club = FigurinaClub.guess(it.tags.team) ?: it.club, date = it.date.ifBlank { shotDate },
                        edit = if (on && it.edit.aspect == CropAspect.ORIGINAL) it.edit.copy(aspect = CropAspect.FIGURINA) else it.edit)
                }
            }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("FIGURINA", color = Color.White, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
            Text("Società in alto, atleta, gara, tempo e data in basso", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        }
        Switch(item.figurina, { on ->
            vm.updateItem { it.copy(figurina = on, club = FigurinaClub.guess(it.tags.team) ?: it.club, date = it.date.ifBlank { shotDate },
                edit = if (on && it.edit.aspect == CropAspect.ORIGINAL) it.edit.copy(aspect = CropAspect.FIGURINA) else it.edit) }
        }, colors = SwitchDefaults.colors(checkedTrackColor = Color.White, checkedThumbColor = Color(item.club.color)))
    }
    if (!item.figurina) return
    ChipsRow {
        FigurinaClub.entries.forEach { c -> PistaChip(c.label, item.club == c) { vm.updateItem { it.copy(club = c) } } }
    }
    val t = item.tags
    val lists = ui.tagLists
    EventField(vm, lists, t) { m ->
        vm.updateTags(if (m == null) t.copy(event = "") else {
            val base = t.copy(event = m.id)
            if (base.athlete.isNotBlank()) withAthlete(lists, base, base.athlete) else base
        })
        if (m != null) vm.updateItem { it.copy(date = if (m.date.isNotBlank()) Meet.itDate(m.date) else it.date, place = m.place.ifBlank { it.place }) }
    }
    DropdownField("Atleta", t.athlete, athleteOptions(lists, t),
        onValue = { vm.updateTags(t.copy(athlete = it)) },
        onPick = { o ->
            val a = lists.athletes.firstOrNull { it.name == o.value }
            vm.updateTags(withAthlete(lists, t, o.value))
            FigurinaClub.guess(a?.team ?: "")?.let { c -> vm.updateItem { it.copy(club = c) } }
        },
        onAdd = { v -> vm.updateTagLists { it.withAthlete(Athlete(v, t.bib, t.team)) }; vm.updateTags(t.copy(athlete = v)) },
        onRemove = null)
    DropdownField("Gara", t.race, lists.races.map { Option(it, it) }, onValue = { vm.updateTags(t.copy(race = it)) },
        onAdd = { v -> vm.updateTagLists { it.withRace(v) }; vm.updateTags(t.copy(race = v)) }, onRemove = null)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(item.time, { v -> vm.updateItem { it.copy(time = v) } }, singleLine = true, colors = fieldColors(),
            label = { Text("Tempo o misura") }, placeholder = { Text("12\"45 · 4,85 m") }, modifier = Modifier.weight(1f))
        OutlinedTextField(item.date, { v -> vm.updateItem { it.copy(date = v) } }, singleLine = true, colors = fieldColors(),
            label = { Text("Data") }, modifier = Modifier.weight(1f))
    }
    if (item.club.mirror) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(item.position, { v -> vm.updateItem { it.copy(position = v) } }, singleLine = true, colors = fieldColors(),
            label = { Text("Posizione") }, placeholder = { Text("1° · Oro") }, modifier = Modifier.weight(0.4f))
        OutlinedTextField(item.place, { v -> vm.updateItem { it.copy(place = v) } }, singleLine = true, colors = fieldColors(),
            label = { Text("Luogo") }, placeholder = { Text("Bari") }, modifier = Modifier.weight(0.6f))
    }
    if (item.club.subtitle.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Mostra \"${item.club.subtitle.trim('"')}\"", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f))
        Switch(item.slogan, { v -> vm.updateItem { it.copy(slogan = v) } },
            colors = SwitchDefaults.colors(checkedTrackColor = Pista.Red, checkedThumbColor = Color.White))
    }
    Text("CENTRA LA FOTO", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 1.sp)
    Text("Pizzica la foto per ingrandirla e trascinala per centrarla nella cornice.", color = Pista.Mute, fontSize = 12.sp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Zoom", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(52.dp))
        RoundButton("−") { vm.updateEdit(edit.copy(zoom = (edit.zoom - 0.1f).coerceAtLeast(1f))) }
        Slider(
            value = edit.zoom, onValueChange = { vm.updateEdit(edit.copy(zoom = it)) }, valueRange = 1f..5f,
            modifier = Modifier.weight(1f).height(36.dp),
            colors = SliderDefaults.colors(thumbColor = Pista.Red, activeTrackColor = Pista.Red, inactiveTrackColor = Pista.Card),
        )
        RoundButton("+") { vm.updateEdit(edit.copy(zoom = (edit.zoom + 0.1f).coerceAtMost(5f))) }
    }
    Row {
        TextButton(onClick = { vm.updateEdit(edit.copy(zoom = 1f, cx = 0.5f, cy = 0.5f)) }, contentPadding = PaddingValues(0.dp)) {
            Text("Ricentra", color = Color.White)
        }
        Spacer(Modifier.weight(1f))
        if (edit.aspect != CropAspect.FIGURINA) TextButton(
            onClick = { vm.updateEdit(edit.copy(aspect = CropAspect.FIGURINA, zoom = 1f, cx = 0.5f, cy = 0.5f)) },
            contentPadding = PaddingValues(0.dp),
        ) { Text("Formato figurina 4,9×6,5", color = Pista.RedSoft, fontWeight = FontWeight.Bold) }
    }
    Text("Campi vuoti = non compaiono. Il tuo logo resta se lo hai scelto in Logo (puoi mettere \"Nessuno\").",
        color = Pista.Mute, fontSize = 12.sp)
    if (many) TextButton(onClick = vm::applyLogoToAll, contentPadding = PaddingValues(0.dp)) {
        Text("Figurina su tutte le foto", color = Pista.RedSoft, fontWeight = FontWeight.Bold)
    }
}

// ------------------------------------------------------------------ Fine

@Composable
private fun DoneStep(vm: MainViewModel, s: EditorSession, onMore: () -> Unit, onGallery: () -> Unit) {
    val ctx = LocalContext.current
    val saved = s.saved
    val errors = s.items.count { it.state == ItemState.ERRORE }
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val c = res.data?.data?.let { WhatsAppShare.readPickedPhone(ctx, it) } ?: return@rememberLauncherForActivityResult
        val caption = "📷 Daniele de Ceglie" + (c.name?.let { "\nEcco le tue foto, $it!" } ?: "")
        runCatching { ctx.startActivity(WhatsAppShare.buildMultiIntent(ctx, saved, caption, c.phone)) }
            .onFailure { vm.toast("Impossibile aprire WhatsApp") }
    }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.weight(1f))
        if (s.pending > 0) {
            CircularProgressIndicator(color = Pista.Red, modifier = Modifier.size(56.dp))
            Text("SALVO LE FOTO…", color = Color.White, fontWeight = FontWeight.Black, fontSize = 34.sp)
            Text("${saved.size} di ${s.items.size} pronte · piena risoluzione, dati EXIF conservati", color = Pista.Mute)
        } else {
            Icon(Icons.Rounded.CheckCircle, null, tint = Pista.Live, modifier = Modifier.size(64.dp))
            Text(if (saved.size == 1) "FOTO\nSALVATA." else "${saved.size} FOTO\nSALVATE.", color = Color.White,
                fontWeight = FontWeight.Black, fontSize = 40.sp, lineHeight = 42.sp)
            val albums = s.items.filter { it.output != null }.map { it.tags.album.ifBlank { "DCD Watermark" } }.distinct()
            if (albums.isNotEmpty()) Text("In Galleria, album ${albums.joinToString { "\"$it\"" }}. Le originali restano intatte.", color = Pista.Mute)
        }
        if (errors > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$errors non salvate: ${s.items.firstOrNull { it.error != null }?.error ?: ""}", color = Pista.RedSoft,
                modifier = Modifier.weight(1f), fontSize = 13.sp)
            TextButton(onClick = vm::retryFailed) { Text("Riprova", color = Color.White) }
        }
        if (saved.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(saved.take(20), key = { _, u -> u.toString() }) { _, u -> Thumb(u, 72.dp) {} }
        }
        Spacer(Modifier.weight(1f))
        Button(
            enabled = saved.isNotEmpty() && s.pending == 0,
            onClick = { runCatching { contactPicker.launch(WhatsAppShare.contactPickerIntent()) } },
            modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
        ) { Text("INVIA SU WHATSAPP", fontWeight = FontWeight.Black, letterSpacing = 1.sp) }
        OutlinedButton(
            enabled = s.pending == 0,
            onClick = { vm.closeEditor(); onGallery() }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
        ) { Text("PUBBLICA SUL SITO O SUL DRIVE", fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { vm.editorSelect(s.items.lastIndex) }, modifier = Modifier.weight(1f)) { Text("Indietro", color = Pista.Mute) }
            TextButton(enabled = s.pending == 0, onClick = { vm.closeEditor(); onMore() }, modifier = Modifier.weight(1f)) {
                Text("Elabora altre", color = Color.White)
            }
            TextButton(enabled = s.pending == 0, onClick = vm::closeEditor, modifier = Modifier.weight(1f)) { Text("Fine", color = Pista.Mute) }
        }
    }
}
