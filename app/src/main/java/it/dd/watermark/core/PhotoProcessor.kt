package it.dd.watermark.core

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import it.dd.watermark.media.MediaImage
import it.dd.watermark.media.MediaRepository

sealed class ProcessResult {
    data class Success(val output: Uri, val width: Int, val height: Int, val note: String?) : ProcessResult()
    data class Skipped(val reason: String) : ProcessResult()
    data class Failure(val message: String) : ProcessResult()
}

class PhotoProcessor(private val ctx: Context) {
    private val resolver = ctx.contentResolver

    /**
     * @param edit modifiche manuali (ritaglio, colore, dimensione); null = foto intera come scattata
     * @param logo null = salva senza logo
     */
    fun process(
        src: MediaImage, cfg: WatermarkConfig, logo: Bitmap?, jpegQuality: Int, album: String,
        edit: PhotoEdit? = null,
        tags: PhotoTags? = null,
        text: TextStamp? = null,
        figurina: FigurinaSpec? = null,
    ): ProcessResult {
        val readUri = originalUri(src.uri)
        val exif = readExif(readUri)
        if (edit == null && Naming.isMarked(exif[ExifInterface.TAG_SOFTWARE])) {
            return ProcessResult.Skipped("Foto già marcata da DCD Watermark")
        }
        val notes = ArrayList<String>()
        var bitmap = try {
            decode(readUri, 1)
        } catch (oom: OutOfMemoryError) {
            notes += "risoluzione dimezzata per memoria insufficiente"
            decode(readUri, 2)
        }
        if (src.mime?.contains("heic") == true || src.mime?.contains("heif") == true) notes += "HEIF convertito in JPEG"
        try {
            if (Build.VERSION.SDK_INT >= 34 && bitmap.gainmap != null) {
                // Ultra HDR: la gain map amplificherebbe il logo in modo imprevedibile, quindi viene rimossa.
                bitmap.gainmap = null
                notes += "Ultra HDR salvato come SDR"
            }
            if (edit != null && !edit.isIdentity) {
                val edited = EditRenderer.render(bitmap, edit)
                bitmap.recycle()
                bitmap = edited
            }
            if (figurina != null && figurina.enabled) FigurinaRenderer.draw(bitmap, figurina, FigurinaRenderer.assets(ctx))
            if (logo != null) WatermarkRenderer.draw(bitmap, logo, cfg, src.key.hashCode().toLong())
            if (text != null && !text.isEmpty) TextStampRenderer.draw(bitmap, text)
            val outMime = Naming.outputMime(src.mime)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, Naming.outputName(src.displayName, src.mime, tags?.fileHint().orEmpty()))
                put(MediaStore.Images.Media.MIME_TYPE, outMime)
                put(MediaStore.Images.Media.RELATIVE_PATH, Naming.relativePathFor(album))
                put(MediaStore.Images.Media.IS_PENDING, 1)
                if (src.dateTaken > 0) put(MediaStore.Images.Media.DATE_TAKEN, src.dateTaken)
            }
            val out = resolver.insert(MediaRepository.collection, values)
                ?: return ProcessResult.Failure("Impossibile creare il file in ${Naming.relativePathFor(album)}")
            try {
                resolver.openOutputStream(out)!!.use { os ->
                    val fmt = if (outMime == "image/png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    check(bitmap.compress(fmt, jpegQuality, os)) { "Codifica immagine fallita" }
                }
                if (outMime == "image/jpeg") writeExif(out, exif, bitmap.width, bitmap.height, tags?.description())
                resolver.update(out, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(out, null, null) }
                throw t
            }
            return ProcessResult.Success(out, bitmap.width, bitmap.height, notes.joinToString(", ").ifEmpty { null })
        } finally {
            bitmap.recycle()
        }
    }

    /** Con ACCESS_MEDIA_LOCATION concesso, chiede a MediaStore il file non censurato (coordinate GPS incluse). */
    private fun originalUri(uri: Uri): Uri {
        val isMediaStore = uri.authority == MediaStore.AUTHORITY && uri.pathSegments.none { it == "picker" }
        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_MEDIA_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return if (isMediaStore && granted) runCatching { MediaStore.setRequireOriginal(uri) }.getOrDefault(uri) else uri
    }

    private fun readExif(uri: Uri): Map<String, String> = runCatching {
        resolver.openInputStream(uri)!!.use { input ->
            val e = ExifInterface(input)
            (ExifTags.COPIED + ExifInterface.TAG_SOFTWARE).mapNotNull { tag -> e.getAttribute(tag)?.let { tag to it } }.toMap()
        }
    }.getOrDefault(emptyMap())

    private fun decode(uri: Uri, sample: Int): Bitmap {
        val source = ImageDecoder.createSource(resolver, uri)
        // ImageDecoder applica già l'orientamento EXIF: i pixel risultanti sono dritti.
        val bmp = ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
            if (sample > 1) decoder.setTargetSampleSize(sample)
        }
        if (bmp.config == Bitmap.Config.ARGB_8888) return bmp
        val copy = bmp.copy(Bitmap.Config.ARGB_8888, true)
        bmp.recycle()
        return copy
    }

    private fun writeExif(out: Uri, src: Map<String, String>, w: Int, h: Int, description: String? = null) {
        runCatching {
            resolver.openFileDescriptor(out, "rw")!!.use { pfd ->
                val e = ExifInterface(pfd.fileDescriptor)
                src.forEach { (tag, value) -> if (tag != ExifInterface.TAG_SOFTWARE) e.setAttribute(tag, value) }
                e.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                e.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, w.toString())
                e.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, h.toString())
                e.setAttribute(ExifInterface.TAG_SOFTWARE, Naming.SOFTWARE_TAG)
                if (!description.isNullOrBlank()) {
                    e.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, description)
                    e.setAttribute(ExifInterface.TAG_USER_COMMENT, description)
                }
                e.saveAttributes()
            }
        }
    }
}
