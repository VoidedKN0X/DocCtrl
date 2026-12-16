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
import android.widget.Toast
import com.vknxworks.docctrl.R
import com.vknxworks.docctrl.data.doc.Kind
import com.vknxworks.docctrl.data.doc.Kinds
import com.vknxworks.docctrl.ui.lock.AppLock
import java.io.FileOutputStream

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
        Kind.COMIC -> if (Kinds.ext(name) == "cbt") "application/x-cbt" else "application/vnd.comicbook+zip"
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

    /** Copies the document as it is to [to] (Save a copy). */
    fun copyFile(context: Context, from: Uri, to: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(from)!!.use { i -> context.contentResolver.openOutputStream(to, "wt")!!.use { o -> i.copyTo(o, 1 shl 16) } }
    }.isSuccess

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
