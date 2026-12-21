package it.dd.watermark.core

import java.net.URLEncoder

/** Costruzione degli indirizzi per sito e WebDAV. Pura, testata su JVM. */
object Endpoints {
    /** Indirizzo dell'API del sito a partire da "www.sito.it", "https://sito.it/" o dall'URL completo. */
    fun siteApi(input: String): String? {
        var s = input.trim()
        if (s.isEmpty()) return null
        if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "https://$s"
        val host = s.substringAfter("://").substringBefore('/')
        if (host.isBlank() || !host.contains('.')) return null
        if (s.endsWith(".php", true)) return s
        return s.substringBefore("://") + "://" + host + "/api/dcd-app.php"
    }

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
