package it.dd.watermark.core

object Naming {
    const val DEFAULT_ALBUM = "DCD Watermark"
    const val LEGACY_ALBUM = "DD Watermark"
    private const val MAX_ALBUM_LENGTH = 50
    private val forbidden = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
    const val SOFTWARE_TAG = "DCD Watermark"
    private val markers = listOf(SOFTWARE_TAG, "DD Watermark")

    /** true se il tag EXIF Software indica una copia già prodotta da questa app (anche versioni precedenti). */
    fun isMarked(software: String?): Boolean = software != null && markers.any { software.startsWith(it) }
    const val SUFFIX = "_DD"

    private val supported = setOf("image/jpeg", "image/jpg", "image/heic", "image/heif", "image/png", "image/webp")

    fun isSupportedMime(mime: String?): Boolean = mime?.lowercase() in supported

    fun outputMime(sourceMime: String?): String =
        if (sourceMime?.lowercase() == "image/png") "image/png" else "image/jpeg"

    fun outputName(sourceName: String, sourceMime: String?, hint: String = ""): String {
        val base = sourceName.substringBeforeLast('.', sourceName).ifBlank { "foto" }
        val ext = if (outputMime(sourceMime) == "image/png") "png" else "jpg"
        return "$base${if (hint.isBlank()) "" else "_$hint"}$SUFFIX.$ext"
    }

    /** Nome album valido per una cartella: niente caratteri vietati, spazi compattati, non vuoto. */
    fun sanitizeAlbum(name: String?): String {
        val clean = (name ?: "").replace(forbidden, " ").replace(Regex("\\s+"), " ").trim().trim('.').trim()
        return clean.take(MAX_ALBUM_LENGTH).trim().ifEmpty { DEFAULT_ALBUM }
    }

    /** Cartella che raccoglie tutte le copie elaborate, separate dagli originali della fotocamera. */
    const val OUTPUT_ROOT = "Pictures/DCD Watermark"

    /** Pictures/DCD Watermark/ per l'album predefinito, Pictures/DCD Watermark/<album>/ per gli altri. */
    fun relativePathFor(album: String): String {
        val a = sanitizeAlbum(album)
        return if (a.equals(DEFAULT_ALBUM, true) || a.equals(LEGACY_ALBUM, true)) "$OUTPUT_ROOT/" else "$OUTPUT_ROOT/$a/"
    }

    /** Percorso usato fino alla versione 1.14 (una cartella per album dentro DCIM). */
    fun legacyPathFor(album: String): String = "DCIM/${sanitizeAlbum(album)}/"

    /** Nome dell'album ricavato dal percorso di una copia (nuovo o vecchio schema). */
    fun albumOf(relativePath: String?): String {
        val p = relativePath?.trim('/') ?: return DEFAULT_ALBUM
        return if (p.startsWith(OUTPUT_ROOT, true)) p.drop(OUTPUT_ROOT.length).trim('/').ifBlank { DEFAULT_ALBUM }
        else p.substringAfterLast('/').ifBlank { DEFAULT_ALBUM }
    }

    /** true se il percorso è uno degli album in cui l'app salva (attuale o usati in passato). */
    fun isOwnOutput(relativePath: String?, outputAlbums: Collection<String>): Boolean {
        val p = relativePath?.trim('/') ?: return false
        if (p.equals(OUTPUT_ROOT, true) || p.startsWith("$OUTPUT_ROOT/", true)) return true
        return outputAlbums.any { p.equals(legacyPathFor(it).trim('/'), ignoreCase = true) }
    }

    /** Chiave stabile anche se MediaStore riassegna l'ID (reindicizzazione, ripristino, selettore foto). */
    fun sourceKey(displayName: String, size: Long, dateTaken: Long): String = "$displayName|$size|$dateTaken"
}
