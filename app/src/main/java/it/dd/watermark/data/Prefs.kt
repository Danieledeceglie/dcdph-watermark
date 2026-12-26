package it.dd.watermark.data

import android.content.Context
import it.dd.watermark.core.Anchor
import it.dd.watermark.core.LogoColor
import it.dd.watermark.core.Placement
import it.dd.watermark.core.Naming
import it.dd.watermark.core.WatermarkConfig
import java.io.File

enum class ThemeMode(val label: String) { SYSTEM("Sistema"), LIGHT("Chiaro"), DARK("Scuro") }

class Prefs(context: Context) {
    private val app = context.applicationContext
    private val sp = app.getSharedPreferences("dd_prefs", Context.MODE_PRIVATE)

    /** Libreria loghi: tutti i PNG importati o preinstallati. */
    val logosDir: File get() = File(app.filesDir, "logos").apply { mkdirs() }

    var activeLogo: String?
        get() = sp.getString("active_logo", null)
        set(v) = sp.edit().putString("active_logo", v).apply()

    /** Logo attualmente applicato alle foto (il file può non esistere se non ne è stato scelto nessuno). */
    val logoFile: File get() = File(logosDir, activeLogo ?: "__nessuno__")

    fun logoNames(): List<String> =
        logosDir.listFiles { f -> f.isFile && f.name.endsWith(".png", true) }?.map { it.name }?.sorted() ?: emptyList()

    var seededLogosVersion: Int
        get() = sp.getInt("seeded_logos", 0)
        set(v) = sp.edit().putInt("seeded_logos", v).apply()

    var config: WatermarkConfig
        get() = WatermarkConfig(
            anchor = runCatching { Anchor.valueOf(sp.getString("anchor", null)!!) }.getOrDefault(Anchor.BOTTOM_RIGHT),
            sizePercent = sp.getFloat("size", 20f),
            opacity = sp.getFloat("opacity", 0.85f),
            marginPercent = sp.getFloat("margin", 3f),
            placement = runCatching { Placement.valueOf(sp.getString("placement", null)!!) }.getOrDefault(Placement.SINGLE),
            patternSizePercent = sp.getFloat("pattern_size", 12f),
            density = sp.getInt("density", 3),
            color = runCatching { LogoColor.valueOf(sp.getString("logo_color", null)!!) }.getOrDefault(LogoColor.AUTO),
        )
        set(v) {
            sp.edit().putString("anchor", v.anchor.name).putFloat("size", v.sizePercent)
                .putFloat("opacity", v.opacity).putFloat("margin", v.marginPercent).putString("logo_color", v.color.name)
                .putString("placement", v.placement.name).putFloat("pattern_size", v.patternSizePercent)
                .putInt("density", v.density).apply()
        }

    var monitoringEnabled: Boolean
        get() = sp.getBoolean("monitoring", false)
        set(v) = sp.edit().putBoolean("monitoring", v).apply()

    /** bucket_id MediaStore degli album sorgente (fotocamera Xiaomi, cartelle di trasferimento della reflex...). */
    var sourceBuckets: Set<String>
        get() = sp.getStringSet("buckets", emptySet())!!.toSet()
        set(v) = sp.edit().putStringSet("buckets", v).apply()

    var bucketsInitialized: Boolean
        get() = sp.getBoolean("buckets_init", false)
        set(v) = sp.edit().putBoolean("buckets_init", v).apply()

    /** Ultimo DATE_ADDED (secondi) già esaminato dal monitoraggio. */
    var lastScanSeconds: Long
        get() = sp.getLong("last_scan", 0L)
        set(v) = sp.edit().putLong("last_scan", v).apply()

    /** Elenchi per i menu a tendina dei tag (società, album, atleti, gare). */
    var tagLists: it.dd.watermark.core.TagLists
        get() = it.dd.watermark.core.TagLists.decode(sp.getString("tag_lists", null))
        set(v) = sp.edit().putString("tag_lists", v.encode()).apply()

    /** Album (cartella in Pictures/DCD Watermark) in cui salvare le copie con il logo. */
    var outputAlbum: String
        get() = Naming.sanitizeAlbum(sp.getString("output_album", null))
        set(v) {
            val old = outputAlbum
            val new = Naming.sanitizeAlbum(v)
            sp.edit().putString("output_album", new)
                .putStringSet("past_albums", sp.getStringSet("past_albums", emptySet())!! + old).apply()
        }

    /** Album attuale e precedenti: esclusi sempre dalle sorgenti per non rielaborare le copie. */
    val outputAlbums: Set<String>
        get() = sp.getStringSet("past_albums", emptySet())!! + outputAlbum + Naming.DEFAULT_ALBUM + Naming.LEGACY_ALBUM

    var autoUpdate: Boolean
        get() = sp.getBoolean("auto_update", true)
        set(v) = sp.edit().putBoolean("auto_update", v).apply()

    // ---- Galleria del sito (upload.php) e Aruba Drive (WebDAV). Restano nella memoria privata dell'app.
    var siteUrl: String
        get() = sp.getString("site_url", "https://www.danieledeceglie.it") ?: ""
        set(v) = sp.edit().putString("site_url", v.trim()).apply()
    var siteToken: String
        get() = sp.getString("site_token", "") ?: ""
        set(v) = sp.edit().putString("site_token", v.trim()).apply()
    /** Lato lungo delle foto inviate alle gallerie evento (0 = risoluzione piena). Il Portfolio usa sempre 2560. */
    var siteMaxSide: Int
        get() = sp.getInt("event_max_side", 0)
        set(v) = sp.edit().putInt("event_max_side", v).apply()
    var driveUrl: String
        get() = sp.getString("drive_url", "") ?: ""
        set(v) = sp.edit().putString("drive_url", v.trim()).apply()
    var driveUser: String
        get() = sp.getString("drive_user", "") ?: ""
        set(v) = sp.edit().putString("drive_user", v.trim()).apply()
    var drivePass: String
        get() = sp.getString("drive_pass", "") ?: ""
        set(v) = sp.edit().putString("drive_pass", v).apply()
    var driveFolder: String
        get() = sp.getString("drive_folder", "DCD Watermark") ?: "DCD Watermark"
        set(v) = sp.edit().putString("drive_folder", v.trim().ifEmpty { "DCD Watermark" }).apply()

    /** Cartella cloud scelta con il selettore di Android (es. una cartella dell'app Nextcloud). */
    var cloudTree: String
        get() = sp.getString("cloud_tree", "") ?: ""
        set(v) = sp.edit().putString("cloud_tree", v).apply()

    /** Originali importati dalla reflex: copiali anche sul cloud (Nextcloud / Aruba Drive). */
    var cameraCloud: Boolean
        get() = sp.getBoolean("camera_cloud", true)
        set(v) = sp.edit().putBoolean("camera_cloud", v).apply()
    /** Dopo il caricamento su Nextcloud l'originale della reflex viene tolto dal telefono (resta solo sul cloud). */
    var cameraCloudFreeSpace: Boolean
        get() = sp.getBoolean("camera_cloud_free", false)
        set(v) = sp.edit().putBoolean("camera_cloud_free", v).apply()
    var cameraCloudWifiOnly: Boolean
        get() = sp.getBoolean("camera_cloud_wifi", true)
        set(v) = sp.edit().putBoolean("camera_cloud_wifi", v).apply()
    /** Cartella sul cloud per gli originali della reflex; dentro, una sottocartella per giorno (o nome scelto). */
    var cameraCloudFolder: String
        get() = sp.getString("camera_cloud_folder", "Foto reflex") ?: "Foto reflex"
        set(v) = sp.edit().putString("camera_cloud_folder", v.trim().trim('/').ifEmpty { "Foto reflex" }).apply()

    /** Per ogni evento del sito crea una cartella sul cloud (Nextcloud / Aruba Drive). */
    var eventFolders: Boolean
        get() = sp.getBoolean("event_folders", true)
        set(v) = sp.edit().putBoolean("event_folders", v).apply()
    /** Cartella principale degli eventi sul cloud: dentro <anno>/<data titolo>. */
    var eventFoldersRoot: String
        get() = sp.getString("event_folders_root", "Eventi") ?: "Eventi"
        set(v) = sp.edit().putString("event_folders_root", v.trim().trim('/').ifEmpty { "Eventi" }).apply()
    /** Eventi per cui la cartella è già stata creata (slug). */
    var eventFoldersDone: Set<String>
        get() = sp.getStringSet("event_folders_done", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("event_folders_done", v).apply()

    /** Notifiche per nuove richieste di originali e messaggi dal sito. */
    var siteNotify: Boolean
        get() = sp.getBoolean("site_notify", true)
        set(v) = sp.edit().putBoolean("site_notify", v).apply()
    var siteNotifyPrimed: Boolean
        get() = sp.getBoolean("site_notify_primed", false)
        set(v) = sp.edit().putBoolean("site_notify_primed", v).apply()
    var siteSeenRequests: Set<String>
        get() = sp.getStringSet("site_seen_req", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("site_seen_req", v).apply()
    var siteSeenMessages: Set<String>
        get() = sp.getStringSet("site_seen_msg", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("site_seen_msg", v).apply()

    /** Primo avvio guidato completato. */
    var onboardingDone: Boolean
        get() = sp.getBoolean("onboarding_done", false)
        set(v) = sp.edit().putBoolean("onboarding_done", v).apply()

    var jpegQuality: Int
        get() = sp.getInt("jpeg_quality", 95)
        set(v) = sp.edit().putInt("jpeg_quality", v.coerceIn(70, 100)).apply()

    var themeMode: ThemeMode
        get() = runCatching { ThemeMode.valueOf(sp.getString("theme", null)!!) }.getOrDefault(ThemeMode.DARK)
        set(v) = sp.edit().putString("theme", v.name).apply()
}
