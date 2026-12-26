package it.dd.watermark.publish

import android.content.Context
import it.dd.watermark.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Una cartella sul cloud per ogni evento del sito:
 * <Eventi>/<anno>/<AAAA-MM-GG Titolo>, così gli originali di ogni gara hanno il loro posto.
 */
object CloudEvents {

    /** Percorso della cartella dell'evento (senza la cartella principale). */
    fun folderFor(title: String, date: String): String {
        val clean = title.replace(Regex("[\\\\/:*?\"<>|]+"), " ").replace(Regex("\\s+"), " ").trim().take(80)
            .ifEmpty { "Evento" }
        val iso = Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(date.trim())
        return if (iso != null) "${iso.groupValues[1]}/${iso.value} $clean" else "Senza data/$clean"
    }

    fun pathFor(ctx: Context, title: String, date: String): String =
        "${Prefs(ctx).eventFoldersRoot}/${folderFor(title, date)}"

    /** Crea le cartelle mancanti; ritorna quante ne ha create. Non rifà quelle già create (anche se rinominate). */
    suspend fun sync(ctx: Context, events: List<Triple<String, String, String>>, force: Boolean = false): Int =
        withContext(Dispatchers.IO) {
            val prefs = Prefs(ctx)
            if ((!prefs.eventFolders && !force) || !CloudFolder.configured(ctx)) return@withContext 0
            val done = prefs.eventFoldersDone.toMutableSet()
            var made = 0
            for ((slug, title, date) in events) {
                if (slug.isBlank() || (!force && slug in done)) continue
                if (CloudFolder.ensureDir(ctx, pathFor(ctx, title, date))) {
                    if (slug !in done) made++
                    done += slug
                }
            }
            prefs.eventFoldersDone = done
            made
        }
}
