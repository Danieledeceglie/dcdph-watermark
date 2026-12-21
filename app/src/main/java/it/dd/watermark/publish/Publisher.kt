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

/** Pubblicazione sulla galleria del sito (upload.php) e copia su Aruba Drive (WebDAV). */
object Publisher {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.MINUTES)
        .readTimeout(2, TimeUnit.MINUTES)
        .build()
    private val jpeg = "image/jpeg".toMediaType()

    // ---------------------------------------------------------------- Sito

    suspend fun pingSite(ctx: Context): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val p = Prefs(ctx)
            val url = Endpoints.siteUpload(p.siteUrl) ?: error("indirizzo del sito mancante")
            val req = Request.Builder().url("$url?action=ping").header("X-DCD-Token", p.siteToken).get().build()
            client.newCall(req).execute().use { r ->
                val json = parse(r.body?.string(), r.code)
                "Collegato: ${json.optInt("count")} foto in galleria, limite upload ${json.optString("upload_max")}"
            }
        }
    }

    /** Ridimensiona (lato lungo [Prefs.siteMaxSide]) e senza EXIF: sul web non finiscono le coordinate GPS. */
    suspend fun publishToSite(ctx: Context, photo: Uri, subject: String, caption: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val p = Prefs(ctx)
                val url = Endpoints.siteUpload(p.siteUrl) ?: error("configura il sito in Impostazioni")
                check(p.siteToken.length >= 24) { "token del sito mancante" }
                val dir = File(ctx.cacheDir, "publish").apply { mkdirs() }
                val main = File(dir, "web.jpg")
                val thumb = File(dir, "thumb.jpg")
                resize(ctx, photo, p.siteMaxSide, 88, main)
                resize(ctx, photo, 800, 82, thumb)
                val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart("photo", "photo.jpg", main.asRequestBody(jpeg))
                    .addFormDataPart("thumb", "thumb.jpg", thumb.asRequestBody(jpeg))
                    .addFormDataPart("subject", subject)
                    .addFormDataPart("caption", caption)
                    .build()
                val req = Request.Builder().url(url).header("X-DCD-Token", p.siteToken).post(body).build()
                val out = client.newCall(req).execute().use { r -> parse(r.body?.string(), r.code).optString("url") }
                main.delete(); thumb.delete()
                out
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

    private fun parse(text: String?, code: Int): JSONObject {
        val json = runCatching { JSONObject(text ?: "") }.getOrNull()
            ?: error(if (code == 404) "upload.php non trovato all'indirizzo indicato" else "risposta non valida dal sito ($code)")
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
            val req = Request.Builder().url(url).header("Authorization", auth(p)).header("Depth", "0")
                .method("PROPFIND", "".toRequestBody(null)).build()
            client.newCall(req).execute().use { r ->
                when (r.code) {
                    207, 200 -> "Collegato ad Aruba Drive"
                    401 -> error("utente o password per app errati")
                    404, 405 -> error("indirizzo WebDAV non corretto")
                    else -> error("risposta ${r.code}")
                }
            }
        }
    }

    /** Copia a piena risoluzione (con EXIF) nella cartella scelta, creandola se manca. */
    suspend fun saveToDrive(ctx: Context, photo: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val p = Prefs(ctx)
            check(p.driveUrl.isNotBlank() && p.driveUser.isNotBlank()) { "configura Aruba Drive in Impostazioni" }
            for (folder in Endpoints.davFolderChain(p.driveUrl, p.driveFolder)) {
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
            val url = Endpoints.davFile(p.driveUrl, p.driveFolder, name)
            val put = Request.Builder().url(url).header("Authorization", auth(p)).put(body).build()
            client.newCall(put).execute().use { r ->
                if (r.code !in 200..299) error(if (r.code == 401) "utente o password per app errati" else "caricamento fallito (${r.code})")
            }
            "${p.driveFolder.trim('/')}/$name"
        }
    }

    private fun displayName(ctx: Context, uri: Uri): String =
        ctx.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "foto_${System.currentTimeMillis()}.jpg"
}
