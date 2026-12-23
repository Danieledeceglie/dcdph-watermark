package it.dd.watermark.media

import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import it.dd.watermark.core.Naming
import it.dd.watermark.data.Prefs
import it.dd.watermark.data.ProcessedStore
import kotlin.math.roundToInt

/**
 * Riordino della Galleria del telefono:
 * - le copie elaborate escono da DCIM e vanno in Pictures/DCD Watermark/<album>, separate dagli originali;
 * - delle copie ripetute della stessa foto (stesso taglio) resta solo la più recente, le altre vanno nel cestino.
 * Gli originali della fotocamera non vengono mai toccati.
 */
object GalleryTidy {

    data class Copy(
        val uri: Uri, val name: String, val path: String, val added: Long,
        val width: Int, val height: Int, val ownedByApp: Boolean,
    )

    data class Plan(val copies: Int, val toMove: List<Pair<Copy, String>>, val duplicates: List<Copy>) {
        val isEmpty get() = toMove.isEmpty() && duplicates.isEmpty()
    }

    private val COPY_NAME = Regex("""_DD(\s*\(\d+\))?\.(jpe?g|png)$""", RegexOption.IGNORE_CASE)

    /** Tutte le copie fatte dall'app (cartella nuova, vecchie cartelle in DCIM, file di proprietà dell'app). */
    fun copies(ctx: Context): List<Copy> {
        val own = Prefs(ctx).outputAlbums
        val out = ArrayList<Copy>()
        val proj = arrayOf(
            MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DATE_ADDED, MediaStore.Images.Media.WIDTH, MediaStore.Images.Media.HEIGHT,
            MediaStore.MediaColumns.OWNER_PACKAGE_NAME,
        )
        ctx.contentResolver.query(MediaRepository.collection, proj, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                val path = c.getString(2) ?: ""
                val owner = c.getString(6)
                val mine = owner == ctx.packageName
                val isCopy = Naming.isOwnOutput(path, own) || (mine && COPY_NAME.containsMatchIn(name))
                if (!isCopy || path.startsWith("DCIM/Camera", true)) continue
                out += Copy(ContentUris.withAppendedId(MediaRepository.collection, c.getLong(0)), name, path,
                    c.getLong(3), c.getInt(4), c.getInt(5), mine)
            }
        }
        return out
    }

    fun plan(ctx: Context): Plan {
        val all = copies(ctx)
        val sources = ProcessedStore.get(ctx).sourcesByOutput()
        val toMove = all.mapNotNull { c ->
            val target = Naming.relativePathFor(Naming.albumOf(c.path))
            if (c.path.trim('/').equals(target.trim('/'), true)) null else c to target
        }
        val dup = ArrayList<Copy>()
        all.groupBy { c ->
            val src = sources[c.uri.toString()] ?: ("name:" + COPY_NAME.replace(c.name, "_DD").lowercase())
            val ratio = if (c.width > 0 && c.height > 0) (c.width * 100.0 / c.height).roundToInt() else 0
            "$src|$ratio"
        }.values.forEach { group ->
            if (group.size > 1) dup += group.sortedByDescending { it.added }.drop(1)
        }
        val dupSet = dup.map { it.uri }.toSet()
        return Plan(all.size, toMove.filter { it.first.uri !in dupSet }, dup)
    }

    /** Sposta le copie; restituisce quelle che il sistema non ha lasciato spostare (file non creati da questa installazione). */
    fun move(ctx: Context, items: List<Pair<Copy, String>>): List<Pair<Copy, String>> {
        val failed = ArrayList<Pair<Copy, String>>()
        for (it in items) {
            val ok = runCatching {
                ctx.contentResolver.update(it.first.uri,
                    ContentValues().apply { put(MediaStore.Images.Media.RELATIVE_PATH, it.second) }, null, null) > 0
            }.getOrDefault(false)
            if (!ok) failed += it
        }
        return failed
    }

    /** Richiesta di sistema per poter modificare file non creati da questa installazione (Android 11+). */
    fun writeRequest(ctx: Context, uris: List<Uri>): PendingIntent? =
        if (Build.VERSION.SDK_INT >= 30 && uris.isNotEmpty()) MediaStore.createWriteRequest(ctx.contentResolver, uris) else null

    /** Richiesta di sistema per mettere i doppioni nel cestino (recuperabili per 30 giorni). */
    fun trashRequest(ctx: Context, uris: List<Uri>): PendingIntent? =
        if (Build.VERSION.SDK_INT >= 30 && uris.isNotEmpty()) MediaStore.createTrashRequest(ctx.contentResolver, uris, true) else null

    /** Android 10: elimina solo i doppioni creati dall'app. */
    fun deleteOwned(ctx: Context, items: List<Copy>): Int =
        items.count { c -> runCatching { ctx.contentResolver.delete(c.uri, null, null) > 0 }.getOrDefault(false) }

    /**
     * Dopo una nuova elaborazione: le copie precedenti della stessa foto con lo stesso taglio vanno nel cestino,
     * così rielaborare una foto la sostituisce invece di creare un doppione.
     */
    fun trashPrevious(ctx: Context, sourceKey: String, newOutput: Uri, width: Int, height: Int) {
        if (Build.VERSION.SDK_INT < 30) return
        val ratio = if (height > 0) (width * 100.0 / height).roundToInt() else return
        val prev = ProcessedStore.get(ctx).outputsForSource(sourceKey).filter { it != newOutput.toString() }
        for (u in prev) {
            val uri = Uri.parse(u)
            val dims = runCatching {
                ctx.contentResolver.query(uri, arrayOf(MediaStore.Images.Media.WIDTH, MediaStore.Images.Media.HEIGHT,
                    MediaStore.MediaColumns.OWNER_PACKAGE_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst() && c.getString(2) == ctx.packageName) c.getInt(0) to c.getInt(1) else null
                }
            }.getOrNull() ?: continue
            if (dims.second <= 0 || (dims.first * 100.0 / dims.second).roundToInt() != ratio) continue
            runCatching {
                ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 1) }, null, null)
            }
        }
    }
}
