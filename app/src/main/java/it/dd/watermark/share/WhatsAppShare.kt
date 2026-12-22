package it.dd.watermark.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.exifinterface.media.ExifInterface
import it.dd.watermark.core.PhoneNumbers

data class PickedContact(val name: String?, val phone: String?)

object WhatsAppShare {
    private val packages = listOf("com.whatsapp", "com.whatsapp.w4b")

    fun installedPackage(ctx: Context): String? = packages.firstOrNull { pkg ->
        runCatching { ctx.packageManager.getPackageInfo(pkg, 0) }.isSuccess
    }

    /** Legge nome e numero dal contatto scelto nel selettore di sistema (nessun permesso Contatti richiesto). */
    fun readPickedPhone(ctx: Context, uri: Uri): PickedContact? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { c ->
            if (c.moveToFirst()) PickedContact(c.getString(0), c.getString(1)) else null
        }
    }.getOrNull()

    /** Scrive il soggetto nei metadati della copia (descrizione EXIF). Funziona sulle copie create dall'app. */
    fun writeSubject(ctx: Context, photo: Uri, subject: String): Boolean = runCatching {
        ctx.contentResolver.openFileDescriptor(photo, "rw")!!.use { pfd ->
            val e = ExifInterface(pfd.fileDescriptor)
            e.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, "Soggetto: $subject")
            e.saveAttributes()
        }
        true
    }.getOrDefault(false)

    /**
     * Intent di condivisione. Con WhatsApp installato e un numero valido apre direttamente la chat del contatto
     * (estensione "jid" supportata da WhatsApp, non documentata ufficialmente: se ignorata, WhatsApp chiede il destinatario).
     */
    fun buildIntent(ctx: Context, photo: Uri, caption: String, phone: String?): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, photo)
            if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
            clipData = ClipData.newRawUri("foto", photo)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val pkg = installedPackage(ctx) ?: return Intent.createChooser(send, "Condividi foto")
        send.setPackage(pkg)
        PhoneNumbers.forWhatsApp(phone)?.let { send.putExtra("jid", "$it@s.whatsapp.net") }
        return send
    }

    /** Più foto insieme, direttamente nella chat del numero scelto (se WhatsApp accetta "jid"). */
    fun buildMultiIntent(ctx: Context, photos: List<Uri>, caption: String, phone: String?): Intent {
        if (photos.size == 1) return buildIntent(ctx, photos[0], caption, phone)
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/jpeg"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(photos))
            if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
            clipData = ClipData.newRawUri("foto", photos[0]).apply { photos.drop(1).forEach { addItem(ClipData.Item(it)) } }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val pkg = installedPackage(ctx) ?: return Intent.createChooser(send, "Condividi foto")
        send.setPackage(pkg)
        PhoneNumbers.forWhatsApp(phone)?.let { send.putExtra("jid", "$it@s.whatsapp.net") }
        return send
    }

    /** Intent che apre la rubrica per scegliere un numero di telefono. */
    fun contactPickerIntent() = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)

    fun isAvailable(ctx: Context) = installedPackage(ctx) != null
}
