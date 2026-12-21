package it.dd.watermark.core

import java.net.URLEncoder

/** Costruzione degli indirizzi per sito e WebDAV. Pura, testata su JVM. */
object Endpoints {
    /** Accetta "www.sito.it/galleria", "https://sito.it/galleria/" o l'URL completo di upload.php. */
    fun siteUpload(input: String): String? {
        var s = input.trim()
        if (s.isEmpty()) return null
        if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "https://$s"
        if (s.substringAfter("://").substringBefore('/').isBlank()) return null
        if (s.endsWith(".php", true)) return s
        return s.trimEnd('/') + "/upload.php"
    }

    fun siteGallery(input: String): String? = siteUpload(input)?.substringBeforeLast('/')?.plus("/")

    private fun seg(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** Cartella WebDAV: base + percorso (anche con sottocartelle "Foto/DCD"), ogni parte codificata. */
    fun davFolder(base: String, folder: String): String {
        var b = base.trim()
        if (!b.startsWith("http://", true) && !b.startsWith("https://", true)) b = "https://$b"
        val parts = folder.split('/').map { it.trim() }.filter { it.isNotEmpty() && it != "." && it != ".." }
        return b.trimEnd('/') + "/" + parts.joinToString("/") { seg(it) } + if (parts.isEmpty()) "" else "/"
    }

    /** Tutte le cartelle intermedie da creare, dalla più esterna. */
    fun davFolderChain(base: String, folder: String): List<String> {
        val parts = folder.split('/').map { it.trim() }.filter { it.isNotEmpty() && it != "." && it != ".." }
        return parts.indices.map { i -> davFolder(base, parts.subList(0, i + 1).joinToString("/")) }
    }

    fun davFile(base: String, folder: String, name: String) = davFolder(base, folder) + seg(name)
}
