package it.dd.watermark.core

object Naming {
    const val DEFAULT_ALBUM = "DD Watermark"
    private const val MAX_ALBUM_LENGTH = 50
    private val forbidden = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
    const val SOFTWARE_TAG = "DD Watermark"
    const val SUFFIX = "_DD"

    private val supported = setOf("image/jpeg", "image/jpg", "image/heic", "image/heif", "image/png", "image/webp")

    fun isSupportedMime(mime: String?): Boolean = mime?.lowercase() in supported

    fun outputMime(sourceMime: String?): String =
        if (sourceMime?.lowercase() == "image/png") "image/png" else "image/jpeg"

    fun outputName(sourceName: String, sourceMime: String?): String {
        val base = sourceName.substringBeforeLast('.', sourceName).ifBlank { "foto" }
        val ext = if (outputMime(sourceMime) == "image/png") "png" else "jpg"
        return "$base$SUFFIX.$ext"
    }

    /** Nome album valido per una cartella: niente caratteri vietati, spazi compattati, non vuoto. */
    fun sanitizeAlbum(name: String?): String {
        val clean = (name ?: "").replace(forbidden, " ").replace(Regex("\\s+"), " ").trim().trim('.').trim()
        return clean.take(MAX_ALBUM_LENGTH).trim().ifEmpty { DEFAULT_ALBUM }
    }

    fun relativePathFor(album: String): String = "DCIM/${sanitizeAlbum(album)}/"

    /** true se il percorso è uno degli album in cui l'app salva (attuale o usati in passato). */
    fun isOwnOutput(relativePath: String?, outputAlbums: Collection<String>): Boolean {
        val p = relativePath?.trim('/') ?: return false
        return outputAlbums.any { p.equals(relativePathFor(it).trim('/'), ignoreCase = true) }
    }

    /** Chiave stabile anche se MediaStore riassegna l'ID (reindicizzazione, ripristino, selettore foto). */
    fun sourceKey(displayName: String, size: Long, dateTaken: Long): String = "$displayName|$size|$dateTaken"
}
