package it.dd.watermark.service

import android.content.Context
import android.provider.MediaStore
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import it.dd.watermark.core.WatermarkEngine
import it.dd.watermark.data.Prefs
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Rete di sicurezza se HyperOS chiude il servizio:
 *  - un job JobScheduler con trigger sul contenuto MediaStore (risveglia l'app quando arriva una foto);
 *  - un controllo periodico ogni 15 minuti (minimo consentito da Android).
 * Entrambi tentano anche di riavviare il servizio in primo piano.
 */
class ScanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val prefs = Prefs(applicationContext)
        if (!prefs.monitoringEnabled) return Result.success()
        runCatching { WatermarkEngine.processNew(applicationContext) }
        if (tags.contains(TAG_CONTENT)) ScanWorkers.scheduleContentTrigger(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    companion object { const val TAG_CONTENT = "content" }
}

object ScanWorkers {
    private const val CONTENT = "dd_content_trigger"
    private const val PERIODIC = "dd_periodic_scan"

    fun schedule(ctx: Context) {
        scheduleContentTrigger(ctx, ExistingWorkPolicy.KEEP)
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ScanWorker>(15, TimeUnit.MINUTES).build()
        )
    }

    fun scheduleContentTrigger(ctx: Context, policy: ExistingWorkPolicy) {
        val constraints = Constraints.Builder()
            .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
            .setTriggerContentUpdateDelay(Duration.ofSeconds(3))
            .setTriggerContentMaxDelay(Duration.ofSeconds(20))
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            CONTENT, policy,
            OneTimeWorkRequestBuilder<ScanWorker>().setConstraints(constraints).addTag(ScanWorker.TAG_CONTENT).build()
        )
    }

    fun cancel(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork(CONTENT)
        WorkManager.getInstance(ctx).cancelUniqueWork(PERIODIC)
    }
}
