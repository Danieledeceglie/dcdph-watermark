package it.dd.watermark.service

import android.Manifest
import android.app.Service
import android.content.pm.PackageManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import it.dd.watermark.core.WatermarkEngine
import it.dd.watermark.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Servizio in primo piano (tipo specialUse, senza limite di 6 ore) che osserva MediaStore e
 * applica il watermark alle nuove foto degli album sorgente. Esegue anche le elaborazioni multiple.
 */
class MonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val signals = Channel<Unit>(Channel.CONFLATED)
    private val jobs = Channel<Intent>(Channel.UNLIMITED)
    private var observer: ContentObserver? = null
    @Volatile private var batchesPending = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        goForeground("In attesa di nuove foto")
        scope.launch { scanLoop() }
        scope.launch { batchLoop() }
        scope.launch {
            WatermarkEngine.state.collectLatest { s ->
                val text = when {
                    s.running -> "Elaborazione ${s.done + 1}/${s.total}: ${s.current ?: ""}"
                    Prefs(this@MonitorService).monitoringEnabled -> s.lastMessage ?: "In attesa di nuove foto"
                    else -> "Elaborazione completata"
                }
                val allowed = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                    this@MonitorService, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (allowed) runCatching {
                    NotificationManagerCompat.from(this@MonitorService).notify(
                        Notifications.ID_MONITOR,
                        Notifications.monitor(this@MonitorService, text, if (s.running) s.done to s.total else null)
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = Prefs(this)
        when (intent?.action) {
            ACTION_STOP -> {
                prefs.monitoringEnabled = false
                ScanWorkers.cancel(this)
                stopIfIdle(force = true)
                return START_NOT_STICKY
            }
            ACTION_BATCH -> { batchesPending++; jobs.trySend(intent) }
        }
        if (prefs.monitoringEnabled) {
            registerObserver()
            signals.trySend(Unit)
        } else if (intent?.action != ACTION_BATCH) {
            stopIfIdle()
        }
        return if (prefs.monitoringEnabled) START_STICKY else START_NOT_STICKY
    }

    private fun registerObserver() {
        if (observer != null) return
        observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) { signals.trySend(Unit) }
        }.also {
            contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, it)
        }
    }

    private suspend fun scanLoop() {
        for (s in signals) {
            delay(DEBOUNCE_MS) // la fotocamera scrive più eventi per scatto: li raggruppiamo
            signals.tryReceive()
            if (!Prefs(this).monitoringEnabled) continue
            val r = runCatching { WatermarkEngine.processNew(applicationContext) }.getOrNull()
            if (r != null && r.deferred > 0) scope.launch { delay(RETRY_MS); signals.trySend(Unit) }
        }
    }

    private suspend fun batchLoop() {
        for (intent in jobs) {
            runCatching {
                intent.getStringArrayListExtra(EXTRA_URIS)?.let { list ->
                    WatermarkEngine.processUris(applicationContext, list.map(Uri::parse))
                }
                intent.getStringArrayListExtra(EXTRA_BUCKETS)?.let { b ->
                    WatermarkEngine.processAlbums(applicationContext, b.toSet())
                }
            }
            batchesPending--
            stopIfIdle()
        }
    }

    private fun stopIfIdle(force: Boolean = false) {
        if (force || (!Prefs(this).monitoringEnabled && batchesPending <= 0)) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun goForeground(text: String) {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, Notifications.ID_MONITOR, Notifications.monitor(this, text), type)
    }

    override fun onDestroy() {
        observer?.let { contentResolver.unregisterContentObserver(it) }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "it.dd.watermark.STOP"
        const val ACTION_BATCH = "it.dd.watermark.BATCH"
        const val EXTRA_URIS = "uris"
        const val EXTRA_BUCKETS = "buckets"
        private const val DEBOUNCE_MS = 2500L
        private const val RETRY_MS = 5000L

        fun start(ctx: Context): Boolean = runCatching {
            ContextCompat.startForegroundService(ctx, Intent(ctx, MonitorService::class.java))
        }.isSuccess

        fun batchUris(ctx: Context, uris: List<Uri>) = ContextCompat.startForegroundService(ctx,
            Intent(ctx, MonitorService::class.java).setAction(ACTION_BATCH)
                .putStringArrayListExtra(EXTRA_URIS, ArrayList(uris.map(Uri::toString))))

        fun batchAlbums(ctx: Context, buckets: Set<String>) = ContextCompat.startForegroundService(ctx,
            Intent(ctx, MonitorService::class.java).setAction(ACTION_BATCH)
                .putStringArrayListExtra(EXTRA_BUCKETS, ArrayList(buckets)))

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, MonitorService::class.java).setAction(ACTION_STOP))
        }
    }
}
