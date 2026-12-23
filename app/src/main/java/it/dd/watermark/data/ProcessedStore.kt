package it.dd.watermark.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class LogEntry(val name: String, val ok: Boolean, val message: String?, val at: Long)

/** Registro delle foto già elaborate: impedisce i duplicati anche tra servizio, worker e riavvii. */
class ProcessedStore private constructor(ctx: Context) :
    SQLiteOpenHelper(ctx, "processed.db", null, 4) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE processed (source_key TEXT PRIMARY KEY, name TEXT, status INTEGER, " +
                "output_uri TEXT, message TEXT, at INTEGER)"
        )
        db.execSQL("CREATE INDEX idx_at ON processed(at)")
        createTags(db)
    }

    private fun createTags(db: SQLiteDatabase) =
        db.execSQL("CREATE TABLE IF NOT EXISTS tags (output_uri TEXT PRIMARY KEY, subject TEXT, phone TEXT, at INTEGER, site_url TEXT, drive_at INTEGER, team TEXT, bib TEXT, race TEXT, album TEXT)")

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) { createTags(db); return }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE tags ADD COLUMN site_url TEXT")
            db.execSQL("ALTER TABLE tags ADD COLUMN drive_at INTEGER")
        }
        if (oldVersion < 4) {
            for (c in listOf("team", "bib", "race", "album")) db.execSQL("ALTER TABLE tags ADD COLUMN $c TEXT")
        }
    }

    /** Segna una copia come pubblicata sul sito o salvata sul Drive (crea la riga se manca). */
    @Synchronized
    fun markPublished(outputUri: String, siteUrl: String? = null, drive: Boolean = false) {
        val db = writableDatabase
        db.execSQL("INSERT OR IGNORE INTO tags (output_uri, subject, at) VALUES (?, '', ?)",
            arrayOf<Any>(outputUri, System.currentTimeMillis()))
        val v = ContentValues()
        if (siteUrl != null) v.put("site_url", siteUrl)
        if (drive) v.put("drive_at", System.currentTimeMillis())
        if (v.size() > 0) db.update("tags", v, "output_uri=?", arrayOf(outputUri))
    }

    /** output_uri -> (pubblicata sul sito, salvata sul Drive) */
    fun publishState(): Map<String, Pair<Boolean, Boolean>> {
        val out = HashMap<String, Pair<Boolean, Boolean>>()
        readableDatabase.query("tags", arrayOf("output_uri", "site_url", "drive_at"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = !c.isNull(1) to !c.isNull(2)
        }
        return out
    }

    @Synchronized
    fun setTag(outputUri: String, subject: String, phone: String?) {
        val db = writableDatabase
        db.execSQL("INSERT OR IGNORE INTO tags (output_uri, subject, at) VALUES (?, '', ?)",
            arrayOf<Any>(outputUri, System.currentTimeMillis()))
        db.update("tags", ContentValues().apply {
            put("subject", subject); put("phone", phone); put("at", System.currentTimeMillis())
        }, "output_uri=?", arrayOf(outputUri))
    }

    /** Tag completi della sezione Elabora (atleta = soggetto). */
    @Synchronized
    fun setTags(outputUri: String, t: it.dd.watermark.core.PhotoTags, phone: String? = null) {
        val db = writableDatabase
        db.execSQL("INSERT OR IGNORE INTO tags (output_uri, subject, at) VALUES (?, '', ?)",
            arrayOf<Any>(outputUri, System.currentTimeMillis()))
        db.update("tags", ContentValues().apply {
            put("subject", t.athlete.trim()); put("team", t.team.trim()); put("bib", t.bib.trim().removePrefix("#"))
            put("race", t.race.trim()); put("album", t.album.trim()); put("at", System.currentTimeMillis())
            if (phone != null) put("phone", phone)
        }, "output_uri=?", arrayOf(outputUri))
    }

    /** output_uri -> tag completi, dal più recente. */
    fun fullTags(): Map<String, it.dd.watermark.core.PhotoTags> {
        val out = LinkedHashMap<String, it.dd.watermark.core.PhotoTags>()
        readableDatabase.query("tags", arrayOf("output_uri", "subject", "team", "bib", "race", "album"), null, null, null, null, "at DESC")
            .use { c ->
                while (c.moveToNext()) out[c.getString(0)] = it.dd.watermark.core.PhotoTags(
                    album = c.getString(5) ?: "", team = c.getString(2) ?: "", athlete = c.getString(1) ?: "",
                    bib = c.getString(3) ?: "", race = c.getString(4) ?: "")
            }
        return out
    }

    /** output_uri -> (soggetto, telefono) */
    fun tags(): Map<String, Pair<String, String?>> {
        val out = HashMap<String, Pair<String, String?>>()
        readableDatabase.query("tags", arrayOf("output_uri", "subject", "phone"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = (c.getString(1) ?: "") to c.getString(2)
        }
        return out
    }

    /** Prenota atomicamente una foto. Restituisce false se già elaborata o in corso. */
    @Synchronized
    fun tryClaim(key: String, name: String): Boolean {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.query(T, arrayOf("status", "at"), "source_key=?", arrayOf(key), null, null, null).use { c ->
            if (c.moveToFirst()) {
                val status = c.getInt(0)
                val at = c.getLong(1)
                val reclaim = status == FAILED || (status == IN_PROGRESS && now - at > STALE_MS)
                if (!reclaim) return false
                db.update(T, ContentValues().apply { put("status", IN_PROGRESS); put("at", now) },
                    "source_key=?", arrayOf(key))
                return true
            }
        }
        db.insert(T, null, ContentValues().apply {
            put("source_key", key); put("name", name); put("status", IN_PROGRESS); put("at", now)
        })
        return true
    }

    @Synchronized
    fun markDone(key: String, outputUri: String, message: String? = null) = update(key, DONE, outputUri, message)

    @Synchronized
    fun markFailed(key: String, message: String) = update(key, FAILED, null, message)

    @Synchronized
    fun release(key: String) {
        writableDatabase.delete(T, "source_key=? AND status=?", arrayOf(key, IN_PROGRESS.toString()))
    }

    private fun update(key: String, status: Int, uri: String?, message: String?) {
        writableDatabase.update(T, ContentValues().apply {
            put("status", status); put("output_uri", uri); put("message", message); put("at", System.currentTimeMillis())
        }, "source_key=?", arrayOf(key))
    }

    fun doneKeys(): Set<String> {
        val out = HashSet<String>()
        readableDatabase.query(T, arrayOf("source_key"), "status=?", arrayOf(DONE.toString()), null, null, null)
            .use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    fun countDone(): Int = readableDatabase
        .rawQuery("SELECT COUNT(*) FROM $T WHERE status=$DONE", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    fun recent(limit: Int = 30): List<LogEntry> {
        val out = ArrayList<LogEntry>()
        readableDatabase.query(T, arrayOf("name", "status", "message", "at"), "status<>?",
            arrayOf(IN_PROGRESS.toString()), null, null, "at DESC", limit.toString()).use { c ->
            while (c.moveToNext()) out += LogEntry(c.getString(0) ?: "?", c.getInt(1) == DONE, c.getString(2), c.getLong(3))
        }
        return out
    }

    /** URI delle ultime copie create, dalla più recente. */
    fun recentOutputs(limit: Int = 12): List<String> {
        val out = ArrayList<String>()
        readableDatabase.query(T, arrayOf("output_uri"), "status=? AND output_uri IS NOT NULL AND output_uri<>''",
            arrayOf(DONE.toString()), null, null, "at DESC", limit.toString()).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    /** Foto originale (chiave stabile) di ogni copia elaborata, per riconoscere i doppioni. */
    fun sourcesByOutput(): Map<String, String> {
        val out = HashMap<String, String>()
        readableDatabase.query(T, arrayOf("source_key", "output_uri"), "status=? AND output_uri IS NOT NULL AND output_uri<>''",
            arrayOf(DONE.toString()), null, null, null).use { c ->
            while (c.moveToNext()) out[c.getString(1)] = baseKey(c.getString(0))
        }
        return out
    }

    /** Tutte le copie già create dalla stessa foto (automatico ed Elabora). */
    fun outputsForSource(sourceKey: String): List<String> {
        val base = baseKey(sourceKey)
        return sourcesByOutput().filterValues { it == base }.keys.toList()
    }

    @Synchronized
    fun clear() { writableDatabase.delete(T, null, null) }

    companion object {
        /** "edit:<chiave>:<istante>" → "<chiave>"; le chiavi dell'automatico restano invariate. */
        fun baseKey(key: String): String =
            if (key.startsWith("edit:")) key.removePrefix("edit:").substringBeforeLast(':') else key

        private const val T = "processed"
        const val IN_PROGRESS = 0
        const val DONE = 1
        const val FAILED = 2
        private const val STALE_MS = 10 * 60 * 1000L

        @Volatile private var instance: ProcessedStore? = null
        fun get(ctx: Context): ProcessedStore =
            instance ?: synchronized(this) { instance ?: ProcessedStore(ctx.applicationContext).also { instance = it } }
    }
}
