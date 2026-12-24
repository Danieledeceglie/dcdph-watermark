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
    fun listPhotos(s: Session): List<Photo> {
        val out = ArrayList<Photo>()
        for (storage in s.mtp.storageIds ?: IntArray(0)) {
            val handles = s.mtp.getObjectHandles(storage, MtpConstants.FORMAT_EXIF_JPEG, 0) ?: continue
            for (h in handles) {
                val info = s.mtp.getObjectInfo(h) ?: continue
                val name = info.name ?: continue
                if (!name.endsWith(".jpg", true) && !name.endsWith(".jpeg", true)) continue
                out += Photo(h, name, info.compressedSizeLong, info.dateCreated, storage)
            }
        }
        return out.sortedByDescending { it.taken }
    }

    /** Anteprima incorporata dalla fotocamera (piccola, veloce). */
    fun thumbnail(s: Session, p: Photo): Bitmap? = runCatching {
        s.mtp.getThumbnail(p.handle)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    }.getOrNull()

    fun key(p: Photo) = "${p.name}|${p.size}|${p.taken}"

    /** Cartella degli originali: DCIM/<modello>, es. DCIM/Canon EOS R7. */
    fun folderFor(s: Session): String {
        val clean = s.label.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(40)
        return "DCIM/${clean.ifBlank { "Fotocamera" }}/"
    }

    /** Copia una foto dalla scheda alla Galleria del telefono; restituisce l'URI dell'originale importato. */
    fun import(ctx: Context, s: Session, p: Photo): Uri? {
        val resolver = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, p.name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, folderFor(s))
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
