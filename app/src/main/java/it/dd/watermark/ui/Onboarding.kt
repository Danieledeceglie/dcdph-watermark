package it.dd.watermark.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.dd.watermark.R

private const val STEPS = 6

/**
 * Primo avvio guidato: una cosa per schermata, con le scelte già pronte.
 * 0 benvenuto · 1 foto · 2 logo · 3 album · 4 HyperOS · 5 pronto
 */
@Composable
internal fun Onboarding(vm: MainViewModel, ui: UiState, hasMedia: Boolean, perm: Int, requestPermissions: () -> Unit) {
    val ctx = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let(vm::importLogo)
    }
    val batteryOk = remember(perm) { SystemHelpers.ignoringBatteryOptimizations(ctx) }
    // Concesso il permesso, si passa da soli al passo successivo.
    LaunchedEffect(hasMedia, step) { if (step == 1 && hasMedia) step = 2 }

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Pista.Navy, Pista.Deep)))
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    repeat(STEPS) { i ->
                        Box(
                            Modifier.height(5.dp).width(if (i == step) 28.dp else 12.dp).clip(CircleShape)
                                .background(if (i <= step) Pista.Red else Color.White.copy(alpha = 0.18f))
                        )
                    }
                }
                if (step < STEPS - 1) TextButton(onClick = { step = STEPS - 1 }) {
                    Text("Salta", color = Pista.Mute)
                }
            }
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val fwd = targetState > initialState
                    (slideInHorizontally(tween(350)) { if (fwd) it / 2 else -it / 2 } + fadeIn(tween(300)))
                        .togetherWith(slideOutHorizontally(tween(300)) { if (fwd) -it / 3 else it / 3 } + fadeOut(tween(200)))
                },
                label = "onboarding",
                modifier = Modifier.weight(1f)
            ) { s ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 24.dp, bottom = 16.dp)) {
                    when (s) {
                        0 -> Welcome()
                        1 -> StepPage(Icons.Rounded.PhotoLibrary, "Accesso alle foto",
                            "Serve per vedere i nuovi scatti della fotocamera Xiaomi e le foto della reflex, e salvare le copie con il logo. Le originali non vengono mai toccate.") {
                            if (hasMedia) Done("Accesso consentito")
                            else BigButton("Consenti accesso", onClick = requestPermissions)
                            Note("Scegli \"Consenti tutto\": con \"Seleziona foto\" l'app non vede gli scatti nuovi.")
                        }
                        2 -> StepPage(null, "Il tuo logo", "Tocca quello da applicare. Potrai cambiarlo quando vuoi.") {
                            LogoGrid(ui, onPick = vm::selectLogo)
                            OutlinedButton(onClick = { logoPicker.launch(arrayOf("image/png")) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                                Text("Importa un altro PNG", color = Color.White)
                            }
                        }
                        3 -> StepPage(null, "Da dove arrivano le foto",
                            "\"Camera\" è la fotocamera Xiaomi. Per la reflex scegli la cartella dell'app del produttore (SnapBridge, Camera Connect…): compare dopo il primo trasferimento.") {
                            if (ui.albums.isEmpty()) Note(if (hasMedia) "Nessun album trovato: scatta una foto e torna qui." else "Prima consenti l'accesso alle foto.")
                            ui.albums.take(8).forEach { a ->
                                val on = a.album.bucketId in ui.sources
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                        .background(if (on) Pista.Red.copy(alpha = 0.18f) else Pista.Card)
                                        .clickable { vm.toggleSource(a.album.bucketId) }.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = on, onCheckedChange = { vm.toggleSource(a.album.bucketId) },
                                        colors = CheckboxDefaults.colors(checkedColor = Pista.Red, uncheckedColor = Pista.Mute))
                                    Column(Modifier.weight(1f)) {
                                        Text(a.album.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${a.album.count} foto", color = Pista.Mute, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                        4 -> StepPage(Icons.Rounded.BatteryChargingFull, "Sempre attiva su HyperOS",
                            "HyperOS chiude le app in background. Due tocchi e il logo arriva su ogni foto, anche a schermo spento.") {
                            if (batteryOk) Done("Batteria: nessuna restrizione")
                            else BigButton("1 · Batteria senza restrizioni") {
                                if (SystemHelpers.isXiaomi()) SystemHelpers.openXiaomiBatterySaver(ctx) else SystemHelpers.requestIgnoreBattery(ctx)
                            }
                            OutlinedButton(onClick = { SystemHelpers.openAutostart(ctx) }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                                Text("2 · Attiva \"Avvio automatico\"", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            Note("Dopo, nelle app recenti tieni premuta DCD Watermark e tocca il lucchetto.")
                        }
                        else -> StepPage(Icons.Rounded.RocketLaunch, "Tutto pronto",
                            "Da ora ogni nuova foto riceve il tuo logo e finisce nell'album \"${ui.outputAlbum}\". Gli originali restano intatti.") {
                            Summary("Logo", ui.activeLogo?.removeSuffix(".png") ?: "da scegliere", ui.logo != null)
                            Summary("Album", if (ui.sources.isEmpty()) "da scegliere" else "${ui.sources.size} selezionati", ui.sources.isNotEmpty())
                            Summary("Foto", if (hasMedia) "accesso consentito" else "accesso mancante", hasMedia)
                        }
                    }
                }
            }
            // Pulsante principale in basso, sempre nello stesso punto.
            val canStart = hasMedia && ui.logo != null && ui.sources.isNotEmpty()
            when (step) {
                0 -> BigButton("Inizia") { step = 1 }
                STEPS - 1 -> {
                    BigButton(if (canStart) "Attiva il watermark" else "Vai alla Home") { vm.finishOnboarding(activate = canStart) }
                    if (canStart) TextButton(onClick = { vm.finishOnboarding(activate = false) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Più tardi", color = Pista.Mute)
                    }
                }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    OutlinedButton(onClick = { step-- }, modifier = Modifier.height(60.dp)) { Text("Indietro", color = Color.White) }
                    Button(
                        onClick = { step++ }, modifier = Modifier.weight(1f).height(60.dp), shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Pista.Navy)
                    ) { Text("AVANTI", fontWeight = FontWeight.Black, letterSpacing = 1.sp) }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Welcome() {
    Spacer(Modifier.height(24.dp))
    Box(
        Modifier.size(132.dp).clip(RoundedCornerShape(36.dp)).background(Pista.Card).border(2.dp, Pista.Red, RoundedCornerShape(36.dp)),
        contentAlignment = Alignment.Center
    ) { Image(painterResource(R.mipmap.ic_launcher_fg), contentDescription = null, Modifier.size(132.dp)) }
    Spacer(Modifier.height(40.dp))
    Text("DCD WATERMARK", color = Pista.RedSoft, fontWeight = FontWeight.Bold, letterSpacing = 3.sp, fontSize = 13.sp)
    Spacer(Modifier.height(12.dp))
    Text("OGNI SCATTO,", color = Color.White, fontFamily = Outfit, fontWeight = FontWeight.Black, fontSize = 48.sp, lineHeight = 46.sp)
    Text("IL TUO LOGO.", color = Pista.Red, fontFamily = Outfit, fontWeight = FontWeight.Black, fontSize = 48.sp, lineHeight = 46.sp)
    Spacer(Modifier.height(20.dp))
    Text(
        "Scatti con la fotocamera Xiaomi o trasferisci dalla reflex: l'app aggiunge il tuo logo da sola, poi tagghi l'atleta e invii su WhatsApp o sul sito.",
        color = Pista.Mute, fontSize = 17.sp, lineHeight = 25.sp
    )
}

@Composable
private fun ColumnScope.StepPage(icon: ImageVector?, title: String, text: String, content: @Composable ColumnScope.() -> Unit) {
    if (icon != null) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Pista.Red), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(24.dp))
    }
    Text(title.uppercase(), color = Color.White, fontFamily = Outfit, fontWeight = FontWeight.Black, fontSize = 34.sp, lineHeight = 34.sp)
    Spacer(Modifier.height(12.dp))
    Text(text, color = Pista.Mute, fontSize = 16.sp, lineHeight = 24.sp)
    Spacer(Modifier.height(28.dp))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun LogoGrid(ui: UiState, onPick: (String) -> Unit) {
    ui.logos.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { item ->
                val sel = item.name == ui.activeLogo
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Pista.Card)
                        .border(3.dp, if (sel) Pista.Red else Color.Transparent, RoundedCornerShape(18.dp))
                        .clickable { onPick(item.name) }.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1.4f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A3B55)), contentAlignment = Alignment.Center) {
                        Image(item.thumb, contentDescription = item.name, Modifier.fillMaxSize().padding(12.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(item.name.removeSuffix(".png"), color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun BigButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(60.dp).padding(bottom = 0.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White)
    ) { Text(text.uppercase(), fontWeight = FontWeight.Black, letterSpacing = 1.sp, fontSize = 16.sp) }
}

@Composable
private fun Done(text: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Pista.Live.copy(alpha = 0.14f)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Pista.Live)
        Spacer(Modifier.width(12.dp))
        Text(text, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Note(text: String) = Text(text, color = Pista.Mute.copy(alpha = 0.85f), fontSize = 14.sp, lineHeight = 20.sp)

@Composable
private fun Summary(label: String, value: String, ok: Boolean) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Pista.Card).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (ok) Pista.Live else Pista.RedSoft))
        Spacer(Modifier.width(12.dp))
        Text(label.uppercase(), color = Pista.Mute, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.sp, modifier = Modifier.width(72.dp))
        Text(value, color = Color.White, fontWeight = FontWeight.Bold)
    }
}
