package it.dd.watermark.service

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import it.dd.watermark.data.Prefs
import it.dd.watermark.publish.Publisher
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.TimeUnit

/**
 * Copia sul cloud (Nextcloud / Aruba Drive) gli originali importati dalla reflex, in
 * <cartella cloud>/<nome della cartella sul telefono>: se la cartella viene rinominata,
 * le foto ancora in coda vanno già nel nome nuovo. Riprende da solo se manca la rete.
 */
class CameraCloudWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val p = Prefs(ctx)
        if (!Publisher.davConfigured(ctx)) return Result.success()
        var failed = false
        for (u in CameraCloud.queue(ctx)) {
            val uri = Uri.parse(u)
            val row = runCatching {
                ctx.contentResolver.query(uri, arrayOf(MediaStore.Images.Media.RELATIVE_PATH, MediaStore.Images.Media.DATE_TAKEN), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) (c.getString(0) ?: "") to c.getLong(1) else null }
            }.getOrNull()
            if (row == null) { CameraCloud.done(ctx, u); continue } // foto cancellata dal telefono
            val day = CameraCloud.dayFolder(row.first, row.second)
            val target = "${p.cameraCloudFolder}/$day"
            val r = if (it.dd.watermark.publish.CloudFolder.configured(ctx)) it.dd.watermark.publish.CloudFolder.upload(ctx, uri, target)
            else Publisher.uploadToDav(ctx, uri, target)
            if (r.isSuccess) {
                CameraCloud.done(ctx, u)
                // Solo per i file creati dall'app importando dalla reflex, e solo se l'hai scelto.
                if (p.cameraCloudFreeSpace && row.first.startsWith("DCIM/", true)) runCatching { ctx.contentResolver.delete(uri, null, null) }
            } else failed = true
        }
        return if (failed && runAttemptCount < 8) Result.retry() else Result.success()
    }
}

object CameraCloud {
    private const val WORK = "dd_camera_cloud"
    val pending = MutableStateFlow(0)

    private fun sp(ctx: Context) = ctx.getSharedPreferences("usb_camera", Context.MODE_PRIVATE)

    fun queue(ctx: Context): List<String> = (sp(ctx).getStringSet("cloud_queue", emptySet()) ?: emptySet()).toList()

    @Synchronized
    fun done(ctx: Context, uri: String) {
        val q = (sp(ctx).getStringSet("cloud_queue", emptySet()) ?: emptySet()) - uri
        sp(ctx).edit().putStringSet("cloud_queue", q).apply()
        pending.value = q.size
    }

    @Synchronized
    fun enqueue(ctx: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val q = (sp(ctx).getStringSet("cloud_queue", emptySet()) ?: emptySet()) + uris.map { it.toString() }
        sp(ctx).edit().putStringSet("cloud_queue", q).apply()
        pending.value = q.size
        start(ctx)
    }

    fun start(ctx: Context) {
        val wifi = Prefs(ctx).cameraCloudWifiOnly
        val req = OneTimeWorkRequestBuilder<CameraCloudWorker>()
            .setConstraints(Constraints.Builder()
                .setRequiredNetworkType(if (wifi) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    fun refresh(ctx: Context) { pending.value = queue(ctx).size }

    /**
     * Cartella del giorno sul cloud: il nome della cartella sul telefono (DCIM/<fotocamera>/<giorno o nome gara>/),
     * oppure la data di scatto se la foto non è in una cartella per giorno.
     */
    fun dayFolder(relativePath: String, taken: Long): String {
        val parts = relativePath.trim('/').split('/').filter { it.isNotBlank() }
        if (parts.size >= 3 && parts[0].equals("DCIM", true)) return parts.last()
        val t = if (taken > 0) taken else System.currentTimeMillis()
        return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ITALY).format(java.util.Date(t))
    }
}
