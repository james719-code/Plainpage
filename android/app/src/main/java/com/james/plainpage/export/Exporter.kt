package com.james.plainpage.export

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.james.plainpage.data.Document
import com.james.plainpage.data.Page
import com.james.plainpage.data.DocumentRepository
import com.james.plainpage.data.PageSize
import com.james.plainpage.data.PdfQuality
import com.james.plainpage.scan.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

/** Builds PDFs and JPEGs from a document and hands them to the share sheet or a chosen file. */
class Exporter(private val context: Context, private val repo: DocumentRepository) {

    private val dir get() = File(context.cacheDir, "exports").apply { mkdirs() }

    fun fileName(doc: Document, ext: String): String {
        val safe = doc.title.replace(Regex("[\\\\/:*?\"<>|]+"), " ").trim().take(80).ifEmpty { "Scan" }
        return "$safe.$ext"
    }

    suspend fun buildPdf(doc: Document, size: PageSize, quality: PdfQuality): File = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
        val pages = doc.pages.mapNotNull { p ->
            val file = repo.pageFile(doc.id, p.id)
            if (!file.exists()) return@mapNotNull null
            val (jpeg, iw, ih) = when (quality) {
                PdfQuality.FULL -> {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, o)
                    Triple(file.readBytes(), o.outWidth, o.outHeight)
                }
                PdfQuality.SMALL -> {
                    val b = ImageIO.decodeFile(file, 1500) ?: return@mapNotNull null
                    Triple(ImageIO.jpegBytes(b, 68), b.width, b.height).also { b.recycle() }
                }
            }
            layout(jpeg, iw, ih, size, p.words)
        }
        val out = File(dir, fileName(doc, "pdf"))
        out.outputStream().buffered().use { PdfWriter.write(pages, it, doc.title) }
        out
    }

    private fun layout(jpeg: ByteArray, iw: Int, ih: Int, size: PageSize, words: List<com.james.plainpage.ocr.core.OcrWord>): PdfPage {
        val landscape = iw > ih
        val (pw, ph, margin) = when (size) {
            PageSize.FIT -> {
                // Longest side 842 pt (A4 height), page exactly the shape of the scan.
                val s = 842f / maxOf(iw, ih)
                Triple(iw * s, ih * s, 0f)
            }
            PageSize.A4 -> if (landscape) Triple(842f, 595f, 18f) else Triple(595f, 842f, 18f)
            PageSize.LETTER -> if (landscape) Triple(792f, 612f, 18f) else Triple(612f, 792f, 18f)
        }
        val s = min((pw - 2 * margin) / iw, (ph - 2 * margin) / ih)
        val w = iw * s; val h = ih * s
        val x = (pw - w) / 2; val y = (ph - h) / 2
        val text = words.map { word ->
            val bh = (word.box.b - word.box.t) * h
            val fontSize = bh * 0.62f
            PdfText(
                word.text,
                x = x + word.box.l * w + bh * 0.1f,
                baseline = y + (1f - word.box.b) * h + bh * 0.28f,
                size = fontSize,
                width = (word.box.r - word.box.l) * w - bh * 0.2f,
            )
        }
        return PdfPage(jpeg, iw, ih, pw, ph, x, y, w, h, text)
    }

    suspend fun pageJpegs(doc: Document): List<File> = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
        val base = fileName(doc, "").removeSuffix(".")
        doc.pages.mapIndexedNotNull { i, p ->
            val src = repo.pageFile(doc.id, p.id)
            if (!src.exists()) null
            else File(dir, if (doc.pages.size == 1) "$base.jpg" else "$base ${i + 1}.jpg").also { src.copyTo(it, overwrite = true) }
        }
    }

    /**
     * Copies finished pages into the phone's gallery as separate JPEGs (Pictures/Plainpage).
     * Android 10+ needs no permission for this; older versions need WRITE_EXTERNAL_STORAGE,
     * which the caller requests first. Returns how many images were saved.
     */
    suspend fun saveToGallery(doc: Document, pages: List<Page> = doc.pages): Int = withContext(Dispatchers.IO) {
        val base = fileName(doc, "").removeSuffix(".")
        val stamp = System.currentTimeMillis()
        var saved = 0
        pages.forEach { p ->
            val src = repo.pageFile(doc.id, p.id)
            if (!src.exists()) return@forEach
            val index = doc.pages.indexOfFirst { it.id == p.id } + 1
            val name = if (doc.pages.size == 1) "$base.jpg" else "$base p$index.jpg"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$GALLERY_FOLDER")
                    put(MediaStore.Images.Media.DATE_TAKEN, stamp + index)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
                    ?: error("Gallery is not available")
                try {
                    resolver.openOutputStream(uri, "w")?.use { out -> src.inputStream().use { it.copyTo(out) } }
                        ?: error("Cannot write to gallery")
                    resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null); throw e
                }
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), GALLERY_FOLDER).apply { mkdirs() }
                var out = File(dir, name)
                var n = 2
                while (out.exists()) out = File(dir, name.removeSuffix(".jpg") + " ($n).jpg").also { n++ }
                src.copyTo(out)
                MediaScannerConnection.scanFile(context, arrayOf(out.path), arrayOf("image/jpeg"), null)
            }
            saved++
        }
        saved
    }

    fun shareIntent(files: List<File>, mime: String): Intent {
        val uris = files.map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) }
        val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        intent.type = mime
        intent.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(intent, null)
    }

    suspend fun saveTo(file: File, target: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(target, "w")?.use { out -> file.inputStream().use { it.copyTo(out) } }
            ?: error("Cannot write to $target")
    }

    companion object {
        const val GALLERY_FOLDER = "Plainpage"
    }
}
