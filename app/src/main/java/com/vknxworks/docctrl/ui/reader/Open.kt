package com.vknxworks.docctrl.ui.reader

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import com.vknxworks.docctrl.R
import com.vknxworks.docctrl.container
import com.vknxworks.docctrl.data.doc.ChosenFile
import com.vknxworks.docctrl.data.doc.KeptCopies
import com.vknxworks.docctrl.data.doc.PdfDoc
import com.vknxworks.docctrl.data.doc.Kind
import com.vknxworks.docctrl.data.doc.Kinds
import com.vknxworks.docctrl.data.doc.SaveResult
import com.vknxworks.docctrl.data.doc.SavePlace
import com.vknxworks.docctrl.ui.lock.AppLock
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/** What a document is, as far as the app that holds it says. */
data class DocFile(val uri: Uri, val name: String, val size: Long, val mime: String?, val kind: Kind?)

object Docs {
    /** The document's name, size and kind; null when it can't be read at all. */
    fun describe(context: Context, uri: Uri, fallbackName: String = ""): DocFile? {
        val cr = context.contentResolver
        var name = fallbackName
        var size = -1L
        runCatching {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        }
        if (name.isEmpty()) name = uri.lastPathSegment?.substringAfterLast('/') ?: "?"
        val mime = runCatching { cr.getType(uri) }.getOrNull()
        val head = runCatching { cr.openInputStream(uri)?.use { s -> s.readNBytes(4096) } }.getOrNull() ?: return null
        return DocFile(uri, name, size, mime, Kinds.kindFor(name, mime, head))
    }

    /** Keeps the permission to read [uri] after a restart (documents picked in DocCtrl's own file picker). */
    fun keep(context: Context, uri: Uri) {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    fun mimeFor(kind: Kind, name: String): String = when (kind) {
        Kind.PDF -> "application/pdf"
        Kind.EPUB -> "application/epub+zip"
        // As this phone calls it: its file page greys out a file that it knows under another name.
        Kind.COMIC -> when (val ext = Kinds.ext(name)) {
            "cbz" -> MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(ext) ?: "application/vnd.comicbook+zip"
            "cbt" -> MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(ext) ?: "application/x-cbt"
            else -> "application/vnd.comicbook+zip"
        }
        Kind.IMAGE -> when (Kinds.ext(name)) {
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "heic", "heif" -> "image/heif"
            "avif" -> "image/avif"
            else -> "image/jpeg"
        }
    }

    /** Hands the document to another app ("Open with"): Android's chooser lists every app that opens its type. */
    fun openWith(context: Context, uri: Uri, mime: String) {
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startOutside(context, Intent.createChooser(view, context.getString(R.string.open_with)), R.string.no_other_app)
    }

    fun share(context: Context, uri: Uri, mime: String, name: String) {
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newUri(context.contentResolver, name, uri)
        startOutside(context, Intent.createChooser(send, context.getString(R.string.share)), R.string.no_other_app)
    }

    /** A web page or e-mail address, in the browser or mail app, only after you said so. */
    fun openLink(context: Context, uri: String) {
        val u = Uri.parse(uri)
        if (u.scheme?.lowercase() !in setOf("http", "https", "mailto")) {
            Toast.makeText(context, R.string.link_failed, Toast.LENGTH_SHORT).show()
            return
        }
        startOutside(context, Intent(Intent.ACTION_VIEW, u).addCategory(Intent.CATEGORY_BROWSABLE), R.string.link_failed)
    }

    private fun startOutside(context: Context, intent: Intent, failed: Int) {
        try {
            AppLock.expectReturn()
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
        }
    }

    fun copy(context: Context, label: String, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text).apply { description.extras = android.os.PersistableBundle().apply { putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true) } })
    }

    /** Copies the document as it is to [to] (Save a copy). Picked itself, it stays as it is. */
    fun copyFile(context: Context, file: DocFile, to: Uri): SaveResult {
        if (to == file.uri) return if (runCatching { context.contentResolver.openInputStream(to)!!.close() }.isSuccess) SaveResult.SAVED else SaveResult.FAILED
        return save(context, file.name, to) { part ->
            context.contentResolver.openInputStream(file.uri)!!.use { i -> part.outputStream().use { o -> i.copyTo(o, 1 shl 16) } }
            true
        }
    }

    /** The PDF with its filled-in fields. */
    fun saveForm(context: Context, pdf: PdfDoc, name: String, to: Uri): SaveResult = save(context, name, to) { part ->
        kotlinx.coroutines.runBlocking { pdf.writeAndGoOn(part) }
    }

    private fun save(context: Context, name: String, to: Uri, write: (File) -> Boolean): SaveResult {
        val result = context.container.keptCopies.save(name, PickedFile(context, to), write)
        // The file page had just made it.
        if (result == SaveResult.FAILED) ChosenFile.deleteIfEmpty(context.contentResolver, to)
        return result
    }

    /** Says how a save ended; [SaveResult.KEPT] has a dialog of its own ([com.vknxworks.docctrl.ui.components.KeptCopyNotice]). */
    fun tell(context: Context, result: SaveResult) {
        if (result != SaveResult.KEPT) Toast.makeText(context, if (result == SaveResult.SAVED) R.string.saved else R.string.save_failed, Toast.LENGTH_SHORT).show()
    }

    /** A file from Android's file page. */
    class PickedFile(context: Context, private val uri: Uri) : SavePlace {
        private val cr = context.contentResolver
        override fun holds(part: File) = cr.openInputStream(uri)!!.use { KeptCopies.same(part, it) }
        override fun open(): OutputStream = cr.openOutputStream(uri, "wt")!!
        override fun length() = cr.openFileDescriptor(uri, "r")!!.use { it.statSize }
    }

    /**
     * Prints a PDF through Android's print service (a printer app or Save as PDF). [write] puts the document
     * (with any filled-in form) into the file the print service gives.
     */
    fun print(context: Context, name: String, pages: Int, write: (ParcelFileDescriptor) -> Boolean) {
        val pm = context.getSystemService(PrintManager::class.java) ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(old: PrintAttributes?, new: PrintAttributes?, cancel: CancellationSignal?, cb: LayoutResultCallback, extras: android.os.Bundle?) {
                if (cancel?.isCanceled == true) { cb.onLayoutCancelled(); return }
                cb.onLayoutFinished(PrintDocumentInfo.Builder(name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(pages).build(), old != new)
            }

            override fun onWrite(range: Array<out PageRange>?, dest: ParcelFileDescriptor, cancel: CancellationSignal?, cb: WriteResultCallback) {
                if (write(dest)) cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) else cb.onWriteFailed(null)
            }
        }
        AppLock.expectReturn()
        runCatching { pm.print(name, adapter, null) }
    }

    /** Copies [from] into an open descriptor (printing the file as it is). */
    fun copyInto(context: Context, from: Uri, dest: ParcelFileDescriptor): Boolean = runCatching {
        context.contentResolver.openInputStream(from)!!.use { i -> FileOutputStream(dest.fileDescriptor).use { o -> i.copyTo(o, 1 shl 16) } }
    }.isSuccess
}
