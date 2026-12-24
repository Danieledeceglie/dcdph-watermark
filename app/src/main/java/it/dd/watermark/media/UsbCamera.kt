package it.dd.watermark.media

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.mtp.MtpConstants
import android.mtp.MtpDevice
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Macchina fotografica collegata con cavo USB-C (protocollo PTP/MTP, come le Canon EOS).
 * Legge l'elenco dei JPEG dalla scheda e copia quelli scelti in DCIM/<nome fotocamera>,
 * insieme agli altri originali: le copie elaborate restano in Pictures/DCD Watermark.
 */
object UsbCamera {

    data class Photo(val handle: Int, val name: String, val size: Long, val taken: Long, val storage: Int)

    class Session(val device: UsbDevice, val mtp: MtpDevice) {
        val label: String = listOfNotNull(device.manufacturerName, device.productName).joinToString(" ")
            .ifBlank { mtp.deviceInfo?.model ?: "Fotocamera" }
        fun close() = runCatching { mtp.close() }
    }

    /** Aumenta ogni volta che il telefono segnala una fotocamera collegata: l'app apre la pagina Reflex USB. */
    val attached = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Aumenta dopo ogni importazione, per aggiornare l'elenco delle cartelle. */
    val imports = kotlinx.coroutines.flow.MutableStateFlow(0)

    private const val ACTION_PERMISSION = "it.dd.watermark.USB_PERMISSION"

    /** Prima macchina fotografica collegata (classe USB "Still Image" o dispositivo MTP). */
    fun findCamera(ctx: Context): UsbDevice? {
        val usb = ctx.getSystemService(UsbManager::class.java) ?: return null
        return usb.deviceList.values.firstOrNull { d ->
            d.deviceClass == UsbConstants.USB_CLASS_STILL_IMAGE ||
                (0 until d.interfaceCount).any { d.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_STILL_IMAGE }
        }
    }

    /** Chiede il permesso USB (una finestra di sistema) se non è già stato dato. */
    suspend fun requestPermission(ctx: Context, device: UsbDevice): Boolean {
        val usb = ctx.getSystemService(UsbManager::class.java) ?: return false
        if (usb.hasPermission(device)) return true
        return suspendCancellableCoroutine { cont ->
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    runCatching { ctx.unregisterReceiver(this) }
                    if (cont.isActive) cont.resume(i.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) || usb.hasPermission(device))
                }
            }
            ContextCompat.registerReceiver(ctx, receiver, IntentFilter(ACTION_PERMISSION), ContextCompat.RECEIVER_NOT_EXPORTED)
            val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ACTION_PERMISSION).setPackage(ctx.packageName), flags)
            usb.requestPermission(device, pi)
            cont.invokeOnCancellation { runCatching { ctx.unregisterReceiver(receiver) } }
        }
    }

    fun open(ctx: Context, device: UsbDevice): Session? {
        val usb = ctx.getSystemService(UsbManager::class.java) ?: return null
        val conn = usb.openDevice(device) ?: return null
        val mtp = MtpDevice(device)
        if (!mtp.open(conn)) { conn.close(); return null }
        return Session(device, mtp)
    }

    /** Tutti i JPEG presenti sulle schede, dal più recente. */
    fun listPhotos(s: Session, progress: (done: Int, total: Int) -> Unit = { _, _ -> }): List<Photo> {
        val out = ArrayList<Photo>()
        val all = (s.mtp.storageIds ?: IntArray(0)).map { st -> st to (s.mtp.getObjectHandles(st, MtpConstants.FORMAT_EXIF_JPEG, 0) ?: IntArray(0)) }
        val total = all.sumOf { it.second.size }
        var done = 0
        progress(0, total)
        for ((storage, handles) in all) {
            for (h in handles) {
                if (++done % 25 == 0) progress(done, total)
                val info = s.mtp.getObjectInfo(h) ?: continue
                val name = info.name ?: continue
                if (!name.endsWith(".jpg", true) && !name.endsWith(".jpeg", true)) continue
                out += Photo(h, name, info.compressedSizeLong, info.dateCreated, storage)
            }
        }
        return out.sortedWith(compareByDescending<Photo> { it.taken }.thenByDescending { it.name })
    }

    /** Rotazione EXIF letta dai primi 128 KB del file sulla scheda (le foto in verticale). */
    fun orientation(s: Session, p: Photo): Int = runCatching {
        val n = minOf(p.size, 131072L).toInt().coerceAtLeast(0)
        if (n == 0) return@runCatching 0
        val buf = ByteArray(n)
        val read = s.mtp.getPartialObject(p.handle, 0, n.toLong(), buf)
        if (read <= 0) return@runCatching 0
        when (androidx.exifinterface.media.ExifInterface(java.io.ByteArrayInputStream(buf, 0, read.toInt()))
            .getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, 1)) {
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }.getOrDefault(0)

    /** Anteprima incorporata dalla fotocamera (piccola, veloce), girata come la foto. */
    fun thumbnail(s: Session, p: Photo): Bitmap? = runCatching {
        val b = s.mtp.getThumbnail(p.handle)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: return@runCatching null
        val deg = orientation(s, p)
        if (deg == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, android.graphics.Matrix().apply { postRotate(deg.toFloat()) }, true)
    }.getOrNull()

    /** Foto già presenti sul telefono (stesso nome e stessa dimensione in DCIM): non vanno copiate due volte. */
    fun existing(ctx: Context): Map<String, Uri> {
        val out = HashMap<String, Uri>()
        runCatching {
            ctx.contentResolver.query(MediaRepository.collection,
                arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.SIZE),
                "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?", arrayOf("DCIM/%"), null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    out["${name.lowercase()}|${c.getLong(2)}"] =
                        android.content.ContentUris.withAppendedId(MediaRepository.collection, c.getLong(0))
                }
            }
        }
        return out
    }

    fun sameFileKey(p: Photo) = "${p.name.lowercase()}|${p.size}"

    fun key(p: Photo) = "${p.name}|${p.size}|${p.taken}"

    private fun clean(name: String) =
        name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().trim('.').take(60)

    /** Cartella della fotocamera: DCIM/<modello>, es. DCIM/Canon EOS 90D/. */
    fun cameraFolder(s: Session): String = "DCIM/${clean(s.label).ifBlank { "Fotocamera" }}/"

    /** Giorno di scatto, es. 2026-12-24 (ordinabile). */
    fun dayOf(p: Photo): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ITALY)
        .format(java.util.Date(if (p.taken > 0) p.taken else System.currentTimeMillis()))

    /** Cartella degli originali: una per giorno di scatto, con il nome scelto se l'hai rinominata. */
    fun folderFor(ctx: Context, s: Session, p: Photo): String {
        val day = dayOf(p)
        return cameraFolder(s) + (folderNames(ctx)[day] ?: day) + "/"
    }

    private fun sp(ctx: Context) = ctx.getSharedPreferences("usb_camera", Context.MODE_PRIVATE)

    /** Giorno → nome scelto per la cartella. */
    fun folderNames(ctx: Context): Map<String, String> = runCatching {
        val j = org.json.JSONObject(sp(ctx).getString("folder_names", "{}") ?: "{}")
        j.keys().asSequence().associateWith { j.getString(it) }
    }.getOrDefault(emptyMap())

    private fun saveFolderNames(ctx: Context, m: Map<String, String>) =
        sp(ctx).edit().putString("folder_names", org.json.JSONObject(m).toString()).apply()

    private fun cameraRoots(ctx: Context): Set<String> = sp(ctx).getStringSet("roots", emptySet()) ?: emptySet()

    fun rememberRoot(ctx: Context, root: String) = sp(ctx).edit().putStringSet("roots", cameraRoots(ctx) + root).apply()

    data class Folder(val path: String, val name: String, val day: String?, val count: Int, val cover: Uri?)

    /** Cartelle create importando dalla fotocamera, dalla più recente. */
    fun folders(ctx: Context): List<Folder> {
        val roots = cameraRoots(ctx)
        if (roots.isEmpty()) return emptyList()
        val names = folderNames(ctx)
        data class Acc(var count: Int, var cover: Uri?)
        val map = LinkedHashMap<String, Acc>()
        ctx.contentResolver.query(MediaRepository.collection,
            arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.RELATIVE_PATH), null, null,
            "${MediaStore.Images.Media.DATE_TAKEN} DESC")?.use { c ->
            while (c.moveToNext()) {
                val path = c.getString(1) ?: continue
                if (roots.none { path.startsWith(it, true) && !path.equals(it, true) }) continue
                val acc = map.getOrPut(path) { Acc(0, android.content.ContentUris.withAppendedId(MediaRepository.collection, c.getLong(0))) }
                acc.count++
            }
        }
        return map.map { (path, a) ->
            val name = path.trimEnd('/').substringAfterLast('/')
            val day = Regex("""^\d{4}-\d{2}-\d{2}$""").find(name)?.value ?: names.entries.firstOrNull { it.value == name }?.key
            Folder(path, name, day, a.count, a.cover)
        }.sortedByDescending { it.day ?: it.name }
    }

    /** Rinomina una cartella (sposta le foto) e ricorda il nome per i prossimi import dello stesso giorno. */
    fun renameFolder(ctx: Context, f: Folder, newName: String): Int {
        val n = clean(newName)
        if (n.isBlank()) return 0
        val parent = f.path.trimEnd('/').substringBeforeLast('/') + "/"
        val target = "$parent$n/"
        val uris = ArrayList<Uri>()
        ctx.contentResolver.query(MediaRepository.collection, arrayOf(MediaStore.Images.Media._ID),
            "${MediaStore.Images.Media.RELATIVE_PATH}=?", arrayOf(f.path), null)?.use { c ->
            while (c.moveToNext()) uris += android.content.ContentUris.withAppendedId(MediaRepository.collection, c.getLong(0))
        }
        val moved = uris.count { u ->
            runCatching { ctx.contentResolver.update(u, ContentValues().apply { put(MediaStore.Images.Media.RELATIVE_PATH, target) }, null, null) > 0 }
                .getOrDefault(false)
        }
        if (f.day != null) saveFolderNames(ctx, folderNames(ctx) + (f.day to n))
        return moved
    }

    /** Copia una foto dalla scheda alla Galleria del telefono; restituisce l'URI dell'originale importato. */
    fun import(ctx: Context, s: Session, p: Photo, already: Map<String, Uri> = emptyMap()): Uri? {
        already[sameFileKey(p)]?.let { return it }
        val resolver = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, p.name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, folderFor(ctx, s, p))
            put(MediaStore.Images.Media.IS_PENDING, 1)
            if (p.taken > 0) put(MediaStore.Images.Media.DATE_TAKEN, p.taken)
        }
        val uri = resolver.insert(MediaRepository.collection, values) ?: return null
        val ok = runCatching {
            resolver.openFileDescriptor(uri, "w")!!.use { pfd -> s.mtp.importFile(p.handle, pfd) }
        }.getOrDefault(false)
        if (!ok) { runCatching { resolver.delete(uri, null, null) }; return null }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        return uri
    }
}
