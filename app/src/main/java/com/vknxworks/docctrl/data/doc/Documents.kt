package com.vknxworks.docctrl.data.doc

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.RenderParams
import android.graphics.pdf.models.FormEditRecord
import android.graphics.pdf.models.FormWidgetInfo
import android.graphics.pdf.models.selection.SelectionBoundary
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.ext.SdkExtensions
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.concurrent.Executors

/** A word or more of text on a page, with where its lines are. */
data class TextPiece(val text: String, val rects: List<PageRect>)

/** A form field on a page, as PdfRenderer reports it. */
data class FormField(
    val index: Int,
    val type: Int,
    val rect: PageRect,
    val value: String,
    val readOnly: Boolean,
    val multiline: Boolean,
    val multiSelect: Boolean,
    val editable: Boolean,
    val maxLength: Int,
    val options: List<Pair<String, Boolean>>,
    val label: String,
)

/** What PdfRenderer finds on one page: its links and form fields. */
data class PageInfo(val links: List<LinkArea>, val fields: List<FormField>)

/**
 * A document shown as pages: a PDF, a comic book archive or one picture. Page sizes are in points (pictures:
 * pixels). Pages are drawn on a background thread of their own.
 */
abstract class PagedDoc : Closeable {
    abstract val kind: Kind
    abstract val pageCount: Int
    abstract fun pageSize(i: Int): Pair<Float, Float>
    /** The document's own page labels, when it has them. */
    open val labels: List<String>? = null

    /** [region] of page [i] (in points), drawn into a [w] x [h] bitmap. */
    abstract suspend fun render(i: Int, w: Int, h: Int, region: RectF? = null): Bitmap?
}

class PdfDoc private constructor(
    @Volatile private var source: Source,
    private val sizes: List<Pair<Float, Float>>,
    private val password: String?,
) : PagedDoc() {
    /** The file as it's read: pages, and its structure (outline, labels, properties) with a descriptor of its own for other threads. */
    private class Source(val pfd: ParcelFileDescriptor, val renderer: PdfRenderer, val meta: PdfMeta?, val metaPfd: ParcelFileDescriptor?) {
        fun close() {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
            runCatching { metaPfd?.close() }
        }
    }

    private val renderer get() = source.renderer
    val meta: PdfMeta? get() = source.meta
    val protected: Boolean get() = password != null

    /** Descriptors of files read before ([goOnFrom]); another thread may still be reading one. */
    private val earlier = mutableListOf<ParcelFileDescriptor>()

    override val kind = Kind.PDF
    override val pageCount get() = sizes.size
    override fun pageSize(i: Int) = sizes.getOrElse(i) { 612f to 792f }
    override val labels: List<String>? by lazy { meta?.pageLabels(pageCount) }

    /** PdfRenderer isn't thread-safe: everything it does runs on this one thread, in order. */
    private val thread = Executors.newSingleThreadExecutor { r -> Thread(r, "docctrl-pdf").apply { priority = Thread.NORM_PRIORITY - 1 } }
    private val dispatcher = thread.asCoroutineDispatcher()
    @Volatile private var closed = false

    /** Form fields were changed in this session (the document now differs from the file). */
    @Volatile var formChanged = false
        private set

    val formType: Int get() = if (hasExt) runCatching { renderer.pdfFormType }.getOrDefault(0) else 0
    val linearized: Boolean get() = hasExt && runCatching { renderer.documentLinearizationType == PdfRenderer.DOCUMENT_LINEARIZED_TYPE_LINEARIZED }.getOrDefault(false)

    private suspend fun <T> onPage(i: Int, f: (PdfRenderer.Page) -> T): T? = withContext(dispatcher) {
        if (closed || i !in 0 until pageCount) return@withContext null
        runCatching { renderer.openPage(i).use(f) }.getOrNull()
    }

    override suspend fun render(i: Int, w: Int, h: Int, region: RectF?): Bitmap? = onPage(i) { page ->
        val bmp = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        val (pw, ph) = page.width.toFloat() to page.height.toFloat()
        val r = region ?: RectF(0f, 0f, pw, ph)
        val m = Matrix()
        m.setScale(w / r.width(), h / r.height())
        m.preTranslate(-r.left, -r.top)
        if (hasExt) {
            var flags = RenderParams.FLAG_RENDER_HIGHLIGHT_ANNOTATIONS or RenderParams.FLAG_RENDER_TEXT_ANNOTATIONS
            if (hasExt18) flags = flags or RenderParams.FLAG_RENDER_FREETEXT_ANNOTATIONS or RenderParams.FLAG_RENDER_STAMP_ANNOTATIONS
            page.render(bmp, null, m, RenderParams.Builder(RenderParams.RENDER_MODE_FOR_DISPLAY).setRenderFlags(flags).build())
        } else {
            page.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
        bmp
    }

    /** The page's text, piece by piece. */
    suspend fun text(i: Int): List<TextPiece> = if (!hasExt) emptyList() else onPage(i) { page ->
        page.textContents.map { t -> TextPiece(t.text, t.bounds.map { it.toPageRect() }) }
    }.orEmpty()

    /** Where [query] is on page [i]: one entry per match, with its lines. */
    suspend fun search(i: Int, query: String): List<List<PageRect>> = if (!hasExt) emptyList() else onPage(i) { page ->
        page.searchText(query).map { m -> m.bounds.map { it.toPageRect() } }
    }.orEmpty()

    /** The text between two points (a word when both are the same point), with its lines. */
    suspend fun select(i: Int, from: Pair<Float, Float>, to: Pair<Float, Float>): TextPiece? = if (!hasExt) null else onPage(i) { page ->
        val sel = page.selectContent(
            SelectionBoundary(Point(from.first.toInt(), from.second.toInt())),
            SelectionBoundary(Point(to.first.toInt(), to.second.toInt())),
        ) ?: return@onPage null
        val parts = sel.selectedTextContents
        if (parts.isEmpty()) return@onPage null
        TextPiece(parts.joinToString("") { it.text }, parts.flatMap { p -> p.bounds.map { it.toPageRect() } })
    }

    /** Links (web and inside the document) and form fields on page [i]. */
    suspend fun info(i: Int): PageInfo = onPage(i) { page ->
        if (!hasExt) return@onPage PageInfo(emptyList(), emptyList())
        val links = ArrayList<LinkArea>()
        runCatching {
            page.linkContents.forEach { l -> l.bounds.forEach { links += LinkArea(it.toPageRect(), Target.Uri(l.uri.toString())) } }
            page.gotoLinks.forEach { g ->
                val d = g.destination
                // pdfium gives the destination in PDF space (from the bottom); DocCtrl counts from the top.
                val ph = sizes.getOrNull(d.pageNumber)?.second
                val top = if (ph != null && d.yCoordinate in 0f..ph) ph - d.yCoordinate else null
                g.bounds.forEach { links += LinkArea(it.toPageRect(), Target.Page(d.pageNumber, top, null)) }
            }
        }
        val fields = runCatching { page.formWidgetInfos.map { it.toField() } }.getOrDefault(emptyList())
        PageInfo(links, fields)
    } ?: PageInfo(emptyList(), emptyList())

    /** Changes a form field; true when the page changed (draw it again). */
    suspend fun editForm(i: Int, field: FormField, text: String? = null, indices: IntArray? = null, click: Pair<Float, Float>? = null): Boolean =
        if (!hasExt) false else onPage(i) { page ->
            val rec = when {
                text != null -> FormEditRecord.Builder(FormEditRecord.EDIT_TYPE_SET_TEXT, i, field.index).setText(text).build()
                indices != null -> FormEditRecord.Builder(FormEditRecord.EDIT_TYPE_SET_INDICES, i, field.index).setSelectedIndices(indices).build()
                else -> {
                    val (x, y) = click ?: ((field.rect.left + field.rect.right) / 2 to (field.rect.top + field.rect.bottom) / 2)
                    FormEditRecord.Builder(FormEditRecord.EDIT_TYPE_CLICK, i, field.index).setClickPoint(Point(x.toInt(), y.toInt())).build()
                }
            }
            page.applyEdit(rec)
            formChanged = true
            true
        } == true

    /** Writes the document with the filled-in form to [out]. */
    suspend fun write(out: ParcelFileDescriptor): Boolean = withContext(dispatcher) {
        if (closed || !hasExt) return@withContext false
        runCatching { renderer.write(out, false) }.isSuccess
    }

    /**
     * Writes the document with the filled-in form to [file] and reads from that one from now on. pdfium reads a page only when
     * it's needed, so the file it has open must not change under it, and the one you save to can be that same file. False,
     * and nothing changed here, when it can't be written or what was written can't be opened. [file] may be renamed or
     * deleted afterwards.
     */
    suspend fun writeAndGoOn(file: File): Boolean = withContext(dispatcher) {
        if (closed || !hasExt) return@withContext false
        val next = runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE).use { renderer.write(it, false) }
            open({ ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) }, password)
        }.getOrNull() ?: return@withContext false
        if (next.renderer.pageCount != pageCount) {
            next.close()
            return@withContext false
        }
        val old = source
        source = next
        runCatching { old.renderer.close() }
        runCatching { old.pfd.close() }
        old.metaPfd?.let { earlier += it }
        true
    }

    override fun close() {
        if (closed) return
        thread.execute {
            closed = true
            source.close()
            earlier.forEach { runCatching { it.close() } }
        }
        thread.shutdown()
    }

    private fun RectF.toPageRect() = PageRect(left, top, right, bottom)

    private fun FormWidgetInfo.toField() = FormField(
        index = widgetIndex,
        type = widgetType,
        rect = PageRect(widgetRect.left.toFloat(), widgetRect.top.toFloat(), widgetRect.right.toFloat(), widgetRect.bottom.toFloat()),
        value = textValue ?: "",
        readOnly = isReadOnly,
        multiline = isMultiLineText,
        multiSelect = isMultiSelect,
        editable = isEditableText,
        maxLength = maxLength,
        options = listItems.map { it.label to it.isSelected },
        label = accessibilityLabel ?: "",
    )

    companion object {
        /** PdfRenderer's text, search, links and forms (Android 15's S extension 13). */
        val hasExt: Boolean = Build.VERSION.SDK_INT >= 35 && SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13
        /** Drawing stamps and text boxes (S extension 18). */
        private val hasExt18: Boolean = Build.VERSION.SDK_INT >= 35 && SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 18

        /** Opens a PDF; throws [PdfPasswordException] when it needs a (different) password. */
        fun open(context: Context, uri: Uri, password: String?): PdfDoc {
            val s = open({ context.contentResolver.openFileDescriptor(uri, "r") ?: throw IOException("can't open") }, password)
            try {
                val sizes = (0 until s.renderer.pageCount).map { i -> s.renderer.openPage(i).use { it.width.toFloat() to it.height.toFloat() } }
                return PdfDoc(s, sizes, password)
            } catch (e: Throwable) {
                s.close()
                throw e
            }
        }

        private fun open(descriptor: () -> ParcelFileDescriptor, password: String?): Source {
            val pfd = descriptor()
            try {
                val renderer = try {
                    if (password != null && hasExt) PdfRenderer(pfd, LoadParams.Builder().setPassword(password).build()) else PdfRenderer(pfd)
                } catch (e: SecurityException) {
                    throw PdfPasswordException()
                }
                // A second descriptor for reading the file's structure (outline, labels, properties) on other threads.
                val p2 = runCatching(descriptor).getOrNull()
                val meta = p2?.let { runCatching { PdfMeta(PdfFile(ChannelSource(FileInputStream(it.fileDescriptor).channel), password)) }.getOrNull() }
                if (meta == null) runCatching { p2?.close() }
                return Source(pfd, renderer, meta, if (meta != null) p2 else null)
            } catch (e: Throwable) {
                runCatching { pfd.close() }
                throw e
            }
        }
    }
}

/** Pictures as pages: a comic book archive (in natural name order) or a single picture. */
class ImageDoc private constructor(
    override val kind: Kind,
    private val pfd: ParcelFileDescriptor,
    private val archive: Archive?,
    private val entries: List<ArchiveEntry>,
    private val sizes: MutableList<Pair<Float, Float>>,
) : PagedDoc() {
    override val pageCount get() = sizes.size
    override fun pageSize(i: Int) = sizes.getOrElse(i) { 1000f to 1500f }
    private val src = ChannelSource(FileInputStream(pfd.fileDescriptor).channel)
    private val io = Executors.newFixedThreadPool(2).asCoroutineDispatcher()
    @Volatile private var closed = false

    /** The picture's file: the entry's bytes, or the whole file for a single picture. */
    fun bytes(i: Int): ByteArray? = runCatching {
        if (archive != null) archive.read(entries[i]) else src.readFully(0, minOf(src.size, 256L * 1024 * 1024).toInt())
    }.getOrNull()

    fun name(i: Int): String = entries.getOrNull(i)?.name ?: ""

    override suspend fun render(i: Int, w: Int, h: Int, region: RectF?): Bitmap? = withContext(io) {
        if (closed || i !in 0 until pageCount) return@withContext null
        val b = bytes(i) ?: return@withContext null
        runCatching {
            val (pw, ph) = pageSize(i)
            val r = region ?: RectF(0f, 0f, pw, ph)
            // Decode only what's needed: a power-of-two smaller picture of only the region.
            var sample = 1
            while (r.width() / (sample * 2) >= w && r.height() / (sample * 2) >= h) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val part = runCatching {
                @Suppress("DEPRECATION")
                val dec = BitmapRegionDecoder.newInstance(b, 0, b.size)
                try {
                    dec.decodeRegion(Rect(r.left.toInt(), r.top.toInt(), r.right.toInt().coerceAtMost(dec.width), r.bottom.toInt().coerceAtMost(dec.height)), opts)
                } finally {
                    dec.recycle()
                }
            }.getOrNull() ?: run {
                // GIF, BMP and others without a region decoder: the whole picture, then the region.
                val whole = BitmapFactory.decodeByteArray(b, 0, b.size, opts) ?: return@runCatching null
                val s = 1f / sample
                Bitmap.createBitmap(whole, (r.left * s).toInt().coerceIn(0, whole.width - 1), (r.top * s).toInt().coerceIn(0, whole.height - 1),
                    (r.width() * s).toInt().coerceIn(1, whole.width - (r.left * s).toInt().coerceIn(0, whole.width - 1)),
                    (r.height() * s).toInt().coerceIn(1, whole.height - (r.top * s).toInt().coerceIn(0, whole.height - 1)))
            }
            if (part.width == w && part.height == h) return@runCatching part
            val out = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            out.eraseColor(Color.WHITE)
            Canvas(out).drawBitmap(part, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
            out
        }.getOrNull()
    }

    override fun close() {
        closed = true
        io.close()
        runCatching { pfd.close() }
    }

    companion object {
        private val PICTURES = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic", "heif", "avif")

        fun isPicture(name: String): Boolean {
            val base = name.substringAfterLast('/')
            return !base.startsWith(".") && !name.contains("__MACOSX/") && Kinds.ext(name) in PICTURES
        }

        fun openComic(context: Context, uri: Uri): ImageDoc {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: throw IOException("can't open")
            try {
                val src = ChannelSource(FileInputStream(pfd.fileDescriptor).channel)
                val archive = Archive.open(src)
                val pics = archive.entries.filter { isPicture(it.name) }.sortedWith { a, b -> Kinds.naturalCompare(a.name, b.name) }
                if (pics.isEmpty()) throw IOException("no pictures")
                val sizes = pics.map { e ->
                    val head = runCatching { archive.readHead(e, 65536) }.getOrNull()
                    val s = head?.let { ImageSize.of(it) } ?: head?.let { boundsOf(it) }
                    s?.let { it.first.toFloat() to it.second.toFloat() } ?: (1000f to 1500f)
                }.toMutableList()
                return ImageDoc(Kind.COMIC, pfd, archive, pics, sizes)
            } catch (e: Throwable) {
                runCatching { pfd.close() }
                throw e
            }
        }

        fun openImage(context: Context, uri: Uri): ImageDoc {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: throw IOException("can't open")
            try {
                val src = ChannelSource(FileInputStream(pfd.fileDescriptor).channel)
                val head = src.readFully(0, minOf(src.size, 65536L).toInt())
                val size = ImageSize.of(head) ?: run {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, o)
                    if (o.outWidth > 0) o.outWidth to o.outHeight else null
                } ?: throw IOException("not a picture")
                return ImageDoc(Kind.IMAGE, pfd, null, emptyList(), mutableListOf(size.first.toFloat() to size.second.toFloat()))
            } catch (e: Throwable) {
                runCatching { pfd.close() }
                throw e
            }
        }

        private fun boundsOf(b: ByteArray): Pair<Int, Int>? {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(b, 0, b.size, o)
            return if (o.outWidth > 0) o.outWidth to o.outHeight else null
        }
    }
}

/** Opens an EPUB book from [uri]. */
fun openBook(context: Context, uri: Uri): Pair<Book, ParcelFileDescriptor> {
    val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: throw IOException("can't open")
    try {
        return Epub.open(ChannelSource(FileInputStream(pfd.fileDescriptor).channel)) to pfd
    } catch (e: Throwable) {
        runCatching { pfd.close() }
        throw e
    }
}
