package it.dd.watermark.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import it.dd.watermark.data.Prefs

/** Riattiva il monitoraggio dopo il riavvio o l'aggiornamento dell'app (richiede "Avvio automatico" su HyperOS). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!Prefs(context).monitoringEnabled) return
        ScanWorkers.schedule(context)
        MonitorService.start(context)
    }
}
