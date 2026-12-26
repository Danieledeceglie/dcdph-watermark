package it.dd.watermark.publish

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import it.dd.watermark.data.Prefs

/**
 * Cartella cloud scelta con il selettore di Android (Storage Access Framework).
 * Con l'app ufficiale Nextcloud installata, le sue cartelle compaiono nel selettore:
 * l'app scrive lì e il caricamento su Aruba Drive lo fa l'app Nextcloud con la sua connessione.
 */
object CloudFolder {

    fun uri(ctx: Context): Uri? = Prefs(ctx).cloudTree.takeIf { it.isNotBlank() }?.let(Uri::parse)

    fun configured(ctx: Context): Boolean = uri(ctx)?.let { root(ctx) != null } ?: false

    /** Salva la cartella scelta e tiene il permesso anche dopo il riavvio. */
    fun set(ctx: Context, tree: Uri) {
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(tree,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        Prefs(ctx).cloudTree = tree.toString()
    }

    fun clear(ctx: Context) {
        uri(ctx)?.let { u ->
            runCatching { ctx.contentResolver.releasePersistableUriPermission(u,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        }
        Prefs(ctx).cloudTree = ""
    }

    private fun root(ctx: Context): DocumentFile? =
        uri(ctx)?.let { DocumentFile.fromTreeUri(ctx, it) }?.takeIf { runCatching { it.canWrite() }.getOrDefault(false) }

    /** Nome leggibile della cartella scelta, per l'interfaccia. */
    fun label(ctx: Context): String = runCatching { root(ctx)?.name }.getOrNull().orEmpty()

    private fun sub(parent: DocumentFile, path: String): DocumentFile? {
        var dir = parent
        for (part in path.split('/').map { it.trim() }.filter { it.isNotEmpty() }) {
            dir = dir.findFile(part)?.takeIf { it.isDirectory } ?: dir.createDirectory(part) ?: return null
        }
        return dir
    }

    private fun displayName(ctx: Context, photo: Uri): String =
        runCatching {
            ctx.contentResolver.query(photo, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "foto-${System.currentTimeMillis()}.jpg"

    /** Copia la foto in <cartella scelta>/<path>; se c'è già un file con lo stesso nome non lo duplica. */
    fun upload(ctx: Context, photo: Uri, path: String): Result<String> = runCatching {
        val base = root(ctx) ?: error("cartella cloud non disponibile: sceglila di nuovo in Impostazioni")
        val dir = sub(base, path) ?: error("non riesco a creare la cartella $path")
        val name = displayName(ctx, photo)
        if (dir.findFile(name) == null) {
            val out = dir.createFile("image/jpeg", name) ?: error("non riesco a creare $name")
            ctx.contentResolver.openOutputStream(out.uri, "w")!!.use { o ->
                ctx.contentResolver.openInputStream(photo)!!.use { it.copyTo(o, 1 shl 16) }
            }
        }
        "${path.trim('/')}/$name"
    }

    /** Crea (se manca) la sottocartella <path>; true se esiste alla fine. */
    fun ensureDir(ctx: Context, path: String): Boolean = runCatching {
        val base = root(ctx) ?: return false
        sub(base, path) != null
    }.getOrDefault(false)

    /** Rinomina una sottocartella (es. il giorno rinominato con il nome della gara). */
    fun rename(ctx: Context, path: String, newName: String): Boolean = runCatching {
        val base = root(ctx) ?: return false
        var dir: DocumentFile = base
        for (part in path.split('/').filter { it.isNotBlank() }) dir = dir.findFile(part) ?: return false
        dir.renameTo(newName)
    }.getOrDefault(false)
}
