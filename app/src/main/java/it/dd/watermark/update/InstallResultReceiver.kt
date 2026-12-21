package it.dd.watermark.update

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import it.dd.watermark.R
import it.dd.watermark.service.Notifications

/** Riceve l'esito dell'installazione. Se Android chiede conferma, la mostra (o notifica se l'app è in background). */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                // Non si apre da qui (sfondo): la mostra l'app in primo piano, o la notifica.
                Updater.setState(UpdateState.NeedsConfirm(confirm))
                notifyConfirm(context, confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.setState(UpdateState.UpToDate)
            else -> Updater.fallbackToManual(context,
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "installazione annullata")
        }
    }

    private fun notifyConfirm(ctx: Context, confirm: Intent) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        val pi = PendingIntent.getActivity(ctx, 7, confirm, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        NotificationManagerCompat.from(ctx).notify(2002,
            NotificationCompat.Builder(ctx, Notifications.CHANNEL_UPDATES)
                .setSmallIcon(R.drawable.ic_stat_dcd)
                .setContentTitle("Aggiornamento DCD Watermark pronto")
                .setContentText("Tocca per installare la nuova versione")
                .setContentIntent(pi).setAutoCancel(true).build())
    }
}
