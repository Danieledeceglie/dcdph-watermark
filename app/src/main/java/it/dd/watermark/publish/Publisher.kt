package it.dd.watermark.publish

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import it.dd.watermark.core.Endpoints
import it.dd.watermark.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.max

data class SiteEvent(val slug: String, val title: String, val date: String, val photos: Int, val page: String = "")

/** Galleria appena creata: la password va comunicata agli atleti. */
data class NewGallery(val event: SiteEvent, val password: String)

/** Pubblicazione su danieledeceglie.it (Portfolio ed eventi) e copia su Aruba Drive (WebDAV). */
object Publisher {
    internal val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.MINUTES)
        .readTimeout(2, TimeUnit.MINUTES)
        .build()
    private val jpeg = "image/jpeg".toMediaType()

    // ---------------------------------------------------------------- Sito danieledeceglie.it (api/dcd-app.php)

    internal fun api(p: Prefs, action: String) =
        (Endpoints.siteApi(p.siteUrl) ?: error("indirizzo del sito mancante")) + "?action=$action"

    suspend fun pingSite(ctx: Context): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val p = Prefs(ctx)
            val req = Request.Builder().url(api(p, "ping")).header("X-DCD-Token", p.siteToken).get().build()
            client.newCall(req).execute().use { r ->
                val j = parse(r.body?.string(), r.code)
                "Collegato a ${j.optString("site")}: ${j.optInt("portfolio")} foto nel Portfolio, " +
                    "${j.optInt("events")} eventi. Limite invio: ${j.optString("upload_max")}"
            }
        }
    }

    suspend fun siteEvents(ctx: Context): Result<List<SiteEvent>> = withContext(Dispatchers.IO) {
        runCatching {
            val p = Prefs(ctx)
            val req = Request.Builder().url(api(p, "events")).header("X-DCD-Token", p.siteToken).get().build()
            client.newCall(req).execute().use { r ->
                val arr = parse(r.body?.string(), r.code).getJSONArray("events")
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    SiteEvent(o.getString("slug"), o.optString("title"), o.optString("date"), o.optInt("photos"), o.optString("page"))
                }
            }
        }
    }

    /** Crea una galleria evento sul sito. Password vuota = generata dal server. */
    suspend fun createEvent(ctx: Context, title: String, date: String, password: String, partner: String): Result<NewGallery> =
        withContext(Dispatchers.IO) {
            runCatching {
                val p = Prefs(ctx)
                check(p.siteToken.length >= 32) { "collega l'app al sito in Impostazioni" }
                val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart("title", title)
                    .addFormDataPart("date", date)
                    .addFormDataPart("password", password)
                    .addFormDataPart("partner", partner)
                    .build()
                val req = Request.Builder().url(api(p, "create_event")).header("X-DCD-Token", p.siteToken).post(body).build()
                client.newCall(req).execute().use { r ->
                    val j = parse(r.body?.string(), r.code)
                    NewGallery(SiteEvent(j.getString("slug"), j.optString("title"), j.optString("date"), 0, j.optString("page")),
                        j.optString("password"))
                }
            }
        }

    /**
     * Pubblica nel Portfolio (2560 px) o in una galleria evento (dimensione da impostazioni).
     * L'immagine viene sempre ricodificata: sul sito non finiscono EXIF e coordinate GPS.
     * @param eventSlug null = Portfolio
     */
    suspend fun publishToSite(ctx: Context, photo: Uri, eventSlug: String?, subject: String, caption: String, category: String = ""): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val p = Prefs(ctx)
                check(p.siteToken.length >= 32) { "collega l'app al sito in Impostazioni" }
                val dir = File(ctx.cacheDir, "publish").apply { mkdirs() }
                val file = File(dir, "web.jpg")
                if (eventSlug == null) resize(ctx, photo, 2560, 90, file)
                else resize(ctx, photo, p.siteMaxSide, if (p.siteMaxSide == 0) 95 else 90, file)
                val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart("target", if (eventSlug == null) "portfolio" else "event")
                    .apply { if (eventSlug != null) addFormDataPart("slug", eventSlug) }
                    .addFormDataPart("subject", subject)
                    .addFormDataPart("caption", caption)
                    .addFormDataPart("category", category.trim())
                    .addFormDataPart("photo", "photo.jpg", file.asRequestBody(jpeg))
                    .build()
                val req = Request.Builder().url(api(p, "upload")).header("X-DCD-Token", p.siteToken).post(body).build()
                val page = client.newCall(req).execute().use { r -> parse(r.body?.string(), r.code).optString("page") }
                file.delete()
                page
            }
        }

    private fun resize(ctx: Context, uri: Uri, maxSide: Int, quality: Int, dest: File) {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val s = if (maxSide > 0) max(w, h).toFloat() / maxSide else 1f
            if (s > 1f) d.setTargetSize((w / s).toInt().coerceAtLeast(1), (h / s).toInt().coerceAtLeast(1))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        dest.outputStream().use { check(bmp.compress(Bitmap.CompressFormat.JPEG, quality, it)) }
        bmp.recycle()
    }

    internal fun parse(text: String?, code: Int): JSONObject {
        val json = runCatching { JSONObject(text ?: "") }.getOrNull()
            ?: error(when (code) {
                404 -> "api/dcd-app.php non trovato: caricalo sul sito"
                413 -> "foto troppo grande per il server: riduci la dimensione in Impostazioni"
                else -> "risposta non valida dal sito ($code)"
            })
        if (!json.optBoolean("ok")) error(json.optString("error", "errore $code"))
        return json
    }

    // ---------------------------------------------------------------- Aruba Drive (WebDAV)

    private fun auth(p: Prefs) = Credentials.basic(p.driveUser, p.drivePass, Charsets.UTF_8)

    suspend fun pingDrive(ctx: Context): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val p = Prefs(ctx)
            check(p.driveUrl.isNotBlank() && p.driveUser.isNotBlank()) { "dati del Drive incompleti" }
            val url = Endpoints.davFolder(p.driveUrl, "")
            val body = "<?xml version=\"1.0\"?><d:propfind xmlns:d=\"DAV:\"><d:prop><d:resourcetype/></d:prop></d:propfind>"
                .toRequestBody("application/xml; charset=utf-8".toMediaType())
            val req = Request.Builder().url(url).header("Authorization", auth(p)).header("Depth", "0")
                .method("PROPFIND", body).build()
            client.newCall(req).execute().use { r ->
                val raw = runCatching { r.body?.string().orEmpty() }.getOrDefault("")
                val msg = Regex("<s:message>(.*?)</s:message>", RegexOption.DOT_MATCHES_ALL).find(raw)?.groupValues?.get(1)
                    ?: Regex("<title>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).find(raw)?.groupValues?.get(1)
                    ?: raw.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim().take(120).ifBlank { null }
                val shortPw = p.drivePass.trim().length < 25
                val why = (msg?.trim()?.take(160)?.let { " — server: $it" } ?: "") +
                    if (shortPw && r.code in setOf(401, 403)) ". La password per app di Nextcloud è lunga (5 gruppi di lettere separati da trattini): forse hai messo la password con cui entri" else ""
                when (r.code) {
                    207, 200 -> "Collegato: le foto andranno in ${p.driveFolder}"
                    401 -> error("nome utente o password per app non accettati (401). Crea una nuova password per app e incollala" + why)
                    403 -> error("accesso negato (403): il server rifiuta questo utente con questa password. Crea una nuova password per app" + why)
                    404, 405 -> error("indirizzo WebDAV non trovato (${r.code}): controlla che finisca con /files/<utente>/" + why)
                    in 300..399 -> error("il server rimanda a un altro indirizzo (${r.code}): ${r.header("Location") ?: ""}")
                    else -> error("risposta del server ${r.code}" + why)
                }
            }
        }
    }

    /** Copia a piena risoluzione (con EXIF) nella cartella scelta, creandola se manca. */
    suspend fun saveToDrive(ctx: Context, photo: Uri): Result<String> =
        if (CloudFolder.configured(ctx)) withContext(Dispatchers.IO) { CloudFolder.upload(ctx, photo, Prefs(ctx).driveFolder) }
        else uploadToDav(ctx, photo, Prefs(ctx).driveFolder)

    /** Cloud pronto: cartella dell'app Nextcloud scelta, oppure WebDAV configurato. */
    fun davConfigured(ctx: Context): Boolean =
        CloudFolder.configured(ctx) || Prefs(ctx).let { it.driveUrl.isNotBlank() && it.driveUser.isNotBlank() }

    /** Rinomina una cartella sul cloud (WebDAV MOVE). false se non esiste ancora o non riesce. */
    suspend fun moveDav(ctx: Context, from: String, to: String): Boolean = withContext(Dispatchers.IO) {
        if (CloudFolder.configured(ctx)) return@withContext CloudFolder.rename(ctx, from, to.trimEnd('/').substringAfterLast('/'))
        runCatching {
            val p = Prefs(ctx)
            val req = Request.Builder().url(Endpoints.davFolder(p.driveUrl, from)).header("Authorization", auth(p))
                .header("Destination", Endpoints.davFolder(p.driveUrl, to)).header("Overwrite", "F")
                .method("MOVE", null).build()
            client.newCall(req).execute().use { it.code in 200..299 }
        }.getOrDefault(false)
    }

    /** Copia a piena risoluzione nella cartella [targetFolder] del cloud (Aruba Drive / Nextcloud), creandola se manca. */
    suspend fun uploadToDav(ctx: Context, photo: Uri, targetFolder: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val p = Prefs(ctx)
            check(p.driveUrl.isNotBlank() && p.driveUser.isNotBlank()) { "configura il cloud (Drive/Nextcloud) in Impostazioni" }
            for (folder in Endpoints.davFolderChain(p.driveUrl, targetFolder)) {
                val mk = Request.Builder().url(folder).header("Authorization", auth(p))
                    .method("MKCOL", null).build()
                client.newCall(mk).execute().use { r ->
                    if (r.code == 401) error("utente o password per app errati")
                    // 201 creata, 405 esiste già
                }
            }
            val name = displayName(ctx, photo)
            val size = runCatching { ctx.contentResolver.openAssetFileDescriptor(photo, "r")?.use { it.length } }.getOrNull() ?: -1L
            val body = object : RequestBody() {
                override fun contentType() = jpeg
                override fun contentLength() = size
                override fun writeTo(sink: BufferedSink) {
                    ctx.contentResolver.openInputStream(photo)!!.source().use { sink.writeAll(it) }
                }
            }
            val url = Endpoints.davFile(p.driveUrl, targetFolder, name)
            val put = Request.Builder().url(url).header("Authorization", auth(p)).put(body).build()
            client.newCall(put).execute().use { r ->
                if (r.code !in 200..299) error(if (r.code == 401) "utente o password per app errati" else "caricamento fallito (${r.code})")
            }
            "${targetFolder.trim('/')}/$name"
        }
    }

    private fun displayName(ctx: Context, uri: Uri): String =
        ctx.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "foto_${System.currentTimeMillis()}.jpg"
}
