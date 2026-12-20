package it.dd.watermark.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import it.dd.watermark.R
import it.dd.watermark.ui.MainActivity

object Notifications {
    const val CHANNEL_MONITOR = "monitor"
    const val ID_MONITOR = 1001
    const val CHANNEL_UPDATES = "updates"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MONITOR, "Monitoraggio foto", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Notifica permanente richiesta da Android per elaborare le nuove foto in background"
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_UPDATES, "Aggiornamenti app", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    fun monitor(ctx: Context, text: String, progress: Pair<Int, Int>? = null) =
        NotificationCompat.Builder(ctx, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_stat_dcd)
            .setContentTitle("DCD Watermark attivo")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(
                PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            .addAction(0, "Interrompi",
                PendingIntent.getService(ctx, 1, Intent(ctx, MonitorService::class.java).setAction(MonitorService.ACTION_STOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .apply { progress?.let { (d, t) -> setProgress(t, d, false) } }
            .build()
}
