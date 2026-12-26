package it.dd.watermark.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.dd.watermark.core.PhotoEdit
import it.dd.watermark.core.PhotoTags
import it.dd.watermark.core.TagLists
import it.dd.watermark.core.FigurinaSpec
import it.dd.watermark.core.FigurinaClub
import it.dd.watermark.core.TextStamp
import it.dd.watermark.core.ProcessResult
import it.dd.watermark.core.WatermarkConfig
import it.dd.watermark.core.WatermarkEngine
import it.dd.watermark.data.LogEntry
import it.dd.watermark.data.Prefs
import it.dd.watermark.data.ProcessedStore
import it.dd.watermark.data.ThemeMode
import it.dd.watermark.media.Album
import it.dd.watermark.media.MediaRepository
import it.dd.watermark.service.MonitorService
import it.dd.watermark.service.ScanWorkers
import it.dd.watermark.share.WhatsAppShare
import it.dd.watermark.publish.NewGallery
import it.dd.watermark.publish.CloudEvents
import it.dd.watermark.publish.CloudFolder
import it.dd.watermark.publish.Publisher
import it.dd.watermark.publish.SiteEvent
import it.dd.watermark.update.UpdateState
import it.dd.watermark.update.UpdateWorker
import it.dd.watermark.update.Updater
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

data class SiteSettings(val url: String = "", val token: String = "", val maxSide: Int = 0) {
    val configured get() = url.isNotBlank() && token.length >= 32
}

data class DriveSettings(val url: String = "", val user: String = "", val pass: String = "", val folder: String = "DCD Watermark") {
    val configured get() = url.isNotBlank() && user.isNotBlank() && pass.isNotBlank()
}

data class AlbumUi(val album: Album, val pending: Int)

data class LogoItem(val name: String, val thumb: ImageBitmap, val hasAlpha: Boolean, val width: Int, val height: Int)

data class UiState(
    val config: WatermarkConfig = WatermarkConfig(),
    val logo: ImageBitmap? = null,
    val logoHasAlpha: Boolean = true,
    val logos: List<LogoItem> = emptyList(),
    val activeLogo: String? = null,
    val preview: ImageBitmap? = null,
    val monitoring: Boolean = false,
    val sources: Set<String> = emptySet(),
    val albums: List<AlbumUi> = emptyList(),
    val processedCount: Int = 0,
    val recentOutputs: List<Uri> = emptyList(),
    val tags: Map<String, Pair<String, String?>> = emptyMap(),
    /** output_uri -> (sul sito, sul Drive) */
    val published: Map<String, Pair<Boolean, Boolean>> = emptyMap(),
    val site: SiteSettings = SiteSettings(),
    val siteEvents: List<SiteEvent> = emptyList(),
    val editor: EditorSession? = null,
    val tagLists: TagLists = TagLists(),
    /** Collegamento ricevuto da link, in attesa di conferma: (sito, token). */
    val pendingConnect: Pair<String, String>? = null,
    val drive: DriveSettings = DriveSettings(),
    val log: List<LogEntry> = emptyList(),
    val jpegQuality: Int = 95,
    val outputAlbum: String = "",
    val autoUpdate: Boolean = true,
    val theme: ThemeMode = ThemeMode.DARK,
    val onboardingDone: Boolean = true,
    val message: String? = null,
)

enum class ItemState { DA_FARE, IN_SALVATAGGIO, SALVATA, ERRORE }

/** Una foto nella sezione Elabora. logo null = senza logo. */
data class EditItem(
    val uri: Uri,
    val edit: PhotoEdit = PhotoEdit(),
    val tags: PhotoTags = PhotoTags(),
    val logo: String? = null,
    val cfg: WatermarkConfig = WatermarkConfig(),
    val text: TextStamp = TextStamp(),
    val figurina: Boolean = false,
    val club: FigurinaClub = FigurinaClub.PAOLO_SASSO,
    val slogan: Boolean = true,
    val time: String = "",
    val date: String = "",
    val position: String = "",
    val place: String = "",
    val tagsTouched: Boolean = false,
    val state: ItemState = ItemState.DA_FARE,
    val output: Uri? = null,
    val error: String? = null,
)

fun EditItem.figurinaSpec() = FigurinaSpec(figurina, club, tags.athlete, tags.race, time, date, slogan, position, place)

enum class EditorStep { EDIT, DONE }

/** Sezione "Elabora": per ogni foto modifiche, tag, logo; poi la successiva. */
data class EditorSession(
    val items: List<EditItem>,
    val index: Int = 0,
    val step: EditorStep = EditorStep.EDIT,
    /** Aperta dall'area Figurine: ogni foto parte già come figurina 4:5. */
    val figurine: Boolean = false,
) {
    val current get() = items[index.coerceIn(0, items.lastIndex)]
    val isLast get() = index >= items.lastIndex
    val saved get() = items.mapNotNull { it.output }
    val pending get() = items.count { it.state == ItemState.IN_SALVATAGGIO }
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    private val prefs = Prefs(ctx)
    private val store = ProcessedStore.get(ctx)
    private val _ui = MutableStateFlow(
        UiState(config = prefs.config, monitoring = prefs.monitoringEnabled, sources = prefs.sourceBuckets,
            jpegQuality = prefs.jpegQuality, theme = prefs.themeMode, onboardingDone = prefs.onboardingDone, outputAlbum = prefs.outputAlbum, autoUpdate = prefs.autoUpdate,
            site = SiteSettings(prefs.siteUrl, prefs.siteToken, prefs.siteMaxSide),
            drive = DriveSettings(prefs.driveUrl, prefs.driveUser, prefs.drivePass, prefs.driveFolder),
            tagLists = prefs.tagLists)
    )
    val ui: StateFlow<UiState> = _ui.asStateFlow()
    private var hasMediaPermission = false

    init {
        viewModelScope.launch { loadLogo() }
        // Prima volta: riempie gli elenchi dei tag con quelli già usati nelle foto.
        if (prefs.tagLists == TagLists()) viewModelScope.launch {
            val learned = withContext(Dispatchers.IO) {
                runCatching { store.fullTags().values.fold(TagLists()) { l, t -> l.learn(t) } }.getOrDefault(TagLists())
            }
            if (learned != TagLists()) updateTagLists { learned }
        }
        viewModelScope.launch {
            WatermarkEngine.state.distinctUntilChangedBy { it.revision }.collect { refreshStats() }
        }
    }

    fun onPermissionsChanged(granted: Boolean) {
        hasMediaPermission = granted
        if (granted) refreshAlbums()
    }

    fun refreshAlbums() = viewModelScope.launch {
        if (!hasMediaPermission) return@launch
        val (albums, firstInit) = withContext(Dispatchers.IO) {
            val list = MediaRepository.albums(ctx)
            val done = store.doneKeys()
            var init = false
            if (!prefs.bucketsInitialized) {
                // Prima esecuzione: seleziona automaticamente l'album della fotocamera (DCIM/Camera).
                prefs.sourceBuckets = list.filter { it.relativePath.startsWith("DCIM/Camera", true) }.map { it.bucketId }.toSet()
                prefs.bucketsInitialized = true
                init = true
            }
            list.map { a ->
                val pending = MediaRepository.images(ctx, setOf(a.bucketId)).count { it.key !in done }
                AlbumUi(a, pending)
            } to init
        }
        _ui.update { it.copy(albums = albums, sources = prefs.sourceBuckets) }
        if (firstInit || _ui.value.preview == null) loadLatestPreview()
    }

    private fun refreshStats() = viewModelScope.launch {
        val (count, log, recent) = withContext(Dispatchers.IO) {
            Triple(store.countDone(), store.recent(), store.recentOutputs(30).map(Uri::parse))
        }
        val (tags, published) = withContext(Dispatchers.IO) { store.tags() to store.publishState() }
        _ui.update { it.copy(processedCount = count, log = log, recentOutputs = recent, tags = tags, published = published) }
    }

    fun updateConfig(cfg: WatermarkConfig) {
        prefs.config = cfg
        _ui.update { it.copy(config = cfg) }
    }

    fun importLogo(uri: Uri) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                check(opts.outWidth > 0) { "file non leggibile come immagine" }
                val raw = queryName(uri)?.substringBeforeLast('.') ?: "logo"
                val base = raw.replace(Regex("[^A-Za-z0-9 _.-]"), "_").take(40).ifBlank { "logo" }
                var name = "$base.png"
                var i = 2
                while (java.io.File(prefs.logosDir, name).exists()) name = "$base ${i++}.png"
                java.io.File(prefs.logosDir, name).writeBytes(bytes)
                prefs.activeLogo = name
                name
            }
        }
        loadLogo()
        val err = result.exceptionOrNull()?.message
        toast(err?.let { "Logo non importato: $it" }
            ?: if (_ui.value.logoHasAlpha) "Logo importato e selezionato"
            else "Logo importato, ma non ha trasparenza: comparirà con sfondo pieno")
    }

    fun selectLogo(name: String) = viewModelScope.launch {
        prefs.activeLogo = name
        loadLogo()
    }

    fun deleteLogo(name: String) = viewModelScope.launch {
        withContext(Dispatchers.IO) { java.io.File(prefs.logosDir, name).delete() }
        if (prefs.activeLogo == name) prefs.activeLogo = prefs.logoNames().firstOrNull()
        loadLogo()
    }

    private fun queryName(uri: Uri): String? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    private suspend fun loadLogo() {
        val items = withContext(Dispatchers.IO) {
            prefs.logoNames().mapNotNull { n ->
                val f = java.io.File(prefs.logosDir, n)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, bounds)
                decodeScaled(Uri.fromFile(f), 800)?.let { LogoItem(n, it.asImageBitmap(), it.hasAlpha(), bounds.outWidth, bounds.outHeight) }
            }
        }
        val active = items.firstOrNull { it.name == prefs.activeLogo }
        _ui.update { it.copy(logos = items, activeLogo = active?.name, logo = active?.thumb, logoHasAlpha = active?.hasAlpha ?: true) }
    }

    fun setPreviewPhoto(uri: Uri) = viewModelScope.launch {
        val bmp = withContext(Dispatchers.IO) { decodeScaled(uri, 1600) }
        _ui.update { it.copy(preview = bmp?.asImageBitmap()) }
    }

    private fun loadLatestPreview() {
        val latest = _ui.value.albums.firstOrNull { it.album.bucketId in prefs.sourceBuckets }?.album?.latest
            ?: _ui.value.albums.firstOrNull()?.album?.latest
        latest?.let { setPreviewPhoto(it) }
    }

    private fun decodeScaled(uri: Uri, maxSide: Int): Bitmap? = runCatching {
        val src = if (uri.scheme == "file") ImageDecoder.createSource(java.io.File(uri.path!!))
        else ImageDecoder.createSource(ctx.contentResolver, uri)
        ImageDecoder.decodeBitmap(src) { d, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val scale = max(w, h).toFloat() / maxSide
            if (scale > 1f) d.setTargetSize((w / scale).toInt().coerceAtLeast(1), (h / scale).toInt().coerceAtLeast(1))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }.getOrNull()

    /** Album creati da Canon Camera Connect (foto arrivate dalla reflex via Wi-Fi/Bluetooth). */
    fun canonAlbums(): List<AlbumUi> = _ui.value.albums.filter {
        Regex("canon|camera ?connect|\\beos\\b", RegexOption.IGNORE_CASE).containsMatchIn(it.album.relativePath + " " + it.album.name)
    }

    /** Aggiunge gli album Canon a quelli controllati dall'automatico; restituisce quanti sono. */
    fun addCanonSources(): Int {
        val canon = canonAlbums().map { it.album.bucketId }
        if (canon.isEmpty()) return 0
        prefs.sourceBuckets = prefs.sourceBuckets + canon
        _ui.update { it.copy(sources = prefs.sourceBuckets) }
        return canon.size
    }

    fun toggleSource(bucketId: String) {
        val s = prefs.sourceBuckets.toMutableSet()
        if (!s.add(bucketId)) s.remove(bucketId)
        prefs.sourceBuckets = s
        _ui.update { it.copy(sources = s) }
    }

    /** @return false se il servizio non è stato avviato (es. avvio negato dal sistema). */
    fun setMonitoring(enabled: Boolean): Boolean {
        prefs.monitoringEnabled = enabled
        _ui.update { it.copy(monitoring = enabled) }
        return if (enabled) {
            // Si parte da adesso: le foto esistenti si elaborano dalla scheda "Elabora".
            prefs.lastScanSeconds = System.currentTimeMillis() / 1000
            ScanWorkers.schedule(ctx)
            MonitorService.start(ctx)
        } else {
            ScanWorkers.cancel(ctx)
            MonitorService.stop(ctx)
            true
        }
    }

    fun processUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        MonitorService.batchUris(ctx, uris)
        toast("Elaborazione di ${uris.size} foto avviata")
    }

    fun processAlbum(bucketId: String) {
        MonitorService.batchAlbums(ctx, setOf(bucketId))
        toast("Elaborazione album avviata")
    }

    fun clearHistory() = viewModelScope.launch {
        withContext(Dispatchers.IO) { store.clear() }
        WatermarkEngine.notifyChanged()
        refreshAlbums()
        toast("Storico azzerato: le foto potranno essere rielaborate")
    }

    fun setOutputAlbum(name: String) {
        prefs.outputAlbum = name
        _ui.update { it.copy(outputAlbum = prefs.outputAlbum, autoUpdate = prefs.autoUpdate,
            site = SiteSettings(prefs.siteUrl, prefs.siteToken, prefs.siteMaxSide),
            drive = DriveSettings(prefs.driveUrl, prefs.driveUser, prefs.drivePass, prefs.driveFolder)) }
        toast("Le nuove copie andranno nell'album \"${prefs.outputAlbum}\" (${it.dd.watermark.core.Naming.relativePathFor(prefs.outputAlbum).trimEnd('/')})")
        refreshAlbums()
    }

    /** Controllo all'apertura dell'app: se c'è una versione nuova e l'installazione è consentita, la installa. */
    fun checkUpdates(manual: Boolean) = viewModelScope.launch {
        if (!manual && !prefs.autoUpdate) return@launch
        val info = Updater.check()
        if (info != null && (manual || Updater.canInstall(ctx))) {
            if (Updater.canInstall(ctx)) Updater.downloadAndInstall(ctx, info)
            else toast("Versione ${info.version} disponibile: consenti a DCD Watermark di installare app")
        } else if (manual && info == null) {
            val s = Updater.state.value
            toast(if (s is UpdateState.Error) "Controllo non riuscito: ${s.message}" else "Hai già l'ultima versione")
        }
    }

    fun setAutoUpdate(v: Boolean) {
        prefs.autoUpdate = v
        _ui.update { it.copy(autoUpdate = v) }
        if (v) UpdateWorker.schedule(ctx)
        else WorkManager.getInstance(ctx).cancelUniqueWork("dcd_update_check")
    }

    /** Salva il soggetto (registro + EXIF) e restituisce l'intent per inviare la foto su WhatsApp. */
    suspend fun tagAndShare(photo: Uri, subject: String, phone: String?, caption: String): android.content.Intent {
        val s = subject.trim()
        if (s.isNotEmpty()) withContext(Dispatchers.IO) {
            store.setTag(photo.toString(), s, phone)
            WhatsAppShare.writeSubject(ctx, photo, s)
        }
        refreshStats()
        return WhatsAppShare.buildIntent(ctx, photo, caption, phone)
    }

    // ---------------------------------------------------------------- Sito e Aruba Drive

    fun saveSite(s: SiteSettings) {
        prefs.siteUrl = s.url; prefs.siteToken = s.token; prefs.siteMaxSide = s.maxSide
        _ui.update { it.copy(site = SiteSettings(prefs.siteUrl, prefs.siteToken, prefs.siteMaxSide)) }
    }

    fun saveDrive(d: DriveSettings) {
        prefs.driveUrl = d.url; prefs.driveUser = d.user; prefs.drivePass = d.pass; prefs.driveFolder = d.folder
        _ui.update { it.copy(drive = DriveSettings(prefs.driveUrl, prefs.driveUser, prefs.drivePass, prefs.driveFolder)) }
    }

    fun testSite() = viewModelScope.launch {
        toast("Verifico il sito…")
        toast(Publisher.pingSite(ctx).fold({ it }, { "Sito: ${it.message}" }))
    }

    fun testDrive() = viewModelScope.launch {
        toast("Verifico Aruba Drive…")
        toast(Publisher.pingDrive(ctx).fold({ it }, { "Drive: ${it.message}" }))
    }

    fun loadSiteEvents() = viewModelScope.launch {
        if (!_ui.value.site.configured) return@launch
        Publisher.siteEvents(ctx).onSuccess { list ->
            _ui.update { it.copy(siteEvents = list) }
            syncEventFolders(list.map { Triple(it.slug, it.title, it.date) })
        }
            .onFailure { toast("Eventi del sito: ${it.message}") }
    }

    /** Crea una galleria evento sul sito; in caso di successo aggiorna l'elenco. */
    suspend fun createGallery(title: String, date: String, password: String, partner: String): Result<NewGallery> {
        val r = Publisher.createEvent(ctx, title.trim(), date.trim(), password.trim(), partner.trim())
        r.onSuccess { g ->
            _ui.update { it.copy(siteEvents = listOf(g.event) + it.siteEvents) }
            syncEventFolders(listOf(Triple(g.event.slug, g.event.title, g.event.date)))
        }
        return r
    }

    /** Scarica l'elenco eventi dal sito e poi esegue [then] con (slug, titolo, data). */
    fun loadSiteEventsThen(then: (List<Triple<String, String, String>>) -> Unit) = viewModelScope.launch {
        if (!_ui.value.site.configured) { toast("Collega prima il sito"); return@launch }
        Publisher.siteEvents(ctx).onSuccess { list -> then(list.map { Triple(it.slug, it.title, it.date) }) }
            .onFailure { toast("Eventi del sito: ${it.message}") }
    }

    /** Crea sul cloud la cartella degli eventi nuovi (Eventi/anno/data titolo). */
    fun syncEventFolders(events: List<Triple<String, String, String>>, force: Boolean = false) = viewModelScope.launch {
        val n = CloudEvents.sync(ctx, events, force)
        if (n == 1) toast("Creata la cartella dell'evento su Nextcloud")
        else if (n > 1) toast("Create $n cartelle evento su Nextcloud")
        else if (force) toast(if (CloudFolder.configured(ctx)) "Cartelle evento già presenti" else "Scegli prima la cartella Nextcloud")
    }

    /** Collegamento dal pulsante "Collega l'app" dell'area admin (link dcdwatermark://connect). */
    fun connectFromLink(site: String?, token: String?) {
        if (site.isNullOrBlank() || token.isNullOrBlank()) return
        // Non si salva nulla finché l'utente non conferma: un link altrui non può cambiare il sito di destinazione.
        _ui.update { it.copy(pendingConnect = site to token) }
    }

    fun confirmConnect(accept: Boolean) {
        val p = _ui.value.pendingConnect ?: return
        _ui.update { it.copy(pendingConnect = null) }
        if (!accept) return
        saveSite(SiteSettings(p.first, p.second, prefs.siteMaxSide))
        testSite()
        loadSiteEvents()
    }

    /** Pubblica nel Portfolio (eventSlug null) o in un evento; salva anche il soggetto. */
    suspend fun publishSite(photo: Uri, eventSlug: String?, subject: String, caption: String): String {
        if (subject.isNotBlank()) withContext(Dispatchers.IO) { store.setTag(photo.toString(), subject.trim(), null) }
        val r = Publisher.publishToSite(ctx, photo, eventSlug, subject.trim(), caption)
        r.getOrNull()?.let { page -> withContext(Dispatchers.IO) { store.markPublished(photo.toString(), siteUrl = page) } }
        refreshStats()
        val where = eventSlug?.let { s -> _ui.value.siteEvents.firstOrNull { it.slug == s }?.title ?: s } ?: "Portfolio"
        return r.fold({ "Pubblicata in: $where" }, { "Sito: ${it.message}" })
    }

    suspend fun saveToDrive(photo: Uri): String {
        val r = Publisher.saveToDrive(ctx, photo)
        if (r.isSuccess) withContext(Dispatchers.IO) { store.markPublished(photo.toString(), drive = true) }
        refreshStats()
        return r.fold({ "Salvata su Aruba Drive: $it" }, { "Drive: ${it.message}" })
    }

    /** Riapre il primo avvio guidato (dalla Home, se manca qualcosa per attivare il watermark). */
    fun restartOnboarding() {
        prefs.onboardingDone = false
        _ui.update { it.copy(onboardingDone = false) }
    }

    fun finishOnboarding(activate: Boolean) {
        prefs.onboardingDone = true
        _ui.update { it.copy(onboardingDone = true) }
        if (activate && !setMonitoring(true)) toast("Android ha impedito l'avvio del servizio: riprova dalla Home")
    }

    fun setQuality(q: Int) { prefs.jpegQuality = q; _ui.update { it.copy(jpegQuality = q) } }
    fun setTheme(t: ThemeMode) { prefs.themeMode = t; _ui.update { it.copy(theme = t) } }
    fun toast(msg: String?) = _ui.update { it.copy(message = msg) }

    // ------------------------------------------------------------ Elabora: modifiche, tag, logo, salvataggio

    private fun editor(f: (EditorSession) -> EditorSession) = _ui.update { u -> u.copy(editor = u.editor?.let(f)) }

    private fun editItem(i: Int, f: (EditItem) -> EditItem) = editor { s ->
        s.copy(items = s.items.mapIndexed { j, it -> if (j == i) f(it) else it })
    }

    fun startEditor(uris: List<Uri>, figurine: Boolean = false) {
        if (uris.isEmpty()) return
        val base = PhotoTags(album = if (figurine) "Figurine" else prefs.outputAlbum)
        val logo = if (figurine) null else _ui.value.activeLogo
        val cfg = _ui.value.config
        val edit = if (figurine) PhotoEdit(aspect = it.dd.watermark.core.CropAspect.FIGURINA) else PhotoEdit()
        val items = uris.distinct().map { u -> EditItem(u, edit = edit, tags = base, logo = logo, cfg = cfg, figurina = figurine) }
        _ui.update { it.copy(editor = EditorSession(items, figurine = figurine)) }
    }

    fun closeEditor() = _ui.update { it.copy(editor = null) }

    fun editorSelect(i: Int) = editor { it.copy(index = i.coerceIn(0, it.items.lastIndex), step = EditorStep.EDIT) }

    fun editorStep(step: EditorStep) = editor { it.copy(step = step) }

    /** Modifica la foto corrente; la dimensione d'uscita vale per tutte. */
    fun updateEdit(edit: PhotoEdit) = editor { s ->
        s.copy(items = s.items.mapIndexed { i, it ->
            when {
                i == s.index -> it.copy(edit = edit)
                it.edit.maxSide != edit.maxSide -> it.copy(edit = it.edit.copy(maxSide = edit.maxSide))
                else -> it
            }
        })
    }

    /** Copia luce, colore e nitidezza della foto corrente su tutte quelle non ancora salvate. */
    fun applyLookToAll() = editor { s ->
        val e = s.current.edit
        s.copy(items = s.items.map { if (it.state == ItemState.DA_FARE) it.copy(edit = it.edit.withLookOf(e)) else it })
    }

    fun updateTags(t: PhotoTags) = editor { s ->
        s.copy(items = s.items.mapIndexed { i, it -> if (i == s.index) it.copy(tags = t, tagsTouched = true) else it })
    }

    fun setItemLogo(name: String?) = editor { s ->
        s.copy(items = s.items.mapIndexed { i, it -> if (i == s.index) it.copy(logo = name) else it })
    }

    /** Salva la foto corrente (in sottofondo) e passa alla successiva, portandosi dietro album, società e gara. */
    fun saveAndNext() {
        val s = _ui.value.editor ?: return
        val i = s.index
        val item = s.items[i]
        if (item.state != ItemState.SALVATA && item.state != ItemState.IN_SALVATAGGIO) saveItem(i, item)
        editor { cur ->
            if (cur.isLast) cur.copy(step = EditorStep.DONE)
            else {
                val next = cur.items[i + 1]
                val carried = if (next.tagsTouched) next else next.copy(
                    tags = next.tags.copy(album = item.tags.album, team = item.tags.team, race = item.tags.race, event = item.tags.event),
                    logo = item.logo, cfg = item.cfg, text = item.text, figurina = item.figurina, club = item.club, slogan = item.slogan, date = item.date, place = item.place,
                )
                cur.copy(index = i + 1, items = cur.items.mapIndexed { j, it -> if (j == i + 1) carried else it })
            }
        }
    }

    private fun saveItem(i: Int, item: EditItem) {
        editItem(i) { it.copy(state = ItemState.IN_SALVATAGGIO, error = null) }
        viewModelScope.launch {
            val job = WatermarkEngine.EditJob(item.uri, item.edit, item.tags, item.tags.album, item.logo, item.cfg, item.text,
                item.figurinaSpec())
            updateTagLists { it.learn(item.tags) }
            when (val r = WatermarkEngine.processEdited(ctx, job)) {
                is ProcessResult.Success -> {
                    withContext(Dispatchers.IO) { store.setTags(r.output.toString(), item.tags) }
                    editItem(i) { it.copy(state = ItemState.SALVATA, output = r.output) }
                }
                is ProcessResult.Failure -> editItem(i) { it.copy(state = ItemState.ERRORE, error = r.message) }
                is ProcessResult.Skipped -> editItem(i) { it.copy(state = ItemState.ERRORE, error = r.reason) }
            }
            refreshStats()
        }
    }

    /** Logo e testo della foto corrente (dimensione, posizione, trasparenza…). */
    fun setItemCfg(cfg: WatermarkConfig) = editor { s ->
        s.copy(items = s.items.mapIndexed { i, it -> if (i == s.index) it.copy(cfg = cfg) else it })
    }

    fun setItemText(t: TextStamp) = editor { s ->
        s.copy(items = s.items.mapIndexed { i, it -> if (i == s.index) it.copy(text = t) else it })
    }

    /** Usa logo e impostazioni della foto corrente per tutte le altre non ancora salvate. */
    fun applyLogoToAll() = editor { s ->
        val c = s.current
        s.copy(items = s.items.map { if (it.state == ItemState.DA_FARE) it.copy(logo = c.logo, cfg = c.cfg, text = c.text, figurina = c.figurina, club = c.club, slogan = c.slogan, date = c.date) else it })
    }

    /** Modalità figurina Polisportiva Paolo Sasso per la foto corrente. */
    fun updateItem(f: (EditItem) -> EditItem) = editor { s ->
        s.copy(items = s.items.mapIndexed { i, it -> if (i == s.index) f(it) else it })
    }

    fun updateTagLists(f: (TagLists) -> TagLists) {
        val l = f(_ui.value.tagLists)
        prefs.tagLists = l
        _ui.update { it.copy(tagLists = l) }
    }

    /** Riprova le foto non salvate. */
    fun retryFailed() {
        _ui.value.editor?.items?.forEachIndexed { i, it -> if (it.state == ItemState.ERRORE) saveItem(i, it) }
    }

}
