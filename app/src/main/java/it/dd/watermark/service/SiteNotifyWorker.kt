package it.dd.watermark.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import it.dd.watermark.R
import it.dd.watermark.data.Prefs
import it.dd.watermark.publish.SiteApi
import it.dd.watermark.ui.MainActivity
import java.util.concurrent.TimeUnit

/**
 * Ogni 15 minuti (con rete) controlla il sito: nuova richiesta di originali o nuovo messaggio → notifica.
 * Al primo controllo memorizza solo quello che c'è già, senza notificare il passato.
 */
class SiteNotifyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val p = Prefs(applicationContext)
        if (!p.siteNotify || p.siteToken.length < 32) return Result.success()
        val n = SiteApi.notifyCheck(applicationContext).getOrNull() ?: return Result.success()
        val seenR = p.siteSeenRequests
        val seenM = p.siteSeenMessages
        val first = seenR.isEmpty() && seenM.isEmpty() && !p.siteNotifyPrimed
        val newR = n.requests.filter { it.first !in seenR }
        val newM = n.messages.filter { it.first !in seenM }
        p.siteSeenRequests = (seenR + n.requests.map { it.first }).toList().takeLast(200).toSet()
        p.siteSeenMessages = (seenM + n.messages.map { it.first }).toList().takeLast(200).toSet()
        p.siteNotifyPrimed = true
        if (first) return Result.success()
        if (newR.isNotEmpty()) show(applicationContext, ID_REQ,
            if (newR.size == 1) "Nuova richiesta di originali" else "${newR.size} nuove richieste di originali",
            newR.joinToString("\n") { it.second } + if (n.pending > 0) "\n${n.pending} da inviare" else "")
        if (newM.isNotEmpty()) show(applicationContext, ID_MSG,
            if (newM.size == 1) "Nuovo messaggio dal sito" else "${newM.size} nuovi messaggi dal sito",
            newM.joinToString("\n") { it.second })
        return Result.success()
    }

    companion object {
        const val CHANNEL = "site"
        private const val ID_REQ = 2101
        private const val ID_MSG = 2102
        const val EXTRA_OPEN = "open_site_requests"
        /** Tocco sulla notifica: apri Il mio sito → Richieste. */
        val openRequests = kotlinx.coroutines.flow.MutableStateFlow(false)

        fun schedule(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                "dcd_site_notify", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SiteNotifyWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            )
        }

        fun cancel(ctx: Context) = WorkManager.getInstance(ctx).cancelUniqueWork("dcd_site_notify")

        private fun show(ctx: Context, id: Int, title: String, text: String) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Sito: richieste e messaggi", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Avvisi quando qualcuno chiede gli originali o scrive dal modulo Contatti"
            })
            val open = PendingIntent.getActivity(ctx, id,
                Intent(ctx, MainActivity::class.java).putExtra(EXTRA_OPEN, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notif = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_dcd)
                .setContentTitle(title)
                .setContentText(text.lineSequence().firstOrNull().orEmpty())
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            runCatching { NotificationManagerCompat.from(ctx).notify(id, notif) }
        }
    }
}
