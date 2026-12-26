package it.dd.watermark

import android.app.Application
import it.dd.watermark.data.Prefs
import it.dd.watermark.service.Notifications
import it.dd.watermark.service.ScanWorkers
import it.dd.watermark.update.UpdateWorker

class DDApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        seedBundledLogos()
        if (Prefs(this).monitoringEnabled) ScanWorkers.schedule(this)
        if (Prefs(this).autoUpdate) runCatching { UpdateWorker.schedule(this) }
        if (Prefs(this).siteNotify && Prefs(this).siteToken.length >= 32) runCatching { it.dd.watermark.service.SiteNotifyWorker.schedule(this) }
    }

    /** Copia i loghi inclusi nell'APK (assets/logos) nella libreria, una volta per versione del pacchetto loghi. */
    private fun seedBundledLogos() {
        val prefs = Prefs(this)
        if (prefs.seededLogosVersion >= BUNDLED_LOGOS_VERSION) return
        runCatching {
            assets.list("logos")?.filter { it.endsWith(".png", true) }?.forEach { name ->
                val dest = java.io.File(prefs.logosDir, name)
                if (!dest.exists()) assets.open("logos/$name").use { i -> dest.outputStream().use { i.copyTo(it) } }
            }
        }
        if (prefs.activeLogo == null || !prefs.logoFile.exists()) prefs.activeLogo = prefs.logoNames().firstOrNull()
        prefs.seededLogosVersion = BUNDLED_LOGOS_VERSION
    }

    companion object { const val BUNDLED_LOGOS_VERSION = 1 }
}
