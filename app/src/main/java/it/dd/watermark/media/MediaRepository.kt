package it.dd.watermark.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import it.dd.watermark.core.Naming
import it.dd.watermark.data.Prefs

data class MediaImage(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val mime: String?,
    val size: Long,
    val dateTaken: Long,
    val dateAdded: Long,
    val bucketId: String?,
    val relativePath: String?,
) {
    val key: String get() = Naming.sourceKey(displayName, size, dateTaken)
}

data class Album(val bucketId: String, val name: String, val relativePath: String, val count: Int, val latest: Uri?)

object MediaRepository {
    val collection: Uri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)

    private val projection = arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DISPLAY_NAME,
        MediaStore.Images.Media.MIME_TYPE,
        MediaStore.Images.Media.SIZE,
        MediaStore.Images.Media.DATE_TAKEN,
        MediaStore.Images.Media.DATE_ADDED,
        MediaStore.Images.Media.BUCKET_ID,
        MediaStore.Images.Media.RELATIVE_PATH,
    )

    /** Elenco album (cartelle) con foto; esclude l'album di output dell'app. */
    fun albums(ctx: Context): List<Album> {
        data class Acc(val name: String, val path: String, var count: Int, var latest: Uri?, var latestAdded: Long)
        val map = LinkedHashMap<String, Acc>()
        val own = Prefs(ctx).outputAlbums
        ctx.contentResolver.query(
            collection,
            arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.BUCKET_ID,
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME, MediaStore.Images.Media.RELATIVE_PATH,
                MediaStore.Images.Media.DATE_ADDED),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val path = c.getString(3) ?: ""
                if (Naming.isOwnOutput(path, own)) continue
                val bucket = c.getLong(1).toString()
                val added = c.getLong(4)
                val acc = map.getOrPut(bucket) { Acc(c.getString(2) ?: path.trim('/'), path, 0, null, -1) }
                acc.count++
                if (added > acc.latestAdded) {
                    acc.latestAdded = added
                    acc.latest = ContentUris.withAppendedId(collection, c.getLong(0))
                }
            }
        }
        return map.map { (id, a) -> Album(id, a.name, a.path, a.count, a.latest) }
            .sortedWith(compareByDescending<Album> { it.relativePath.startsWith("DCIM/Camera", true) }.thenByDescending { it.count })
    }

    /** Foto degli album indicati, opzionalmente aggiunte dopo [addedAfterSec]; ordine cronologico. */
    fun images(ctx: Context, bucketIds: Set<String>, addedAfterSec: Long? = null): List<MediaImage> {
        if (bucketIds.isEmpty()) return emptyList()
        val sel = StringBuilder("${MediaStore.Images.Media.BUCKET_ID} IN (${bucketIds.joinToString(",") { "?" }})")
        val args = ArrayList<String>(bucketIds)
        if (addedAfterSec != null) {
            sel.append(" AND ${MediaStore.Images.Media.DATE_ADDED} > ?")
            args += addedAfterSec.toString()
        }
        return query(ctx, sel.toString(), args.toTypedArray(), "${MediaStore.Images.Media.DATE_ADDED} ASC")
            .filter { !Naming.isOwnOutput(it.relativePath, Prefs(ctx).outputAlbums) }
    }

    fun byId(ctx: Context, id: Long): MediaImage? =
        query(ctx, "${MediaStore.Images.Media._ID}=?", arrayOf(id.toString()), null).firstOrNull()

    /**
     * Converte un URI qualsiasi (es. dal selettore foto di sistema) nell'elemento MediaStore corrispondente,
     * così da poter leggere gli EXIF completi (GPS incluso). Se non trovato, usa l'URI così com'è.
     */
    fun resolve(ctx: Context, uri: Uri): MediaImage? {
        if (uri.authority == MediaStore.AUTHORITY && uri.pathSegments.none { it == "picker" }) {
            runCatching { ContentUris.parseId(uri) }.getOrNull()?.let { id -> byId(ctx, id)?.let { return it } }
        }
        var name: String? = null
        var size = -1L
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { c -> if (c.moveToFirst()) { name = c.getString(0); size = c.getLong(1) } }
        val n = name ?: return null
        query(ctx, "${MediaStore.Images.Media.DISPLAY_NAME}=? AND ${MediaStore.Images.Media.SIZE}=?",
            arrayOf(n, size.toString()), "${MediaStore.Images.Media.DATE_ADDED} DESC").firstOrNull()?.let { return it }
        return MediaImage(-1, uri, n, ctx.contentResolver.getType(uri), size, 0, 0, null, null)
    }

    private fun query(ctx: Context, sel: String?, args: Array<String>?, order: String?): List<MediaImage> {
        val out = ArrayList<MediaImage>()
        ctx.contentResolver.query(collection, projection, sel, args, order)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                out += MediaImage(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    displayName = c.getString(1) ?: "foto_$id",
                    mime = c.getString(2),
                    size = c.getLong(3),
                    dateTaken = c.getLong(4),
                    dateAdded = c.getLong(5),
                    bucketId = c.getLong(6).toString(),
                    relativePath = c.getString(7),
                )
            }
        }
        return out
    }
}
