package it.dd.watermark.core

object Naming {
    const val OUTPUT_ALBUM = "DD Watermark"
    const val OUTPUT_RELATIVE_PATH = "DCIM/$OUTPUT_ALBUM/"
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

    fun isOwnOutput(relativePath: String?): Boolean =
        relativePath?.trim('/')?.equals(OUTPUT_RELATIVE_PATH.trim('/'), ignoreCase = true) == true

    /** Chiave stabile anche se MediaStore riassegna l'ID (reindicizzazione, ripristino, selettore foto). */
    fun sourceKey(displayName: String, size: Long, dateTaken: Long): String = "$displayName|$size|$dateTaken"
}
