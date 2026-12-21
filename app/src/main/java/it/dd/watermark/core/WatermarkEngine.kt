package it.dd.watermark.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import it.dd.watermark.data.Prefs
import it.dd.watermark.data.ProcessedStore
import it.dd.watermark.media.MediaImage
import it.dd.watermark.media.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class EngineState(
    val running: Boolean = false,
    val current: String? = null,
    val done: Int = 0,
    val total: Int = 0,
    val lastMessage: String? = null,
    val revision: Long = 0,
)

data class RunResult(val processed: Int, val deferred: Int)

/** Punto unico di elaborazione: un Mutex globale evita che servizio e worker lavorino sulla stessa foto. */
object WatermarkEngine {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(EngineState())
    val state: StateFlow<EngineState> = _state.asStateFlow()

    private var cachedLogo: Bitmap? = null
    private var cachedLogoStamp = 0L

    private const val FRESH_SECONDS = 2L

    fun notifyChanged() = _state.update { it.copy(revision = it.revision + 1) }

    /** Elabora le foto aggiunte agli album sorgente dopo l'ultima scansione. */
    suspend fun processNew(ctx: Context): RunResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val prefs = Prefs(ctx)
            if (prefs.lastScanSeconds == 0L) {
                prefs.lastScanSeconds = System.currentTimeMillis() / 1000
                return@withLock RunResult(0, 0)
            }
            val logo = logo(prefs) ?: return@withLock RunResult(0, 0)
            // Margine di 2 minuti: le copie dei duplicati sono comunque bloccate dal registro.
            val candidates = runCatching {
                MediaRepository.images(ctx, prefs.sourceBuckets, prefs.lastScanSeconds - 120)
            }.getOrDefault(emptyList())
            val nowSec = System.currentTimeMillis() / 1000
            var maxAdded = prefs.lastScanSeconds
            var deferred = 0
            val ready = candidates.filter { img ->
                val fresh = img.size <= 0 || img.dateAdded > nowSec - FRESH_SECONDS
                if (fresh) deferred++ else maxAdded = maxOf(maxAdded, img.dateAdded)
                !fresh
            }
            val processed = runList(ctx, ready, logo, prefs)
            prefs.lastScanSeconds = maxAdded
            RunResult(processed, deferred)
        }
    }

    suspend fun processUris(ctx: Context, uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val prefs = Prefs(ctx)
            val logo = logo(prefs) ?: return@withLock 0
            val items = uris.mapNotNull { runCatching { MediaRepository.resolve(ctx, it) }.getOrNull() }
            runList(ctx, items, logo, prefs)
        }
    }

    suspend fun processAlbums(ctx: Context, buckets: Set<String>): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val prefs = Prefs(ctx)
            val logo = logo(prefs) ?: return@withLock 0
            val done = ProcessedStore.get(ctx).doneKeys()
            val items = MediaRepository.images(ctx, buckets).filter { it.key !in done }
            runList(ctx, items, logo, prefs)
        }
    }

    /** Foto scelte e modificate a mano: ogni salvataggio crea una nuova copia. Restituisce le copie create. */
    suspend fun processEdited(ctx: Context, items: List<Pair<Uri, PhotoEdit>>, withLogo: Boolean): List<Uri?> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val prefs = Prefs(ctx)
                val logo = if (withLogo) logo(prefs) ?: return@withLock items.map { null } else null
                val store = ProcessedStore.get(ctx)
                val processor = PhotoProcessor(ctx)
                val out = ArrayList<Uri?>()
                _state.update { it.copy(running = true, done = 0, total = items.size) }
                try {
                    items.forEachIndexed { index, (uri, edit) ->
                        val img = runCatching { MediaRepository.resolve(ctx, uri) }.getOrNull()
                        _state.update { it.copy(current = img?.displayName, done = index) }
                        if (img == null) { out += null; return@forEachIndexed }
                        val key = "edit:${img.key}:${System.currentTimeMillis()}:$index"
                        store.tryClaim(key, img.displayName)
                        val r = try {
                            processor.process(img, prefs.config, logo, prefs.jpegQuality, prefs.outputAlbum, edit)
                        } catch (t: Throwable) {
                            ProcessResult.Failure(t.message ?: t.javaClass.simpleName)
                        }
                        when (r) {
                            is ProcessResult.Success -> { store.markDone(key, r.output.toString(), r.note); out += r.output }
                            is ProcessResult.Skipped -> { store.markDone(key, "", r.reason); out += null }
                            is ProcessResult.Failure -> {
                                store.markFailed(key, r.message); out += null
                                _state.update { it.copy(lastMessage = "${img.displayName}: errore – ${r.message}") }
                            }
                        }
                    }
                } finally {
                    _state.update { it.copy(running = false, current = null, done = items.size, revision = it.revision + 1) }
                }
                out
            }
        }

    private fun runList(ctx: Context, items: List<MediaImage>, logo: Bitmap, prefs: Prefs): Int {
        if (items.isEmpty()) return 0
        val store = ProcessedStore.get(ctx)
        val processor = PhotoProcessor(ctx)
        val cfg = prefs.config
        val quality = prefs.jpegQuality
        val album = prefs.outputAlbum
        val own = prefs.outputAlbums
        var ok = 0
        _state.update { it.copy(running = true, done = 0, total = items.size) }
        try {
            items.forEachIndexed { index, img ->
                _state.update { it.copy(current = img.displayName, done = index) }
                if (!Naming.isSupportedMime(img.mime) || Naming.isOwnOutput(img.relativePath, own)) return@forEachIndexed
                if (!store.tryClaim(img.key, img.displayName)) return@forEachIndexed
                val result = try {
                    processor.process(img, cfg, logo, quality, album)
                } catch (t: Throwable) {
                    ProcessResult.Failure(t.message ?: t.javaClass.simpleName)
                }
                when (result) {
                    is ProcessResult.Success -> {
                        ok++
                        store.markDone(img.key, result.output.toString(), result.note)
                        _state.update { it.copy(lastMessage = "${img.displayName}: salvata (${result.width}×${result.height})") }
                    }
                    is ProcessResult.Skipped -> store.markDone(img.key, "", result.reason)
                    is ProcessResult.Failure -> {
                        store.markFailed(img.key, result.message)
                        _state.update { it.copy(lastMessage = "${img.displayName}: errore – ${result.message}") }
                    }
                }
            }
        } finally {
            _state.update { it.copy(running = false, current = null, done = items.size, revision = it.revision + 1) }
        }
        return ok
    }

    private fun logo(prefs: Prefs): Bitmap? {
        val f = prefs.logoFile
        if (!f.exists()) {
            _state.update { it.copy(lastMessage = "Nessun logo importato: elaborazione sospesa") }
            return null
        }
        val stamp = f.path.hashCode().toLong() xor f.lastModified() xor f.length()
        if (cachedLogo == null || stamp != cachedLogoStamp) {
            cachedLogo = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            })
            cachedLogoStamp = stamp
        }
        return cachedLogo
    }
}
