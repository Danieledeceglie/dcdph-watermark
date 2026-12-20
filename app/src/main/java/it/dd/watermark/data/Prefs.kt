package it.dd.watermark.data

import android.content.Context
import it.dd.watermark.core.Anchor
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
        )
        set(v) {
            sp.edit().putString("anchor", v.anchor.name).putFloat("size", v.sizePercent)
                .putFloat("opacity", v.opacity).putFloat("margin", v.marginPercent).apply()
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

    var jpegQuality: Int
        get() = sp.getInt("jpeg_quality", 95)
        set(v) = sp.edit().putInt("jpeg_quality", v.coerceIn(70, 100)).apply()

    var themeMode: ThemeMode
        get() = runCatching { ThemeMode.valueOf(sp.getString("theme", null)!!) }.getOrDefault(ThemeMode.SYSTEM)
        set(v) = sp.edit().putString("theme", v.name).apply()
}
