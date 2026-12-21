package it.dd.watermark.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.FileProvider
import it.dd.watermark.BuildConfig
import it.dd.watermark.core.Versions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val version: String, val apkUrl: String, val size: Long, val notes: String)

sealed class UpdateState {
    data object Idle : UpdateState()
    data object Checking : UpdateState()
    data object UpToDate : UpdateState()
    data class Available(val info: UpdateInfo) : UpdateState()
    data class Downloading(val percent: Int) : UpdateState()
    data object Installing : UpdateState()
    /** Android chiede conferma: la mostra l'app in primo piano (da sfondo HyperOS la blocca). */
    data class NeedsConfirm(val intent: Intent) : UpdateState()
    /** APK scaricato e verificato: si installa con il programma di installazione di sistema. */
    data class ReadyManual(val version: String) : UpdateState()
    data class Error(val message: String) : UpdateState()
}

/**
 * Aggiornamento automatico dalle Release GitHub del progetto.
 * Sicurezza: l'APK scaricato viene installato solo se ha lo stesso package, la stessa firma e una versione superiore.
 */
object Updater {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        _state.value = UpdateState.Checking
        try {
            val conn = (URL("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest")
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            val code = conn.responseCode
            if (code == 404) throw IllegalStateException("nessuna release pubblica trovata (repository privato?)")
            if (code != 200) throw IllegalStateException("GitHub ha risposto $code")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.getString("tag_name")
            val assets = json.getJSONArray("assets")
            var info: UpdateInfo? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) {
                    info = UpdateInfo(tag.removePrefix("v"), a.getString("browser_download_url"), a.optLong("size"),
                        json.optString("body"))
                    break
                }
            }
            val result = info?.takeIf { Versions.isNewer(it.version, currentVersion) }
            _state.value = if (result != null) UpdateState.Available(result) else UpdateState.UpToDate
            result
        } catch (t: Throwable) {
            _state.value = UpdateState.Error(t.message ?: t.javaClass.simpleName)
            null
        }
    }

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    /** Scarica, verifica e avvia l'installazione. Se Android consente, aggiorna senza chiedere conferma. */
    suspend fun downloadAndInstall(ctx: Context, info: UpdateInfo): Boolean = withContext(Dispatchers.IO) {
        try {
            val dir = File(ctx.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
            val apk = File(dir, "update.apk")
            download(info, apk)
            verify(ctx, apk)
            readyVersion = info.version
            if (isXiaomi()) {
                // HyperOS/MIUI rifiuta le installazioni via sessione dalle app (INSTALL_FAILED_ABORTED):
                // si usa direttamente il programma di installazione di sistema.
                _state.value = UpdateState.ReadyManual(info.version)
            } else {
                _state.value = UpdateState.Installing
                install(ctx, apk)
            }
            true
        } catch (t: Throwable) {
            _state.value = UpdateState.Error(t.message ?: t.javaClass.simpleName)
            false
        }
    }

    private fun download(info: UpdateInfo, dest: File) {
        var url = URL(info.apkUrl)
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000; readTimeout = 60_000; instanceFollowRedirects = false
            }
            val code = conn.responseCode
            if (code in 300..399 && redirects++ < 5) {
                url = URL(url, conn.getHeaderField("Location"))
                check(url.protocol == "https") { "download non sicuro" }
                continue
            }
            check(code == 200) { "download fallito ($code)" }
            break
        }
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.size
        conn.inputStream.use { input ->
            dest.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var read = 0L
                var last = -1
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    read += n
                    val pct = if (total > 0) (read * 100 / total).toInt() else 0
                    if (pct != last) { last = pct; _state.value = UpdateState.Downloading(pct) }
                }
            }
        }
    }

    private fun signatures(pm: PackageManager, pkg: String?, archive: String?): Set<String> {
        val info = if (archive != null) pm.getPackageArchiveInfo(archive, PackageManager.GET_SIGNING_CERTIFICATES)
        else pm.getPackageInfo(pkg!!, PackageManager.GET_SIGNING_CERTIFICATES)
        val sigs: Array<Signature> = info?.signingInfo?.let {
            if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory
        } ?: emptyArray()
        return sigs.map { it.toCharsString() }.toSet()
    }

    private fun verify(ctx: Context, apk: File) {
        val pm = ctx.packageManager
        val archive = pm.getPackageArchiveInfo(apk.path, 0) ?: error("file APK non valido")
        check(archive.packageName == ctx.packageName) { "APK di un'altra app" }
        val mine = pm.getPackageInfo(ctx.packageName, 0)
        check(archive.longVersionCode > mine.longVersionCode) { "versione non più recente" }
        val theirs = signatures(pm, null, apk.path)
        val own = signatures(pm, ctx.packageName, null)
        check(theirs.isNotEmpty() && theirs.any { it in own }) { "firma diversa: aggiornamento rifiutato" }
    }

    private fun install(ctx: Context, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val intent = Intent(ctx, InstallResultReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(ctx, id, intent, flags).intentSender)
        }
    }

    internal fun setState(s: UpdateState) { _state.value = s }

    private var readyVersion: String = ""

    private fun isXiaomi() = Build.MANUFACTURER.equals("Xiaomi", true) ||
        Build.BRAND.lowercase() in setOf("xiaomi", "redmi", "poco")

    private fun apkFile(ctx: Context) = File(File(ctx.cacheDir, "updates"), "update.apk")

    /** Dopo un rifiuto dell'installazione via sessione, ripiega sul programma di installazione di sistema. */
    internal fun fallbackToManual(ctx: Context, reason: String) {
        _state.value = if (apkFile(ctx).exists()) UpdateState.ReadyManual(readyVersion.ifBlank { "nuova" })
        else UpdateState.Error(reason)
    }

    /** Intent del programma di installazione di Android per l'APK già scaricato e verificato. */
    fun manualInstallIntent(ctx: Context): Intent? {
        val apk = apkFile(ctx).takeIf { it.exists() } ?: return null
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", apk)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
