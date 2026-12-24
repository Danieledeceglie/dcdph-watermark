package it.dd.watermark.publish

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import it.dd.watermark.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONObject

data class SiteOverview(
    val site: String, val galleries: Int, val photos: Int, val portfolio: Int,
    val requestsUnread: Int, val athletes: Int, val paypal: String,
)

data class SiteGallery(
    val slug: String, val title: String, val date: String, val partner: String, val password: String,
    val hidden: Boolean, val cover: String, val photos: Int, val athletes: Int, val page: String,
    /** Pubblica: si vede senza password. */
    val isPublic: Boolean = false,
)

data class SitePhoto(val file: String, val tags: String)

data class SiteRequest(
    val id: String, val name: String, val email: String, val message: String, val event: String,
    val photos: Int, val date: String, val read: Boolean, val phone: String = "",
)

data class SiteAthlete(val name: String, val bib: String, val club: String, val race: String, val email: String, val event: String, val date: String, val phone: String = "", val link: String = "")

/** Gestione del sito dall'app (api/dcd-app.php, API 2). Tutte le chiamate usano il token di collegamento. */
object SiteApi {
    const val PORTFOLIO = "portfolio"

    private val thumbs = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    private fun Prefs.req(action: String, extra: String = "") =
        Request.Builder().url(Publisher.api(this, action) + extra).header("X-DCD-Token", siteToken)

    private suspend fun get(ctx: Context, action: String, extra: String = ""): JSONObject = withContext(Dispatchers.IO) {
        val p = Prefs(ctx)
        check(p.siteToken.length >= 32) { "collega l'app al sito in Impostazioni" }
        Publisher.client.newCall(p.req(action, extra).get().build()).execute().use { r ->
            Publisher.parse(r.body?.string(), r.code)
        }
    }

    private suspend fun post(ctx: Context, action: String, fields: Map<String, String>): JSONObject = withContext(Dispatchers.IO) {
        val p = Prefs(ctx)
        check(p.siteToken.length >= 32) { "collega l'app al sito in Impostazioni" }
        val body = FormBody.Builder().apply { fields.forEach { (k, v) -> add(k, v) } }.build()
        Publisher.client.newCall(p.req(action).post(body).build()).execute().use { r ->
            Publisher.parse(r.body?.string(), r.code)
        }
    }

    private fun JSONObject.gallery() = SiteGallery(
        getString("slug"), optString("title"), optString("date"), optString("partner"), optString("password"),
        optBoolean("hidden"), optString("cover"), optInt("photos"), optInt("athletes"), optString("page"),
        optBoolean("public"),
    )

    suspend fun overview(ctx: Context) = runCatching {
        val j = get(ctx, "overview")
        SiteOverview(j.optString("site"), j.optInt("galleries"), j.optInt("photos"), j.optInt("portfolio"),
            j.optInt("requests_unread"), j.optInt("athletes"), j.optString("paypal"))
    }

    suspend fun galleries(ctx: Context) = runCatching {
        val a = get(ctx, "galleries").getJSONArray("galleries")
        (0 until a.length()).map { a.getJSONObject(it).gallery() }
    }

    /** Campi: title, date, password, partner, cover, hidden ("1"/"0"). */
    suspend fun updateGallery(ctx: Context, slug: String, fields: Map<String, String>) = runCatching {
        post(ctx, "gallery_update", fields + ("slug" to slug)).getJSONObject("gallery").gallery()
    }

    /** Email a tutti gli iscritti con il loro link personale. Ritorna (inviate, senza email). */
    suspend fun notifyAthletes(ctx: Context, slug: String) = runCatching {
        val j = post(ctx, "notify_athletes", mapOf("slug" to slug))
        j.optInt("sent") to j.optInt("without_email")
    }

    suspend fun deleteGallery(ctx: Context, slug: String) = runCatching {
        post(ctx, "gallery_delete", mapOf("slug" to slug, "confirm" to slug)); Unit
    }

    suspend fun photos(ctx: Context, scope: String) = runCatching {
        val a = get(ctx, "photos", "&scope=" + Uri.encode(scope)).getJSONArray("photos")
        (0 until a.length()).map { a.getJSONObject(it).let { o -> SitePhoto(o.getString("file"), o.optString("tags")) } }
    }

    suspend fun deletePhoto(ctx: Context, scope: String, file: String) = runCatching {
        post(ctx, "photo_delete", mapOf("scope" to scope, "file" to file)); thumbs.evictAll(); Unit
    }

    /** Miniatura (con cache in memoria). */
    suspend fun thumb(ctx: Context, scope: String, file: String, size: Int = 360): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$scope/$file@$size"
        thumbs.get(key)?.let { return@withContext it }
        runCatching {
            val p = Prefs(ctx)
            val extra = "&scope=" + Uri.encode(scope) + "&file=" + Uri.encode(file) + "&size=$size"
            Publisher.client.newCall(p.req("thumb", extra).get().build()).execute().use { r ->
                if (!r.isSuccessful) null else r.body?.bytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            }
        }.getOrNull()?.also { thumbs.put(key, it) }
    }

    suspend fun requests(ctx: Context) = runCatching {
        val a = get(ctx, "requests").getJSONArray("requests")
        (0 until a.length()).map { i ->
            a.getJSONObject(i).let { o ->
                SiteRequest(o.optString("id"), o.optString("name"), o.optString("email"), o.optString("message"),
                    o.optString("event"), o.optInt("photos"), o.optString("date"), o.optBoolean("read"), o.optString("phone"))
            }
        }
    }

    suspend fun markRead(ctx: Context, id: String) = runCatching { post(ctx, "request_read", mapOf("id" to id)); Unit }

    /** Nuovo link di download per una richiesta; con [email] lo rimanda anche via email. Ritorna (url, email inviata?). */
    suspend fun requestLink(ctx: Context, id: String, email: Boolean) = runCatching {
        val j = post(ctx, "request_link", mapOf("id" to id, "email" to if (email) "1" else "0"))
        j.getString("url") to (if (j.isNull("email_sent")) null else j.optBoolean("email_sent")) 
    }

    /** Manda un'email di prova all'indirizzo del sito. Ritorna (inviata?, destinatario). */
    suspend fun mailTest(ctx: Context) = runCatching {
        val j = post(ctx, "mail_test", emptyMap())
        j.optBoolean("sent") to j.optString("to")
    }

    suspend fun athletes(ctx: Context, slug: String? = null) = runCatching {
        val a = get(ctx, "athletes", if (slug.isNullOrBlank()) "" else "&slug=" + Uri.encode(slug)).getJSONArray("athletes")
        (0 until a.length()).map { i ->
            a.getJSONObject(i).let { o ->
                SiteAthlete(o.optString("name"), o.optString("bib"), o.optString("club"), o.optString("race"),
                    o.optString("email"), o.optString("event"), o.optString("date"), o.optString("phone"), o.optString("link"))
            }
        }
    }

    internal suspend fun statsJson(ctx: Context, days: Int): JSONObject = get(ctx, "stats", "&days=$days")

    /** Testi del sito + link PayPal (chiave "paypal"). */
    suspend fun texts(ctx: Context) = runCatching {
        val j = get(ctx, "texts")
        val t = j.getJSONObject("texts")
        t.keys().asSequence().associateWith { t.optString(it) } + ("paypal" to j.optString("paypal"))
    }

    suspend fun saveTexts(ctx: Context, values: Map<String, String>) = runCatching {
        val j = post(ctx, "texts_save", values)
        val t = j.getJSONObject("texts")
        t.keys().asSequence().associateWith { t.optString(it) } + ("paypal" to j.optString("paypal"))
    }
}

data class SiteDay(val date: String, val views: Int, val visitors: Int, val app: Int)

data class SiteStats(
    val todayViews: Int, val todayVisitors: Int, val weekViews: Int, val weekVisitors: Int,
    val monthViews: Int, val monthVisitors: Int, val monthApp: Int, val days: List<SiteDay>, val top: List<Pair<String, Int>>,
)

/** Visite del sito (conteggio anonimo, senza cookie). */
suspend fun SiteApi.stats(ctx: Context, days: Int = 30): Result<SiteStats> = runCatching {
    val j = statsJson(ctx, days)
    val t = j.getJSONObject("today"); val w = j.getJSONObject("week"); val m = j.getJSONObject("month")
    val d = j.getJSONArray("days"); val top = j.getJSONArray("top")
    SiteStats(
        t.optInt("views"), t.optInt("visitors"), w.optInt("views"), w.optInt("visitors"),
        m.optInt("views"), m.optInt("visitors"), m.optInt("app"),
        (0 until d.length()).map { i -> d.getJSONObject(i).let { SiteDay(it.optString("date"), it.optInt("views"), it.optInt("visitors"), it.optInt("app")) } },
        (0 until top.length()).map { i -> top.getJSONObject(i).let { it.optString("page") to it.optInt("views") } },
    )
}
