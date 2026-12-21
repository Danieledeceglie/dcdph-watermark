package it.dd.watermark.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.dd.watermark.core.CropAspect
import it.dd.watermark.core.EditGeometry
import it.dd.watermark.core.EditRenderer
import it.dd.watermark.core.EngineState
import it.dd.watermark.core.PhotoEdit
import it.dd.watermark.core.WatermarkConfig
import it.dd.watermark.core.WatermarkRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class Tool(val label: String, val icon: ImageVector) {
    CROP("Taglia", Icons.Rounded.Crop), ROTATE("Ruota", Icons.AutoMirrored.Rounded.RotateRight),
    LIGHT("Luce", Icons.Rounded.Tune), SIZE("Dimensione", Icons.Rounded.PhotoSizeSelectLarge)
}

private val SIZES = listOf(0 to "Originale", 4096 to "4096 px", 2560 to "2560 px", 2048 to "2048 px", 1600 to "1600 px", 1080 to "1080 px")

/** Schermata a tutto schermo: modifica → tag → salvataggio → fatto. */
@Composable
internal fun EditorScreen(
    vm: MainViewModel,
    ui: UiState,
    s: EditorSession,
    engine: EngineState,
    onMore: () -> Unit,
    onGallery: () -> Unit,
) {
    BackHandler {
        when (s.step) {
            EditorStep.TAG -> vm.editorStep(EditorStep.EDIT)
            EditorStep.SAVING -> Unit
            else -> vm.closeEditor()
        }
    }
    Box(Modifier.fillMaxSize().background(Pista.Deep).statusBarsPadding().navigationBarsPadding()) {
        when (s.step) {
            EditorStep.EDIT -> EditStep(vm, ui, s)
            EditorStep.TAG -> TagStep(vm, ui, s)
            EditorStep.SAVING -> SavingStep(s, engine)
            EditorStep.DONE -> DoneStep(vm, ui, s, onMore, onGallery)
        }
    }
}

@Composable
private fun TopRow(title: String, onClose: () -> Unit, action: String?, onAction: () -> Unit, closeIcon: ImageVector = Icons.Rounded.Close) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(closeIcon, contentDescription = "Chiudi", tint = Color.White) }
        Text(title, color = Color.White, fontWeight = FontWeight.Black, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
        if (action != null) Button(
            onClick = onAction, shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
        ) { Text(action, fontWeight = FontWeight.Black, letterSpacing = 1.sp) }
    }
}

// ------------------------------------------------------------------ 1. Modifica

@Composable
private fun EditStep(vm: MainViewModel, ui: UiState, s: EditorSession) {
    val ctx = LocalContext.current
    var tool by remember { mutableStateOf(Tool.CROP) }
    val item = s.current
    val edit = item.edit
    // Foto ridotta per l'anteprima + dimensioni originali (per mostrare la risoluzione d'uscita).
    var base by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
    var orig by remember(item.uri) { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(item.uri) {
        withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, item.uri)) { d, info, _ ->
                    orig = IntSize(info.size.width, info.size.height)
                    val sc = max(info.size.width, info.size.height) / 1440f
                    if (sc > 1f) d.setTargetSize((info.size.width / sc).roundToInt(), (info.size.height / sc).roundToInt())
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.getOrNull()
        }?.let { base = it }
    }

    Column(Modifier.fillMaxSize()) {
        TopRow(
            title = if (s.items.size > 1) "MODIFICA ${s.index + 1}/${s.items.size}" else "MODIFICA",
            onClose = vm::closeEditor, action = "AVANTI", onAction = { vm.editorStep(EditorStep.TAG) },
        )
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            val b = base
            if (b == null) Text("Carico la foto…", color = Pista.Mute)
            else PreviewCanvas(b, edit, cropMode = tool == Tool.CROP, logo = if (s.withLogo) ui.logo else null, cfg = ui.config) {
                vm.updateEdit(it)
            }
        }
        if (s.items.size > 1) LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(s.items, key = { _, it -> it.uri.toString() }) { i, it ->
                Box(
                    Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                        .border(BorderStroke(if (i == s.index) 3.dp else 0.dp, Pista.Red), RoundedCornerShape(12.dp))
                ) { Thumb(it.uri, 56.dp) { vm.editorSelect(i) } }
            }
        }
        // Pannello dello strumento
        Column(
            Modifier.fillMaxWidth().background(Pista.Navy).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (tool) {
                Tool.CROP -> CropPanel(edit, vm::updateEdit)
                Tool.ROTATE -> RotatePanel(edit, vm::updateEdit)
                Tool.LIGHT -> LightPanel(edit, vm::updateEdit)
                Tool.SIZE -> SizePanel(edit, orig, vm::updateEdit)
            }
            if (s.items.size > 1 && tool != Tool.SIZE) TextButton(onClick = vm::applyEditToAll, contentPadding = PaddingValues(0.dp)) {
                Text("Applica a tutte le ${s.items.size} foto", color = Pista.RedSoft, fontWeight = FontWeight.Bold)
            }
        }
        Row(Modifier.fillMaxWidth().background(Pista.Navy).padding(bottom = 8.dp)) {
            Tool.entries.forEach { t ->
                val on = t == tool
                Column(
                    Modifier.weight(1f).clickable { tool = t }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(t.icon, null, tint = if (on) Pista.Red else Pista.Mute)
                    Text(t.label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp,
                        color = if (on) Color.White else Pista.Mute)
                }
            }
        }
    }
}

/**
 * Anteprima: in modalità ritaglio mostra la foto intera con il riquadro (trascina per spostare, pizzica per lo zoom);
 * altrimenti il risultato finale con il logo.
 */
@Composable
private fun PreviewCanvas(
    base: Bitmap,
    edit: PhotoEdit,
    cropMode: Boolean,
    logo: ImageBitmap?,
    cfg: WatermarkConfig,
    onEdit: (PhotoEdit) -> Unit,
) {
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    // Il ritaglio non cambia l'immagine mostrata in modalità ritaglio: si ridisegna solo per colore/rotazione.
    val renderKey = if (cropMode) edit.copy(cx = 0.5f, cy = 0.5f, zoom = 1f, aspect = CropAspect.ORIGINAL, maxSide = 0) else edit.copy(maxSide = 0)
    LaunchedEffect(base, renderKey, cropMode, logo, cfg) {
        delay(30)
        shown = withContext(Dispatchers.Default) {
            val r = EditRenderer.render(base, renderKey, crop = !cropMode, maxSideOverride = 0)
            if (!cropMode && logo != null) WatermarkRenderer.draw(r, logo.asAndroidBitmap(), cfg, 7L)
            r.asImageBitmap()
        }
    }
    val img = shown ?: return
    val current by rememberUpdatedState(edit)
    Canvas(
        Modifier.fillMaxSize().pointerInput(cropMode, img.width, img.height) {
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
        drawImage(img, dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
            dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)), filterQuality = FilterQuality.Medium)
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
private fun ChipsRow(content: @Composable () -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun PistaChip(label: String, selected: Boolean, onClick: () -> Unit) = FilterChip(
    selected = selected, onClick = onClick, label = { Text(label, fontWeight = FontWeight.Bold) },
    colors = FilterChipDefaults.filterChipColors(
        containerColor = Pista.Card, labelColor = Pista.Mute,
        selectedContainerColor = Pista.Red, selectedLabelColor = Color.White,
    ),
    border = null,
)

@Composable
private fun CropPanel(e: PhotoEdit, onEdit: (PhotoEdit) -> Unit) {
    ChipsRow {
        CropAspect.entries.forEach { a ->
            PistaChip(a.label, e.aspect == a) { onEdit(e.copy(aspect = a, zoom = 1f, cx = 0.5f, cy = 0.5f)) }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Trascina per spostare, pizzica per ingrandire", color = Pista.Mute, fontSize = 13.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = { onEdit(e.copy(aspect = CropAspect.ORIGINAL, zoom = 1f, cx = 0.5f, cy = 0.5f)) }) {
            Text("Ripristina", color = Color.White)
        }
    }
}

@Composable
private fun RotatePanel(e: PhotoEdit, onEdit: (PhotoEdit) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BigTool("Sinistra", Icons.AutoMirrored.Rounded.RotateLeft) { onEdit(e.copy(quarterTurns = e.turns + 3, cx = 0.5f, cy = 0.5f)) }
        BigTool("Destra", Icons.AutoMirrored.Rounded.RotateRight) { onEdit(e.copy(quarterTurns = e.turns + 1, cx = 0.5f, cy = 0.5f)) }
        BigTool(if (e.flip) "Specchiata" else "Specchia", Icons.Rounded.Flip) { onEdit(e.copy(flip = !e.flip)) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BigTool(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Pista.Card).clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ColumnScope.LightPanel(e: PhotoEdit, onEdit: (PhotoEdit) -> Unit) {
    LightSlider("Esposizione", e.exposure) { onEdit(e.copy(exposure = it)) }
    LightSlider("Contrasto", e.contrast) { onEdit(e.copy(contrast = it)) }
    LightSlider("Saturazione", e.saturation) { onEdit(e.copy(saturation = it)) }
    LightSlider("Calore", e.warmth) { onEdit(e.copy(warmth = it)) }
    if (e.hasColor) TextButton(onClick = { onEdit(e.copy(exposure = 0f, contrast = 0f, saturation = 0f, warmth = 0f)) },
        contentPadding = PaddingValues(0.dp)) { Text("Ripristina luce", color = Color.White) }
}

@Composable
private fun LightSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(96.dp))
        Slider(
            value = value, onValueChange = { onChange(if (kotlin.math.abs(it) < 0.04f) 0f else it) }, valueRange = -1f..1f,
            modifier = Modifier.weight(1f).height(32.dp),
            colors = SliderDefaults.colors(thumbColor = Pista.Red, activeTrackColor = Pista.Red, inactiveTrackColor = Pista.Card),
        )
        Text((value * 100).roundToInt().let { if (it > 0) "+$it" else "$it" }, color = Pista.Mute, fontSize = 12.sp,
            modifier = Modifier.width(36.dp))
    }
}

@Composable
private fun SizePanel(e: PhotoEdit, orig: IntSize, onEdit: (PhotoEdit) -> Unit) {
    ChipsRow { SIZES.forEach { (px, label) -> PistaChip(label, e.maxSide == px) { onEdit(e.copy(maxSide = px)) } } }
    val outText = if (orig.width > 0) {
        val (w, h) = EditGeometry.outputSize(orig.width, orig.height, e)
        "Questa foto: ${w}×${h} px · ${"%.1f".format(w * h / 1_000_000f)} MP"
    } else ""
    Text("Lato lungo massimo, vale per tutte le foto. $outText", color = Pista.Mute, fontSize = 13.sp)
}

// ------------------------------------------------------------------ 2. Tag

@Composable
private fun TagStep(vm: MainViewModel, ui: UiState, s: EditorSession) {
    val recent = remember(ui.tags) {
        ui.tags.values.map { it.first.trim() }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }.take(12)
    }
    Column(Modifier.fillMaxSize()) {
        TopRow("TAG", onClose = { vm.editorStep(EditorStep.EDIT) }, action = null, onAction = {},
            closeIcon = Icons.AutoMirrored.Rounded.ArrowBack)
        LazyColumn(
            Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text("CHI C'È\nNELLE FOTO?", color = Color.White, fontWeight = FontWeight.Black, fontSize = 30.sp, lineHeight = 32.sp)
                Spacer(Modifier.height(6.dp))
                Text("Nome dell'atleta, pettorale o squadra: serve per ritrovarle e inviarle.", color = Pista.Mute)
            }
            if (s.items.size > 1) item {
                SwitchRow("Stesso tag per tutte le ${s.items.size} foto", s.sameTag, vm::setSameTag)
            }
            if (s.sameTag || s.items.size == 1) {
                item {
                    TagField(s.sharedTag, vm::setSharedTag)
                    if (recent.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        ChipsRow { recent.forEach { r -> PistaChip(r, s.sharedTag == r) { vm.setSharedTag(r) } } }
                    }
                }
            } else itemsIndexed(s.items, key = { _, it -> it.uri.toString() }) { i, it ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Thumb(it.uri, 64.dp) { vm.editorSelect(i); vm.editorStep(EditorStep.EDIT) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        TagField(it.tag) { t -> vm.setItemTag(i, t) }
                        if (recent.isNotEmpty()) ChipsRow { recent.take(5).forEach { r -> PistaChip(r, it.tag == r) { vm.setItemTag(i, r) } } }
                    }
                }
            }
            item { SwitchRow("Aggiungi il logo \"${ui.activeLogo?.removeSuffix(".png") ?: "—"}\"", s.withLogo, vm::setWithLogo) }
        }
        Column(Modifier.fillMaxWidth().background(Pista.Navy).padding(16.dp)) {
            Text("Salvate nell'album \"${ui.outputAlbum}\". Le originali restano intatte.", color = Pista.Mute, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = vm::saveEditor, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
            ) {
                Text(if (s.items.size == 1) "SALVA LA FOTO" else "SALVA ${s.items.size} FOTO", fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun TagField(value: String, onChange: (String) -> Unit) = OutlinedTextField(
    value, onChange, singleLine = true, modifier = Modifier.fillMaxWidth(),
    placeholder = { Text("es. Marco Rossi o #188") },
    label = { Text("Tag") },
)

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Pista.Card).clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Pista.Red, checkedThumbColor = Color.White))
    }
}

// ------------------------------------------------------------------ 3. Salvataggio e fine

@Composable
private fun SavingStep(s: EditorSession, engine: EngineState) {
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center) {
        Text("SALVO LE FOTO…", color = Color.White, fontWeight = FontWeight.Black, fontSize = 28.sp)
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { if (engine.total == 0) 0f else (engine.done.toFloat() / engine.total).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = Pista.Red, trackColor = Pista.Card,
        )
        Spacer(Modifier.height(10.dp))
        Text("${min(engine.done + 1, s.items.size)} di ${s.items.size} · piena risoluzione, dati EXIF conservati", color = Pista.Mute)
    }
}

@Composable
private fun DoneStep(vm: MainViewModel, ui: UiState, s: EditorSession, onMore: () -> Unit, onGallery: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.weight(1f))
        Icon(Icons.Rounded.CheckCircle, null, tint = Pista.Live, modifier = Modifier.size(64.dp))
        Text(if (s.saved.size == 1) "FOTO\nSALVATA." else "${s.saved.size} FOTO\nSALVATE.", color = Color.White,
            fontWeight = FontWeight.Black, fontSize = 40.sp, lineHeight = 42.sp)
        val tag = if (s.sameTag) s.sharedTag.trim() else ""
        Text(buildString {
            append("Nell'album \"${ui.outputAlbum}\"")
            if (tag.isNotEmpty()) append(", con il tag \"$tag\"")
            append('.')
            if (s.failed > 0) append(" ${s.failed} non salvate: guarda lo Storico.")
        }, color = Pista.Mute)
        if (s.saved.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(s.saved.take(10), key = { _, u -> u.toString() }) { _, u -> Thumb(u, 72.dp) {} }
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = { vm.closeEditor(); onGallery() }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
        ) { Text("INVIA O PUBBLICA", fontWeight = FontWeight.Black, letterSpacing = 1.sp) }
        OutlinedButton(
            onClick = { vm.closeEditor(); onMore() }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
        ) { Text("ALTRE FOTO", fontWeight = FontWeight.Bold, letterSpacing = 1.sp) }
        TextButton(onClick = vm::closeEditor, modifier = Modifier.fillMaxWidth()) { Text("Fine", color = Pista.Mute) }
    }
}
