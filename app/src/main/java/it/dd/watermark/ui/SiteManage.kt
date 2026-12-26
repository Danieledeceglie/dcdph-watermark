package it.dd.watermark.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.dd.watermark.publish.Publisher
import it.dd.watermark.publish.SiteApi
import it.dd.watermark.publish.SiteAthlete
import it.dd.watermark.publish.SiteEvent
import it.dd.watermark.publish.SiteGallery
import it.dd.watermark.publish.SiteOverview
import it.dd.watermark.publish.SitePhoto
import it.dd.watermark.publish.SiteRequest
import it.dd.watermark.publish.SiteStats
import it.dd.watermark.publish.stats
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import kotlinx.coroutines.launch

/** Pagine della gestione sito dall'app. */
internal sealed class SitePage(val title: String) {
    open val parent: SitePage? = null

    data object Galleries : SitePage("Gallerie")
    data class Gallery(val slug: String) : SitePage("Galleria") { override val parent get() = Galleries }
    data class Photos(val scope: String, val from: SitePage? = null) : SitePage("Foto") { override val parent get() = from }
    data object Requests : SitePage("Richieste e atleti")
    data object Texts : SitePage("Testi e social")
    data object Stats : SitePage("Visite")
}

// ------------------------------------------------------------------ Cruscotto

@Composable
internal fun SiteDashboard(o: SiteOverview?, open: (SitePage) -> Unit) {
    val ctx = LocalContext.current
    var stats by remember { mutableStateOf<SiteStats?>(null) }
    LaunchedEffect(o) { if (o != null) stats = SiteApi.stats(ctx, 30).getOrNull() }
    // Visite: oggi e ultimi 30 giorni
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable { open(SitePage.Stats) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.BarChart, null, tint = Pista.Red)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("VISITE", fontWeight = FontWeight.Black)
            Text(stats?.let { "Oggi ${it.todayVisitors} persone · 30 giorni ${it.monthVisitors} persone, ${it.monthViews} pagine" } ?: "…",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        stats?.let { s -> MiniBars(s.days.takeLast(14).map { it.visitors }, Modifier.width(84.dp).height(36.dp)) }
    }
    val tiles = listOf(
        Triple(SitePage.Galleries, Icons.Rounded.Collections, o?.let { "${it.galleries} gallerie" } ?: "Crea, modifica, nascondi"),
        Triple(SitePage.Photos(SiteApi.PORTFOLIO), Icons.Rounded.PhotoLibrary, o?.let { "${it.photos} in gallerie · ${it.portfolio} portfolio" } ?: "Pubblica ed elimina"),
        Triple(SitePage.Requests, Icons.Rounded.Group, o?.let { if (it.requestsUnread > 0) "${it.requestsUnread} da leggere · ${it.athletes} atleti" else "${it.athletes} atleti iscritti" } ?: "Originali e iscritti"),
        Triple(SitePage.Texts, Icons.Rounded.TextFields, o?.let { if (it.paypal.isBlank()) "Social · PayPal non impostato" else "Social · PayPal attivo" } ?: "Home, contatti, social"),
    )
    Text("GESTISCI IL SITO", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 4.dp))
    tiles.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { (page, icon, sub) ->
                val badge = page == SitePage.Requests && (o?.requestsUnread ?: 0) > 0
                Column(
                    Modifier.weight(1f).height(128.dp).clip(RoundedCornerShape(20.dp))
                        .background(if (page == SitePage.Galleries) Pista.Red else MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable { open(page) }.padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    val fg = if (page == SitePage.Galleries) Color.White else MaterialTheme.colorScheme.onSurface
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, tint = if (page == SitePage.Galleries) Color.White else Pista.Red)
                        Spacer(Modifier.weight(1f))
                        if (badge) Box(Modifier.size(12.dp).clip(CircleShape).background(Pista.Red))
                    }
                    Column {
                        Text(if (page is SitePage.Photos) "FOTO" else page.title.uppercase(), color = fg, fontWeight = FontWeight.Black, fontSize = 17.sp, lineHeight = 19.sp)
                        Text(sub, color = fg.copy(alpha = 0.75f), fontSize = 12.sp, maxLines = 2)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Contenitore delle pagine

@Composable
internal fun SitePageView(vm: MainViewModel, ui: UiState, page: SitePage, go: (SitePage?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { go(page.parent) }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Indietro") }
            Text(page.title.uppercase(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
        }
        when (page) {
            SitePage.Galleries -> GalleriesPage(vm, ui, go)
            is SitePage.Gallery -> GalleryPage(vm, ui, page.slug, go)
            is SitePage.Photos -> PhotosPage(vm, page.scope, go)
            SitePage.Requests -> RequestsPage(vm)
            SitePage.Texts -> TextsPage(vm, ui)
            SitePage.Stats -> StatsPage(vm)
        }
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
    CircularProgressIndicator(color = Pista.Red)
}

@Composable
private fun Empty(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))

/** Miniatura di una foto del sito, scaricata con il token. */
@Composable
internal fun RemoteThumb(scope: String, file: String, modifier: Modifier, size: Int = 360) {
    val ctx = LocalContext.current
    var bmp by remember(scope, file, size) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(scope, file, size) { bmp = SiteApi.thumb(ctx, scope, file, size) }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

private fun itDateShort(iso: String) = runCatching {
    val d = java.time.LocalDate.parse(iso.take(10)); "%02d/%02d/%d".format(d.dayOfMonth, d.monthValue, d.year)
}.getOrDefault(iso)

// ------------------------------------------------------------------ Gallerie

@Composable
private fun GalleriesPage(vm: MainViewModel, ui: UiState, go: (SitePage?) -> Unit) {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf<List<SiteGallery>?>(null) }
    var creating by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) { SiteApi.galleries(ctx).onSuccess { list = it; vm.syncEventFolders(it.map { g -> Triple(g.slug, g.title, g.date) }) }.onFailure { vm.toast(it.message ?: "Errore"); list = emptyList() } }
    if (creating) NewGalleryDialog(vm, onDismiss = { creating = false }) { g -> creating = false; go(SitePage.Gallery(g.event.slug)) }

    Button(
        onClick = { creating = true }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
    ) { Text("+ NUOVA GALLERIA", fontWeight = FontWeight.Black, letterSpacing = 1.sp) }
    val l = list ?: return Loading()
    if (l.isEmpty()) Empty("Nessuna galleria.")
    l.forEach { g ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
                .clickable { go(SitePage.Gallery(g.slug)) }.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (g.cover.isNotBlank()) RemoteThumb(g.slug, g.cover, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)), 200)
            else Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(Pista.Navy), contentAlignment = Alignment.Center) {
                Text(g.title.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(g.title, fontWeight = FontWeight.Black, maxLines = 1)
                Text(listOfNotNull(g.date.takeIf { it.isNotBlank() }?.let(::itDateShort), "${g.photos} foto", "${g.athletes} atleti").joinToString(" · "),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (g.hidden) Text("NASCOSTA", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Pista.Red)
        }
    }
    TextButton(onClick = { reload++ }) { Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Aggiorna") }
}

@Composable
private fun GalleryPage(vm: MainViewModel, ui: UiState, slug: String, go: (SitePage?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var g by remember { mutableStateOf<SiteGallery?>(null) }
    var athletes by remember { mutableStateOf<List<SiteAthlete>?>(null) }
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var partner by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    fun load(x: SiteGallery) { g = x; title = x.title; date = x.date; password = x.password; partner = x.partner }
    LaunchedEffect(slug) {
        SiteApi.galleries(ctx).onSuccess { l -> l.firstOrNull { it.slug == slug }?.let(::load) ?: go(SitePage.Galleries) }
            .onFailure { vm.toast(it.message ?: "Errore") }
        SiteApi.athletes(ctx, slug).onSuccess { athletes = it }
    }
    val gal = g ?: return Loading()
    fun save(fields: Map<String, String>, ok: String) {
        busy = true
        scope.launch {
            SiteApi.updateGallery(ctx, slug, fields).onSuccess { load(it); vm.toast(ok) }.onFailure { vm.toast(it.message ?: "Errore") }
            busy = false
        }
    }

    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Eliminare \"${gal.title}\"?") },
        text = { Text("Verranno eliminate dal sito la galleria e tutte le sue ${gal.photos} foto, originali compresi. Non si può annullare. Le foto sul telefono restano.") },
        confirmButton = {
            Button(onClick = {
                deleting = false
                scope.launch {
                    SiteApi.deleteGallery(ctx, slug).onSuccess { vm.toast("Galleria eliminata"); go(SitePage.Galleries) }
                        .onFailure { vm.toast(it.message ?: "Errore") }
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White)) { Text("Elimina definitivamente") }
        },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Annulla") } },
    )

    // Copertina e azioni rapide
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(20.dp)).background(Pista.Navy)) {
        if (gal.cover.isNotBlank()) RemoteThumb(slug, gal.cover, Modifier.fillMaxSize(), 900)
        Text(gal.title.uppercase(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp,
            modifier = Modifier.align(Alignment.BottomStart).background(Color.Black.copy(alpha = 0.45f)).padding(12.dp))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        OutlinedButton(onClick = { go(SitePage.Photos(slug, SitePage.Gallery(slug))) }) { Text("Foto (${gal.photos})") }
        OutlinedButton(onClick = { shareText(ctx, inviteText(SiteEvent(slug, gal.title, gal.date, gal.photos, gal.page), gal.password)) }) {
            Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Invia invito")
        }
        OutlinedButton(onClick = { open(ctx, gal.page) }) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Apri")
        }
    }

    Section("Visibilità") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (gal.hidden) "Nascosta" else "Visibile in Eventi", fontWeight = FontWeight.Bold)
                Text(if (gal.hidden) "Non compare nell'elenco; chi ha il link e la password entra comunque."
                else "Compare nella pagina Eventi del sito.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(!gal.hidden, { visible -> save(mapOf("hidden" to if (visible) "0" else "1"), if (visible) "Galleria visibile" else "Galleria nascosta") },
                enabled = !busy)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (gal.isPublic) "Pubblica" else "Privata (con password)", fontWeight = FontWeight.Bold)
                Text(if (gal.isPublic) "Chiunque vede le foto senza password. Per gli originali servono comunque nome, email e cellulare."
                else "Per entrare servono la password della galleria e i dati dell'atleta.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(gal.isPublic, { pub -> save(mapOf("public" to if (pub) "1" else "0"), if (pub) "Galleria pubblica" else "Galleria privata") },
                enabled = !busy)
        }
    }

    Section("Dati della galleria") {
        OutlinedTextField(title, { title = it }, label = { Text("Nome evento") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(date, { date = it }, label = { Text("Data (AAAA-MM-GG)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(partner, { partner = it }, label = { Text("Società / partner") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            password, { password = it }, label = { Text("Password della galleria") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (showPw) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
            trailingIcon = { IconButton(onClick = { showPw = !showPw }) { Icon(if (showPw) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Mostra") } },
        )
        if (gal.password.isBlank()) Text("Con MySQL la password attuale non si può leggere: scrivine una nuova per cambiarla.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(
            enabled = !busy && title.trim().length >= 3,
            onClick = {
                val f = mutableMapOf("title" to title.trim(), "date" to date.trim(), "partner" to partner.trim())
                if (password.isNotBlank() && password != gal.password) f["password"] = password.trim()
                save(f, "Galleria aggiornata")
            },
            colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
        ) { Text("SALVA", fontWeight = FontWeight.Black) }
    }

    Section("Atleti iscritti (${athletes?.size ?: 0})",
        "Si iscrivono dalla pagina della galleria anche senza password. Quando le foto sono pronte mandagli il link personale: entrano senza password.") {
        val a = athletes
        when {
            a == null -> Loading()
            a.isEmpty() -> Empty("Ancora nessuno.")
            else -> {
                if (a.any { it.email.isNotBlank() }) OutlinedButton(onClick = {
                    scope.launch {
                        SiteApi.notifyAthletes(ctx, gal.slug).onSuccess { (sent, none) ->
                            vm.toast("Email inviate: $sent" + if (none > 0) " · $none senza email: mandagli il link su WhatsApp" else "")
                        }.onFailure { vm.toast(it.message ?: "Errore") }
                    }
                }) { Text("Avvisa tutti via email: foto pronte") }
                a.take(150).forEach { AthleteRow(it, gal.title) }
            }
        }
    }

    TextButton(onClick = { deleting = true }) {
        Icon(Icons.Rounded.Delete, null, tint = Pista.Red); Spacer(Modifier.width(6.dp)); Text("Elimina galleria", color = Pista.Red)
    }
}

@Composable
private fun AthleteRow(a: SiteAthlete, title: String) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(listOf(a.name, a.bib.takeIf { it.isNotBlank() }?.let { "#$it" }).filterNotNull().joinToString(" · "), fontWeight = FontWeight.Bold)
            Text(listOf(a.club, a.race, a.email, a.phone).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (a.link.isNotBlank()) TextButton(onClick = {
            val first = a.name.trim().split(" ").firstOrNull().orEmpty()
            val text = "Ciao $first! Le foto di \"$title\" sono pronte. Apri il tuo link personale per vederle subito, senza password: ${a.link}\n— Daniele de Ceglie"
            val digits = a.phone.filter { it.isDigit() }
            runCatching {
                if (digits.length >= 10) ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=" + Uri.encode(text))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                else ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Invia il link a ${a.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }) { Text(if (a.phone.isNotBlank()) "WhatsApp" else "Invia link") }
    }
}

// ------------------------------------------------------------------ Foto

@Composable
private fun PhotosPage(vm: MainViewModel, scopeName: String, go: (SitePage?) -> Unit) {
    val ctx = LocalContext.current
    val cs = rememberCoroutineScope()
    var scope by remember { mutableStateOf(scopeName) }
    var galleries by remember { mutableStateOf<List<SiteGallery>>(emptyList()) }
    var photos by remember { mutableStateOf<List<SitePhoto>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<SitePhoto?>(null) }
    var shown by remember { mutableIntStateOf(60) }
    var uploading by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var category by rememberSaveable { mutableStateOf("") }
    var caption by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { SiteApi.galleries(ctx).onSuccess { galleries = it } }
    LaunchedEffect(scope, reload) {
        photos = null; shown = 60
        SiteApi.photos(ctx, scope).onSuccess { photos = it }.onFailure { vm.toast(it.message ?: "Errore"); photos = emptyList() }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        cs.launch {
            var ok = 0
            uris.forEachIndexed { i, u ->
                uploading = i to uris.size
                val pf = scope == SiteApi.PORTFOLIO
                Publisher.publishToSite(ctx, u, scope.takeIf { !pf }, "", if (pf) caption else "", if (pf) category else "").onSuccess { ok++ }
                    .onFailure { vm.toast(it.message ?: "Errore") }
            }
            uploading = null
            vm.toast("$ok foto pubblicate")
            reload++
        }
    }

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(scope == SiteApi.PORTFOLIO, { scope = SiteApi.PORTFOLIO }, label = { Text("Portfolio") })
        galleries.forEach { g -> FilterChip(scope == g.slug, { scope = g.slug }, label = { Text(g.title, maxLines = 1) }) }
    }
    if (scope == SiteApi.PORTFOLIO) {
        OutlinedTextField(category, { category = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("Categoria (facoltativa)") }, placeholder = { Text("es. Atletica · Open day · Ritratti") })
        val known = remember(photos) { listOf("Atletica", "Open day", "Ritratti", "Eventi") }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            known.forEach { c -> FilterChip(category == c, { category = if (category == c) "" else c }, label = { Text(c) }) }
        }
        OutlinedTextField(caption, { caption = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("Didascalia (facoltativa)") }, placeholder = { Text("es. Regionali indoor, Ancona") })
        Text("Sul sito il Portfolio mostra i filtri per categoria quando ce ne sono almeno due.", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Button(
        enabled = uploading == null,
        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
    ) {
        Icon(Icons.Rounded.AddPhotoAlternate, null); Spacer(Modifier.width(8.dp))
        Text(if (scope == SiteApi.PORTFOLIO) "PUBBLICA NEL PORTFOLIO" else "PUBBLICA IN QUESTA GALLERIA", fontWeight = FontWeight.Black)
    }
    uploading?.let { (i, n) ->
        LinearProgressIndicator(progress = { (i + 1f) / n }, modifier = Modifier.fillMaxWidth(), color = Pista.Red)
        Text("Pubblico ${i + 1} di $n… (dal telefono, con le impostazioni di dimensione del sito)", fontSize = 12.sp)
    }
    Text("Scegli foto già elaborate (con logo) dalla Galleria del telefono.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

    val p = photos ?: return Loading()
    if (p.isEmpty()) Empty("Nessuna foto qui.")
    p.take(shown).chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { ph ->
                RemoteThumb(scope, ph.file, Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).clickable { open = ph })
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if (p.size > shown) TextButton(onClick = { shown += 60 }) { Text("Mostra altre (${p.size - shown})") }

    open?.let { ph ->
        var confirm by remember(ph) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(ph.file, fontSize = 14.sp, maxLines = 1) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RemoteThumb(scope, ph.file, Modifier.fillMaxWidth().heightIn(max = 360.dp).aspectRatio(1f).clip(RoundedCornerShape(12.dp)), 900)
                    if (ph.tags.isNotBlank()) Text(ph.tags, fontSize = 12.sp)
                    if (confirm) Text("Eliminare questa foto dal sito? Si cancellano anteprima e originale. Non si può annullare.",
                        color = Pista.Red, fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                if (!confirm) TextButton(onClick = { confirm = true }) { Text("Elimina", color = Pista.Red) }
                else Button(onClick = {
                    cs.launch {
                        SiteApi.deletePhoto(ctx, scope, ph.file).onSuccess { vm.toast("Foto eliminata"); open = null; reload++ }
                            .onFailure { vm.toast(it.message ?: "Errore") }
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White)) { Text("Elimina definitivamente") }
            },
            dismissButton = {
                if (scope != SiteApi.PORTFOLIO && !confirm) TextButton(onClick = {
                    cs.launch {
                        SiteApi.updateGallery(ctx, scope, mapOf("cover" to ph.file)).onSuccess { vm.toast("Copertina impostata"); open = null }
                            .onFailure { vm.toast(it.message ?: "Errore") }
                    }
                }) { Text("Usa come copertina") }
                else TextButton(onClick = { open = null; confirm = false }) { Text("Annulla") }
            },
        )
    }
}

// ------------------------------------------------------------------ Richieste e atleti

@Composable
private fun RequestsPage(vm: MainViewModel) {
    val ctx = LocalContext.current
    val cs = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var requests by remember { mutableStateOf<List<SiteRequest>?>(null) }
    var athletes by remember { mutableStateOf<List<SiteAthlete>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        SiteApi.requests(ctx).onSuccess { requests = it }.onFailure { vm.toast(it.message ?: "Errore"); requests = emptyList() }
        SiteApi.athletes(ctx).onSuccess { athletes = it }.onFailure { athletes = emptyList() }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(tab == 0, { tab = 0 }, label = { Text("Richieste originali (${requests?.count { !it.read } ?: 0} nuove)") })
        FilterChip(tab == 1, { tab = 1 }, label = { Text("Atleti (${athletes?.size ?: 0})") })
    }
    if (tab == 0) {
        Text("Quando qualcuno chiede gli originali, il sito prova a mandargli il link via email. Per essere sicuro che arrivi, usa «Invia link» (WhatsApp, SMS…).",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = {
            cs.launch {
                SiteApi.mailTest(ctx).onSuccess { (ok, to) ->
                    vm.toast(if (ok) "Email di prova inviata a $to: controlla la posta (anche lo spam)" else "Il server non riesce a inviare email: usa «Invia link»")
                }.onFailure { vm.toast(it.message ?: "Errore") }
            }
        }) { Text("Prova invio email del sito") }
        val r = requests ?: return Loading()
        if (r.isEmpty()) Empty("Nessuna richiesta.")
        r.forEach { q ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(if (q.read) 0.dp else 2.dp, if (q.read) Color.Transparent else Pista.Red, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(q.name.ifBlank { q.email }, fontWeight = FontWeight.Black)
                if (q.email.isNotBlank()) Text(q.email, fontSize = 13.sp, color = Pista.Red)
                if (q.phone.isNotBlank()) Text("WhatsApp ${q.phone}", fontSize = 13.sp, color = Pista.Red)
                Text("${q.photos} foto · ${q.event} · ${itDateShort(q.date)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (q.message.isNotBlank()) Text(q.message, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        cs.launch {
                            SiteApi.requestLink(ctx, q.id, email = false).onSuccess { (url, _) ->
                                val first = q.name.trim().split(" ").firstOrNull().orEmpty()
                                val text = "Ciao${if (first.isNotBlank()) " $first" else ""}! Ecco le tue foto in alta qualità (${q.photos}): $url\nIl link scade tra 7 giorni. — Daniele de Ceglie"
                                val digits = q.phone.filter { it.isDigit() }
                                if (digits.length >= 10) runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW,
                                        Uri.parse("https://wa.me/$digits?text=" + Uri.encode(text))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                } else runCatching {
                                    ctx.startActivity(Intent.createChooser(
                                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                                        "Invia il link a ${q.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            }.onFailure { vm.toast(it.message ?: "Errore") }
                        }
                    }, colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White)) {
                        Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Invia link")
                    }
                    if (q.email.isNotBlank()) OutlinedButton(onClick = {
                        cs.launch {
                            SiteApi.requestLink(ctx, q.id, email = true).onSuccess { (_, sent) ->
                                vm.toast(if (sent == true) "Email rimandata a ${q.email}" else "Il server non è riuscito a mandare l'email: usa «Invia link»")
                            }.onFailure { vm.toast(it.message ?: "Errore") }
                        }
                    }) { Text("Rimanda email") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (q.email.isNotBlank()) OutlinedButton(onClick = {
                        runCatching {
                            ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + q.email))
                                .putExtra(Intent.EXTRA_SUBJECT, "Le tue foto").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }) { Icon(Icons.Rounded.Mail, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Scrivi") }
                    if (!q.read) TextButton(onClick = {
                        cs.launch { SiteApi.markRead(ctx, q.id).onSuccess { reload++ }.onFailure { vm.toast(it.message ?: "Errore") } }
                    }) { Text("Segna come letta") }
                }
            }
        }
    } else {
        val a = athletes ?: return Loading()
        if (a.isEmpty()) Empty("Nessun atleta iscritto.")
        a.groupBy { it.event }.forEach { (event, list) ->
            Section("$event (${list.size})") { list.forEach { AthleteRow(it, event) } }
        }
    }
}

// ------------------------------------------------------------------ Testi e contatti

private val TEXT_GROUPS = listOf(
    "Home" to listOf("home_kicker" to "Riga sopra il titolo", "home_title" to "Titolo (bianco)", "home_title_red" to "Titolo (rosso)", "home_lede" to "Presentazione"),
    "Chi sono" to listOf("about_lede" to "Presentazione", "about_how" to "Come mi muovo", "about_what" to "Cosa fotografo (una voce per riga)", "about_nonprofit" to "Senza scopo di lucro"),
    "Contatti" to listOf("contact_lede" to "Frase della pagina Contatti", "email" to "Email", "phone" to "Telefono / WhatsApp"),
    "Social" to listOf("instagram" to "Instagram (@nome o link)", "facebook" to "Facebook (nome pagina o link)", "tiktok" to "TikTok (@nome o link)"),
    "Supportami" to listOf("paypal" to "Link PayPal.me (vuoto = pulsante nascosto)"),
    "Piè di pagina" to listOf("disclaimer" to "Nota in fondo al sito"),
)

@Composable
private fun TextsPage(vm: MainViewModel, ui: UiState) {
    val ctx = LocalContext.current
    val cs = rememberCoroutineScope()
    var original by remember { mutableStateOf<Map<String, String>?>(null) }
    val values = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        SiteApi.texts(ctx).onSuccess { original = it; values.clear(); values.putAll(it) }.onFailure { vm.toast(it.message ?: "Errore") }
    }
    val orig = original ?: return Loading()
    val changed = values.filter { (k, v) -> orig[k] != v }
    TEXT_GROUPS.forEach { (group, fields) ->
        Section(group) {
            fields.forEach { (key, label) ->
                val multi = key in setOf("home_lede", "about_lede", "about_how", "about_what", "about_nonprofit", "contact_lede", "disclaimer")
                OutlinedTextField(
                    values[key].orEmpty(), { values[key] = it }, label = { Text(label) },
                    singleLine = !multi, minLines = if (multi) 2 else 1, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = when (key) {
                        "email" -> KeyboardType.Email; "phone" -> KeyboardType.Phone; "paypal", "instagram", "facebook", "tiktok" -> KeyboardType.Uri; else -> KeyboardType.Text
                    }),
                )
            }
            if (group == "Supportami") Text("Crea il link gratis nell'app PayPal (profilo → PayPal.me). È un gesto libero: non legarlo al download delle foto.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(
            enabled = !busy && changed.isNotEmpty(),
            onClick = {
                busy = true
                cs.launch {
                    SiteApi.saveTexts(ctx, changed).onSuccess { original = it; values.clear(); values.putAll(it); vm.toast("Sito aggiornato") }
                        .onFailure { vm.toast(it.message ?: "Errore") }
                    busy = false
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White),
        ) { Text(if (changed.isEmpty()) "NESSUNA MODIFICA" else "SALVA ${changed.size} MODIFICHE", fontWeight = FontWeight.Black) }
        TextButton(onClick = { open(ctx, siteBase(ui)) }) { Text("Vedi il sito") }
    }
    Text("Lascia un campo vuoto per tornare al testo predefinito.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// ------------------------------------------------------------------ Visite

@Composable
private fun MiniBars(values: List<Int>, modifier: Modifier, color: Color = Pista.Red) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    val bg = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val gap = 3f
        val w = (size.width - gap * (values.size - 1)) / values.size
        values.forEachIndexed { i, v ->
            val h = (size.height * v / max).coerceAtLeast(3f)
            drawRoundRect(if (v == 0) bg else color, Offset(i * (w + gap), size.height - h), Size(w, h), CornerRadius(3f, 3f))
        }
    }
}

private fun pageLabel(p: String) = when {
    p == "home" -> "Home"
    p == "eventi" -> "Eventi"
    p == "trova" -> "Trova le tue foto"
    p == "chi-sono" -> "Chi sono"
    p == "contatti" -> "Contatti"
    p == "portfolio" -> "Portfolio"
    p == "privacy" -> "Privacy"
    p.startsWith("evento:") -> "Galleria " + p.removePrefix("evento:").replace('-', ' ')
    else -> p
}

@Composable
private fun StatsPage(vm: MainViewModel) {
    val ctx = LocalContext.current
    var days by remember { mutableIntStateOf(30) }
    var s by remember { mutableStateOf<SiteStats?>(null) }
    LaunchedEffect(days) { s = null; SiteApi.stats(ctx, days).onSuccess { s = it }.onFailure { vm.toast(it.message ?: "Errore") } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(7, 30, 90).forEach { d -> FilterChip(days == d, { days = d }, label = { Text("$d giorni") }) }
    }
    val st = s ?: return Loading()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("OGGI" to st.todayVisitors, "7 GIORNI" to st.weekVisitors, "${days} GIORNI" to st.days.sumOf { it.visitors }).forEach { (l, v) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(12.dp)) {
                Text("$v", fontWeight = FontWeight.Black, fontSize = 28.sp)
                Text(l, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Section("Persone al giorno", "Visitatori unici; ${st.days.sumOf { it.views }} pagine viste in totale") {
        MiniBars(st.days.map { it.visitors }, Modifier.fillMaxWidth().height(120.dp))
        Row {
            Text(itDateShort(st.days.firstOrNull()?.date ?: ""), fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text("oggi", fontSize = 11.sp)
        }
    }
    val appViews = st.days.sumOf { it.app }
    if (appViews > 0) Text("$appViews visite dalla web app installata sul telefono.", fontSize = 13.sp)
    Section("Pagine più viste") {
        if (st.top.isEmpty()) Empty("Ancora nessun dato.")
        st.top.forEach { (p, n) ->
            Row(Modifier.fillMaxWidth()) {
                Text(pageLabel(p), modifier = Modifier.weight(1f), maxLines = 1)
                Text("$n", fontWeight = FontWeight.Bold)
            }
        }
    }
    Text("Conteggio anonimo senza cookie: bot esclusi, le tue visite da admin non contano.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
