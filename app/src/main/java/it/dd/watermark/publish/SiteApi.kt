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
    val messagesUnread: Int = 0, val supportLinks: Int = 0,
)

data class SiteGallery(
    val slug: String, val title: String, val date: String, val partner: String, val password: String,
    val hidden: Boolean, val cover: String, val photos: Int, val athletes: Int, val page: String,
    /** Pubblica: si vede senza password. */
    val isPublic: Boolean = false,
    /** Scelta pubblica/privata salvata (vale di nuovo quando togli l'archivio). */
    val publicFlag: Boolean = false,
    /** Invito "Supportami" quando chiedono gli originali. */
    val support: Boolean = true,
    val wm: SiteWatermark = SiteWatermark(),
) {
    /** Archiviata = nascosta: non compare sul sito e non è mai pubblica. */
    val archived get() = hidden
}

/** Filigrana delle anteprime di un evento. mode: logo · text · none; pos: tl tr center bl br; size: s m l; strength 1..3. */
data class SiteWatermark(
    val mode: String = "logo", val text: String = "", val pos: String = "br", val size: String = "m",
    val strength: Int = 2, val corner: Boolean = false,
) {
    fun fields() = mapOf("mode" to mode, "text" to text, "pos" to pos, "size" to size, "strength" to strength.toString(),
        "corner" to if (corner) "1" else "0")
}

/** Originali già inviati: link alla pagina, allo ZIP e testo pronto per WhatsApp. */
data class SiteSent(val at: String, val page: String, val zip: String, val photos: Int, val mailed: Boolean, val whatsapp: String)

data class SiteRequests(val list: List<SiteRequest>, val mode: String, val from: String)

data class SiteMessage(val id: String, val name: String, val email: String, val phone: String, val message: String, val date: String, val read: Boolean)

data class SupportMethod(val key: String, val label: String, val hint: String)

data class SiteSupport(val links: Map<String, String>, val methods: List<SupportMethod>, val text: String, val defaultText: String)

data class SiteNotify(val requests: List<Pair<String, String>>, val messages: List<Pair<String, String>>, val pending: Int, val unread: Int)

data class SitePhoto(val file: String, val tags: String)

data class SiteRequest(
    val id: String, val name: String, val email: String, val message: String, val event: String,
    val photos: Int, val date: String, val read: Boolean, val phone: String = "",
    val files: List<String> = emptyList(), val sent: SiteSent? = null,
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
        optBoolean("public"), optBoolean("public_flag", optBoolean("public")), optBoolean("support", true),
        optJSONObject("wm")?.let { w ->
            SiteWatermark(w.optString("mode", "logo"), w.optString("text"), w.optString("pos", "br"), w.optString("size", "m"),
                w.optInt("strength", 2), w.optBoolean("corner"))
        } ?: SiteWatermark(),
    )

    private fun JSONObject.sent() = SiteSent(optString("at"), optString("page"), optString("zip"), optInt("photos"),
        optBoolean("mailed"), optString("whatsapp"))

    suspend fun overview(ctx: Context) = runCatching {
        val j = get(ctx, "overview")
        SiteOverview(j.optString("site"), j.optInt("galleries"), j.optInt("photos"), j.optInt("portfolio"),
            j.optInt("requests_unread"), j.optInt("athletes"), j.optString("paypal"), j.optInt("messages_unread"), j.optInt("support_links"))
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

    /** Richieste con stato di invio e modalità (manual / auto). */
    suspend fun requestsAll(ctx: Context) = runCatching {
        val j = get(ctx, "requests")
        val a = j.getJSONArray("requests")
        SiteRequests((0 until a.length()).map { i ->
            a.getJSONObject(i).let { o ->
                val f = o.optJSONArray("files")
                SiteRequest(o.optString("id"), o.optString("name"), o.optString("email"), o.optString("message"),
                    o.optString("event"), o.optInt("photos"), o.optString("date"), o.optBoolean("read"), o.optString("phone"),
                    f?.let { x -> (0 until x.length()).map { x.optString(it) } } ?: emptyList(),
                    o.optJSONObject("sent")?.sent())
            }
        }, j.optString("mode", "manual"), j.optString("from"))
    }

    /** Prepara lo ZIP degli originali e (con [email]) manda l'email al cliente. */
    suspend fun requestSend(ctx: Context, id: String, email: Boolean = true) = runCatching {
        post(ctx, "request_send", mapOf("id" to id, "email" to if (email) "1" else "0")).getJSONObject("sent").sent()
    }

    suspend fun setDeliveryMode(ctx: Context, auto: Boolean) = runCatching {
        post(ctx, "delivery_mode", mapOf("mode" to if (auto) "auto" else "manual")).optString("mode")
    }

    suspend fun messages(ctx: Context) = runCatching {
        val a = get(ctx, "messages").getJSONArray("messages")
        (0 until a.length()).map { i ->
            a.getJSONObject(i).let { o ->
                SiteMessage(o.optString("id"), o.optString("name"), o.optString("email"), o.optString("phone"),
                    o.optString("message"), o.optString("date"), o.optBoolean("read"))
            }
        }
    }

    suspend fun messageRead(ctx: Context, id: String, all: Boolean = false) = runCatching {
        post(ctx, "message_read", mapOf("id" to id, "all" to if (all) "1" else "0")); Unit
    }

    suspend fun messageDelete(ctx: Context, id: String) = runCatching { post(ctx, "message_delete", mapOf("id" to id)); Unit }

    suspend fun saveWatermark(ctx: Context, slug: String, wm: SiteWatermark) = runCatching {
        thumbs.evictAll()
        post(ctx, "gallery_watermark", wm.fields() + ("slug" to slug)).getJSONObject("gallery").gallery()
    }

    /** Anteprima dal vivo della filigrana (non salvata). */
    suspend fun wmPreview(ctx: Context, slug: String, wm: SiteWatermark): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val p = Prefs(ctx)
            val extra = "&slug=" + Uri.encode(slug) + wm.fields().entries.joinToString("") { "&" + it.key + "=" + Uri.encode(it.value) }
            Publisher.client.newCall(p.req("wm_preview", extra).get().build()).execute().use { r ->
                if (!r.isSuccessful) null else r.body?.bytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            }
        }.getOrNull()
    }

    suspend fun support(ctx: Context) = runCatching {
        val j = get(ctx, "support")
        val l = j.getJSONObject("links")
        val m = j.getJSONArray("methods")
        SiteSupport(l.keys().asSequence().associateWith { l.optString(it) },
            (0 until m.length()).map { i -> m.getJSONObject(i).let { SupportMethod(it.optString("key"), it.optString("label"), it.optString("hint")) } },
            j.optString("text"), j.optString("default_text"))
    }

    suspend fun saveSupport(ctx: Context, links: Map<String, String>, text: String) = runCatching {
        post(ctx, "support_save", links + ("text" to text)); Unit
    }

    suspend fun notifyCheck(ctx: Context) = runCatching {
        val j = get(ctx, "notify")
        val r = j.getJSONArray("requests"); val m = j.getJSONArray("messages")
        SiteNotify(
            (0 until r.length()).map { i -> r.getJSONObject(i).let { it.optString("id") to "${it.optString("name")} · ${it.optInt("photos")} foto" } },
            (0 until m.length()).map { i -> m.getJSONObject(i).let { it.optString("id") to "${it.optString("name")}: ${it.optString("text")}" } },
            j.optInt("requests_pending"), j.optInt("messages_unread"),
        )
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
