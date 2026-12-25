package com.vknxworks.docctrl.ui.reader

import android.content.Context
import android.graphics.pdf.models.FormWidgetInfo
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.docctrl.R
import com.vknxworks.docctrl.container
import com.vknxworks.docctrl.data.Bookmark
import com.vknxworks.docctrl.data.doc.FormField
import com.vknxworks.docctrl.data.doc.Kind
import com.vknxworks.docctrl.data.doc.LinkArea
import com.vknxworks.docctrl.data.doc.Note
import com.vknxworks.docctrl.data.doc.PageInfo
import com.vknxworks.docctrl.data.doc.PageRect
import com.vknxworks.docctrl.data.doc.PagedDoc
import com.vknxworks.docctrl.data.doc.PdfDoc
import com.vknxworks.docctrl.data.doc.Target
import com.vknxworks.docctrl.data.doc.TextPiece
import com.vknxworks.docctrl.data.settings.Fit
import com.vknxworks.docctrl.data.settings.PageColours
import com.vknxworks.docctrl.data.settings.Scroll
import com.vknxworks.docctrl.ui.components.CtrlSquareButton
import com.vknxworks.docctrl.ui.lock.findActivity
import com.vknxworks.docctrl.ui.components.CtrlTextField
import com.vknxworks.docctrl.ui.nav.LocalNavigator
import com.vknxworks.docctrl.ui.theme.CtrlColors
import com.vknxworks.docctrl.ui.theme.CtrlType
import com.vknxworks.docctrl.ui.theme.LocalCtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** A search match: its page and lines. */
data class Hit(val page: Int, val rects: List<PageRect>)

/** Text you selected: on [page], from one point to another (in points), and what's between them. */
data class Selection(val page: Int, val from: Pair<Float, Float>, val to: Pair<Float, Float>, val piece: TextPiece)

/** Sheets and dialogs of the reader. */
sealed class ReaderPopup {
    data object Menu : ReaderPopup()
    data object Colours : ReaderPopup()
    data object Contents : ReaderPopup()
    data object Pages : ReaderPopup()
    data object Props : ReaderPopup()
    data object GoTo : ReaderPopup()
    data object AddBookmark : ReaderPopup()
    data object Leave : ReaderPopup()
    data class Link(val uri: String) : ReaderPopup()
    data class Message(val text: String) : ReaderPopup()
    data class ShowNote(val note: Note) : ReaderPopup()
    data class Field(val page: Int, val field: FormField) : ReaderPopup()
}

/**
 * The reader for PDFs, comic books and pictures: the pages in one long column (or one at a time), pinch and
 * double-tap zoom, the top bar with search and the menu, the page number pill and fast scroller, text selection,
 * links, notes and form fields, and presentation mode. Where you were is saved to the recent documents.
 */
@Composable
fun PagedReader(doc: PagedDoc, file: DocFile, startPage: Int) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val uri = file.uri.toString()
    val recent = remember { c.recents.get(uri) }
    val appDark = LocalCtrlColors.current.isDark
    val accent = CtrlColors.Accent
    val pdf = doc as? PdfDoc
    val count = doc.pageCount
    val docKey = remember { "$uri#${System.nanoTime()}" }

    // Where you were and how you had it, else the settings.
    var fit by remember { mutableStateOf(Fit.entries.firstOrNull { it.key == recent?.fit } ?: settings.fit) }
    var zoom by remember { mutableFloatStateOf(if (recent?.fit == "free") recent.zoom.coerceIn(MIN_ZOOM, MAX_ZOOM) else 1f) }
    var quarter by remember { mutableIntStateOf((recent?.rotation ?: 0) % 4) }
    var single by remember { mutableStateOf((recent?.scroll ?: settings.scroll.key) == Scroll.SINGLE.key || doc.kind == Kind.IMAGE) }
    var colours by remember { mutableStateOf(PageColours.entries.firstOrNull { it.key == recent?.colours } ?: settings.colours) }
    var ownScroll by remember { mutableStateOf(recent?.scroll) }
    var ownColours by remember { mutableStateOf(recent?.colours) }
    val filter = pageFilter(colours, appDark)
    val firstPage = (if (startPage >= 0) startPage else recent?.page ?: 0).coerceIn(0, (count - 1).coerceAtLeast(0))

    var chrome by remember { mutableStateOf(true) }
    var popup by remember { mutableStateOf<ReaderPopup?>(null) }
    var presenting by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(firstPage) }
    val back = remember { mutableStateListOf<Int>() }
    var settled by remember { mutableStateOf(true) }
    val versions = remember { mutableStateMapOf<Int, Int>() }

    // Search
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val hits = remember { mutableStateListOf<Hit>() }
    var hitIndex by remember { mutableIntStateOf(-1) }
    var searchRunning by remember { mutableStateOf(false) }
    var searchJob by remember { mutableStateOf<Job?>(null) }

    var selection by remember { mutableStateOf<Selection?>(null) }
    var bookmarks by remember { mutableStateOf(recent?.bookmarks ?: emptyList()) }
    // The list couldn't be opened at first and can now: its bookmarks join the ones made meanwhile.
    val listShut by c.recents.unreadable.collectAsStateWithLifecycle()
    LaunchedEffect(listShut) { if (!listShut) c.recents.get(uri)?.let { bookmarks = it.bookmarks } }

    // What PdfRenderer and the file say about each page: links and fields, notes and what links really do.
    val infos = remember { mutableStateMapOf<Int, PageInfo>() }
    val fileLinks = remember { HashMap<Int, List<LinkArea>>() }
    val fileNotes = remember { HashMap<Int, List<Note>>() }

    // Keep the screen on while reading.
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    fun saveState() {
        c.recents.update(uri) {
            it.copy(
                name = file.name, kind = doc.kind.key, pages = count, page = page,
                fit = if (zoom != 1f) "free" else fit.key, zoom = zoom, rotation = quarter,
                scroll = ownScroll, colours = ownColours,
                position = if (count > 1) page.toFloat() / (count - 1) else 0f,
                opened = if (it.opened == 0L) System.currentTimeMillis() else it.opened,
            )
        }
    }
    LaunchedEffect(Unit) {
        c.recents.update(uri) {
            it.copy(name = file.name, kind = doc.kind.key, pages = count, opened = System.currentTimeMillis())
        }
        // The first page's picture for Recent.
        if (settings.rememberRecents) {
            val f = c.recents.thumbFile(uri)
            if (!f.exists()) {
                val (pw, ph) = doc.pageSize(0)
                val w = 240
                doc.render(0, w, (w * ph / pw).roundToInt().coerceIn(1, 720))?.let { b ->
                    withContext(Dispatchers.IO) { runCatching { f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) } } }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { listOf(page, quarter, zoom, fit, ownScroll, ownColours) }.distinctUntilChanged().collectLatest {
            delay(800)
            saveState()
        }
    }
    DisposableEffect(Unit) { onDispose { saveState() } }

    // The column of pages or the pager, whichever shows.
    val listState = rememberLazyListState(firstPage)
    val pager = rememberPagerState(firstPage) { count }
    val hScroll = rememberScrollState()

    fun scrollTo(p: Int, top: Float? = null) {
        val target = p.coerceIn(0, count - 1)
        scope.launch {
            if (single) pager.scrollToPage(target)
            else listState.scrollToItem(target, ((top ?: 0f) * pageScale(doc, target, fit, zoom, quarter, view.width, view.height)).roundToInt().coerceAtLeast(0))
        }
    }

    fun jump(p: Int, top: Float? = null) {
        back += page
        scrollTo(p, top)
    }

    fun showHit(i: Int) {
        val h = hits.getOrNull(i) ?: return
        hitIndex = i
        val top = h.rects.minOfOrNull { it.top }?.minus(48f)?.coerceAtLeast(0f)
        scrollTo(h.page, top)
    }

    fun startSearch() {
        searchJob?.cancel()
        hits.clear()
        hitIndex = -1
        selection = null
        val q = query.trim()
        if (q.isEmpty() || pdf == null) return
        searchJob = scope.launch {
            searchRunning = true
            // From the page you're on, round to the start.
            val order = (page until count) + (0 until page)
            val found = ArrayList<Hit>()
            for (p in order) {
                val rects = pdf.search(p, q)
                if (rects.isNotEmpty()) {
                    val pageHits = rects.map { Hit(p, it) }
                    found += pageHits
                    hits.clear()
                    hits.addAll(found.sortedWith(compareBy({ (it.page - page + count) % count }, { it.rects.firstOrNull()?.top ?: 0f })))
                    if (hitIndex < 0) showHit(0)
                }
            }
            searchRunning = false
        }
    }

    fun toggleBookmark() {
        if (!settings.rememberRecents) {
            Toast.makeText(context, R.string.bookmarks_need_recents, Toast.LENGTH_LONG).show()
            return
        }
        if (bookmarks.any { it.page == page }) {
            val at = page
            bookmarks = bookmarks.filter { it.page != at }
            c.recents.update(uri) { it.without { b -> b.page == at } }
            Toast.makeText(context, R.string.bookmark_removed, Toast.LENGTH_SHORT).show()
        } else {
            popup = ReaderPopup.AddBookmark
        }
    }

    // Opening a page's links, fields and notes as they come into view.
    LaunchedEffect(page, pdf) {
        if (pdf == null) return@LaunchedEffect
        for (p in listOf(page, page + 1, page - 1)) {
            if (p !in 0 until count || p in infos) continue
            infos[p] = pdf.info(p)
            val meta = pdf.meta
            if (meta != null) withContext(Dispatchers.IO) {
                fileLinks[p] = meta.links(p)
                fileNotes[p] = meta.notes(p)
            }
        }
    }

    fun follow(t: Target) {
        when (t) {
            is Target.Page -> jump(t.page, t.top)
            is Target.Uri -> popup = ReaderPopup.Link(t.uri)
            is Target.Script -> popup = ReaderPopup.Message(context.getString(R.string.link_script))
            is Target.Launch -> popup = ReaderPopup.Message(context.getString(R.string.link_launch))
            is Target.Remote -> popup = ReaderPopup.Message(context.getString(R.string.link_remote, t.file.ifBlank { "?" }))
            is Target.Action -> when (t.name) {
                "NextPage" -> jump(page + 1)
                "PrevPage" -> jump(page - 1)
                "FirstPage" -> jump(0)
                "LastPage" -> jump(count - 1)
                "GoBack" -> back.removeLastOrNull()?.let { scrollTo(it) }
                "Find" -> searching = true
            }
            Target.None -> {}
        }
    }

    /** A tap on page [p] at (x, y) in points: a field, a link, a note, or the bars on and off. */
    fun tapped(p: Int, x: Float, y: Float) {
        if (selection != null) { selection = null; return }
        val info = infos[p]
        val field = info?.fields?.firstOrNull { it.rect.contains(x, y) }
        if (field != null && field.type != FormWidgetInfo.WIDGET_TYPE_PUSHBUTTON) {
            when {
                field.type == FormWidgetInfo.WIDGET_TYPE_SIGNATURE -> popup = ReaderPopup.Message(context.getString(R.string.field_signature))
                field.readOnly -> popup = ReaderPopup.Message(context.getString(R.string.field_read_only))
                field.type == FormWidgetInfo.WIDGET_TYPE_CHECKBOX || field.type == FormWidgetInfo.WIDGET_TYPE_RADIOBUTTON -> scope.launch {
                    if (pdf?.editForm(p, field, click = x to y) == true) {
                        versions[p] = (versions[p] ?: 0) + 1
                        infos[p] = pdf.info(p)
                    }
                }
                else -> popup = ReaderPopup.Field(p, field)
            }
            return
        }
        // What the file says a link does wins: scripts and programs are refused, not ignored.
        val fl = fileLinks[p]?.firstOrNull { it.rect.grow(6f).contains(x, y) }
        val link = fl ?: info?.links?.firstOrNull { it.rect.grow(6f).contains(x, y) }
        if (link != null && link.target != Target.None) { follow(link.target); return }
        val note = fileNotes[p]?.filter { it.rect.grow(4f).contains(x, y) && it.text.isNotBlank() }?.minByOrNull { it.rect.distance(x, y) }
        if (note != null) { popup = ReaderPopup.ShowNote(note); return }
        chrome = !chrome
    }

    fun longPressed(p: Int, x: Float, y: Float) {
        if (pdf == null || !PdfDoc.hasExt) {
            Toast.makeText(context, R.string.no_text_here, Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            val piece = pdf.select(p, x to y, x to y)
            if (piece == null || piece.text.isBlank()) Toast.makeText(context, R.string.no_text_here, Toast.LENGTH_SHORT).show()
            else selection = Selection(p, x to y, x to y, piece)
        }
    }

    // The file page was opened to save filled-in fields. Kept without the fields themselves: Android can end DocCtrl behind that page.
    var savingForm by rememberSaveable { mutableStateOf(false) }
    fun formGone(out: Uri) {
        scope.launch(Dispatchers.IO) { discardEmpty(context, out) }
        Toast.makeText(context, R.string.form_gone, Toast.LENGTH_LONG).show()
    }
    val formLeave = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { out ->
        if (out != null && pdf != null && !pdf.formChanged) formGone(out)
        else if (out != null && pdf != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openFileDescriptor(out, "wt")!!.use { fd -> kotlinx.coroutines.runBlocking { pdf.write(fd) } } }.getOrDefault(false)
            }
            Toast.makeText(context, if (ok) R.string.saved else R.string.save_failed, Toast.LENGTH_SHORT).show()
            if (ok && popup == ReaderPopup.Leave) { popup = null; nav.back() }
        }
    }

    fun leave() {
        if (pdf?.formChanged == true) popup = ReaderPopup.Leave else nav.back()
    }
    BackHandler(enabled = searching || selection != null || back.isNotEmpty() || pdf?.formChanged == true) {
        when {
            selection != null -> selection = null
            searching -> { searching = false; searchJob?.cancel(); hits.clear() }
            back.isNotEmpty() -> scrollTo(back.removeAt(back.size - 1))
            else -> leave()
        }
    }

    if (presenting) {
        Present(doc, docKey, page, filter, onPage = { page = it }, onStop = { presenting = false; scrollTo(page) })
        return
    }

    // The column, the pager and the bars.
    val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()
    val pageCoords = remember { HashMap<Int, LayoutCoordinates>() }
    var rootBox by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .background(if (appDark) Color(0xFF0B0B0D) else Color(0xFFE4E5E9))
            .onGloballyPositioned { rootBox = it },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val vw = constraints.maxWidth
            val vh = constraints.maxHeight
            val gap = with(density) { 8.dp.roundToPx() }
            val viewport = rootBox?.boundsInRoot()

            fun marksFor(p: Int): Marks {
                val sel = selection?.takeIf { it.page == p }?.piece?.rects.orEmpty()
                val cur = hits.getOrNull(hitIndex)?.takeIf { it.page == p }?.rects.orEmpty()
                val all = if (hits.isEmpty()) emptyList() else hits.filter { it.page == p }.flatMap { it.rects }
                return Marks(all, cur, sel)
            }

            /** The gestures of a page, inside its (rotated) box: taps, double taps and long presses. */
            @Composable
            fun PageLayer(p: Int, scale: Float, onDoubleTap: (Offset) -> Unit) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { pageCoords[p] = it }
                        .pointerInput(p, scale) {
                            detectTapGestures(
                                onTap = { o -> tapped(p, o.x / scale, o.y / scale) },
                                onDoubleTap = { o -> onDoubleTap(o) },
                                onLongPress = { o -> longPressed(p, o.x / scale, o.y / scale) },
                            )
                        },
                ) {
                    val sel = selection
                    if (sel != null && sel.page == p && sel.piece.rects.isNotEmpty()) {
                        SelectionHandles(sel, scale) { from, to ->
                            scope.launch {
                                val piece = pdf?.select(p, from, to)
                                if (piece != null && piece.text.isNotEmpty()) selection = Selection(p, from, to, piece)
                            }
                        }
                    }
                }
            }

            if (!single) {
                val sizes = remember(vw, vh, zoom, fit, quarter, count) { (0 until count).map { displaySize(doc, it, fit, zoom, quarter, vw, vh) } }
                val contentW = maxOf(vw, sizes.maxOfOrNull { it.first } ?: vw)
                // Clear of the top bar at the start; pages scroll under it.
                val padTop = with(density) { (topInset + 68.dp).roundToPx() } + gap
                val padBottom = with(density) { bottomInset.roundToPx() } + with(density) { 72.dp.roundToPx() }
                // The page in the middle of the screen is the one you're on.
                LaunchedEffect(listState) {
                    snapshotFlow {
                        val info = listState.layoutInfo
                        val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
                        info.visibleItemsInfo.firstOrNull { it.offset <= mid && it.offset + it.size >= mid }?.index ?: listState.firstVisibleItemIndex
                    }.distinctUntilChanged().collect { page = it }
                }

                /** Zooms by [k] around [focus] (in the reader's pixels), keeping that point where it is. */
                fun zoomBy(k0: Float, focus: Offset) {
                    val nz = (zoom * k0).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    val k = nz / zoom
                    if (k == 1f) return
                    val info = listState.layoutInfo
                    val item = info.visibleItemsInfo.firstOrNull { it.offset - info.viewportStartOffset <= focus.y && it.offset - info.viewportStartOffset + it.size >= focus.y }
                        ?: info.visibleItemsInfo.firstOrNull()
                    zoom = nz
                    if (item != null) {
                        val screenTop = item.offset - info.viewportStartOffset
                        val p = focus.y - screenTop
                        val newTop = focus.y - p * k
                        var idx = item.index
                        var off = padTop - newTop
                        while (off < 0 && idx > 0) {
                            idx--
                            off += displaySize(doc, idx, fit, nz, quarter, vw, vh).second + gap
                        }
                        listState.requestScrollToItem(idx, off.roundToInt().coerceAtLeast(0))
                    }
                    val targetX = ((hScroll.value + focus.x) * k - focus.x).roundToInt()
                    scope.launch {
                        withFrameNanos { }
                        hScroll.scrollTo(targetX.coerceIn(0, hScroll.maxValue))
                    }
                }

                Box(
                    Modifier
                        .fillMaxSize()
                        .pinchToZoom(onStart = { settled = false }, onEnd = { settled = true }) { k, focus -> zoomBy(k, focus) }
                        .horizontalScroll(hScroll, enabled = contentW > vw),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.width(with(density) { contentW.toDp() }).fillMaxHeight(),
                        contentPadding = PaddingValues(top = with(density) { padTop.toDp() }, bottom = with(density) { padBottom.toDp() }),
                        verticalArrangement = Arrangement.spacedBy(with(density) { gap.toDp() }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        items(count, key = { it }) { p ->
                            val (w, h) = sizes[p]
                            PageView(doc, docKey, p, w, h, quarter, filter, versions[p] ?: 0, viewport, settled, marksFor(p), accent) { scale ->
                                PageLayer(p, scale) { local ->
                                    // Double tap: zoom in around the finger, or back to the fitted size.
                                    val root = pageCoords[p]?.takeIf { it.isAttached }?.localToRoot(local) ?: return@PageLayer
                                    val origin = rootBox?.boundsInRoot()?.topLeft ?: Offset.Zero
                                    val focus = root - origin
                                    settled = false
                                    zoomBy(if (zoom > 1.2f) 1f / zoom else 2.5f / zoom, focus)
                                    settled = true
                                }
                            }
                        }
                    }
                }
                if (count > 8) {
                    FastScroller(
                        fraction = { if (count > 1) listState.firstVisibleItemIndex.toFloat() / (count - 1) else 0f },
                        label = { f -> pageLabel(doc, (f * (count - 1)).roundToInt()) },
                        scrolling = listState.isScrollInProgress,
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = topInset + 64.dp, bottom = bottomInset + 72.dp),
                    ) { f -> scope.launch { listState.scrollToItem((f * (count - 1)).roundToInt().coerceIn(0, count - 1)) } }
                }
            } else {
                LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { page = it } }
                var pageZoom by remember { mutableFloatStateOf(1f) }
                var pan by remember { mutableStateOf(Offset.Zero) }
                LaunchedEffect(pager.currentPage) { pageZoom = 1f; pan = Offset.Zero }
                HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = pageZoom <= 1.01f, key = { it }) { p ->
                    val (w, h) = displaySize(doc, p, Fit.PAGE, 1f, quarter, vw, vh - with(density) { (topInset + bottomInset).roundToPx() })
                    val zoomed = p == pager.currentPage && pageZoom > 1.01f
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(
                                if (p == pager.currentPage) Modifier.pinchToZoom(onStart = { settled = false }, onEnd = { settled = true }, panWhenZoomed = pageZoom > 1.01f, onPan = { d ->
                                    pan = clampPan(pan + d, pageZoom, w, h, vw, vh)
                                }) { k, focus ->
                                    val nz = (pageZoom * k).coerceIn(1f, MAX_ZOOM)
                                    val center = Offset(vw / 2f, vh / 2f)
                                    pan = clampPan((pan - (focus - center)) * (nz / pageZoom) + (focus - center), nz, w, h, vw, vh)
                                    pageZoom = nz
                                } else Modifier,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        PageView(
                            doc, docKey, p, if (zoomed) (w * pageZoom).roundToInt() else w, if (zoomed) (h * pageZoom).roundToInt() else h,
                            quarter, filter, versions[p] ?: 0, null, settled, marksFor(p), accent,
                            modifier = Modifier.graphicsLayer { translationX = if (zoomed) pan.x else 0f; translationY = if (zoomed) pan.y else 0f },
                        ) { scale ->
                            PageLayer(p, scale) { _ ->
                                if (pageZoom > 1.01f) { pageZoom = 1f; pan = Offset.Zero } else pageZoom = 2.5f
                            }
                        }
                    }
                }
            }
        }

        // The top bar: back, the name and page, search and the menu.
        AnimatedVisibility(chrome || searching, enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxWidth().background(CtrlColors.Background.copy(alpha = 0.96f)).statusBarsPadding()) {
                if (!searching) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CtrlSquareButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), { leave() })
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = CtrlColors.Text)
                            Text(pageOf(doc, page), style = CtrlType.Data, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (pdf != null && PdfDoc.hasExt) CtrlSquareButton(Icons.Outlined.Search, stringResource(R.string.find_in_document), { searching = true })
                        Spacer(Modifier.width(8.dp))
                        CtrlSquareButton(Icons.Outlined.MoreVert, stringResource(R.string.more), { popup = ReaderPopup.Menu })
                    }
                } else {
                    SearchBar(
                        query = query,
                        onQuery = { query = it },
                        count = when {
                            hits.isEmpty() && searchRunning -> stringResource(R.string.searching)
                            hits.isEmpty() && query.isNotBlank() && searchJob != null -> stringResource(R.string.no_matches)
                            hits.isEmpty() -> ""
                            else -> stringResource(R.string.match_of, hitIndex + 1, hits.size) + if (searchRunning) "…" else ""
                        },
                        hint = stringResource(R.string.find_in_document),
                        onSearch = { startSearch() },
                        onNext = { if (hits.isNotEmpty()) showHit((hitIndex + 1) % hits.size) },
                        onPrev = { if (hits.isNotEmpty()) showHit((hitIndex - 1 + hits.size) % hits.size) },
                        onClose = { searching = false; searchJob?.cancel(); searchJob = null; hits.clear(); hitIndex = -1 },
                    )
                }
            }
        }

        // Bottom: the selection's buttons, "Back" after a jump, and the page pill.
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val sel = selection
            if (sel != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(22.dp)).background(CtrlColors.Surface).padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillAction(Icons.Outlined.ContentCopy, stringResource(R.string.copy)) {
                        Docs.copy(context, file.name, sel.piece.text)
                        selection = null
                    }
                    PillAction(Icons.Outlined.SelectAll, stringResource(R.string.whole_page)) {
                        scope.launch {
                            val all = pdf?.text(sel.page).orEmpty()
                            if (all.isNotEmpty()) {
                                selection = sel.copy(piece = TextPiece(all.joinToString("") { it.text }, all.flatMap { it.rects }))
                            }
                        }
                    }
                    CtrlSquareButton(Icons.Outlined.Close, stringResource(R.string.close), { selection = null })
                }
            } else if (back.isNotEmpty() && chrome) {
                PillAction(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) { scrollTo(back.removeAt(back.size - 1)) }
            }
            AnimatedVisibility(chrome && count > 1 && sel == null, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    pillText(doc, page),
                    style = CtrlType.Status,
                    color = CtrlColors.Text,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(CtrlColors.Surface.copy(alpha = 0.94f))
                        .clickable { popup = ReaderPopup.GoTo }.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }

    // Sheets and dialogs.
    val saveCopy = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Docs.mimeFor(doc.kind, file.name))) { out ->
        if (out == null) return@rememberLauncherForActivityResult
        // Never a copy without the fields that says "Saved".
        if (savingForm && pdf?.formChanged != true) {
            formGone(out)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                if (pdf?.formChanged == true) runCatching { context.contentResolver.openFileDescriptor(out, "wt")!!.use { fd -> kotlinx.coroutines.runBlocking { pdf.write(fd) } } }.getOrDefault(false)
                else Docs.copyFile(context, file.uri, out)
            }
            Toast.makeText(context, if (ok) R.string.saved else R.string.save_failed, Toast.LENGTH_SHORT).show()
        }
    }
    when (val pp = popup) {
        null -> {}
        ReaderPopup.Menu -> ReaderMenu(
            doc = doc,
            fit = if (zoom != 1f) null else fit,
            single = single,
            bookmarked = bookmarks.any { it.page == page },
            onDismiss = { popup = null },
            onContents = { popup = ReaderPopup.Contents },
            onPages = { popup = ReaderPopup.Pages },
            onGoTo = { popup = ReaderPopup.GoTo },
            onBookmark = { popup = null; toggleBookmark() },
            onFit = { f -> popup = null; fit = f; zoom = 1f },
            onSingle = { popup = null; single = !single; ownScroll = if (single) Scroll.SINGLE.key else Scroll.CONTINUOUS.key; scope.launch { delay(50); scrollTo(page) } },
            onRotate = { popup = null; quarter = (quarter + 1) % 4 },
            onColours = { popup = ReaderPopup.Colours },
            onPresent = { popup = null; presenting = true },
            onOpenWith = { popup = null; Docs.openWith(context, file.uri, file.mime ?: Docs.mimeFor(doc.kind, file.name)) },
            onShare = { popup = null; Docs.share(context, file.uri, file.mime ?: Docs.mimeFor(doc.kind, file.name), file.name) },
            onSave = { popup = null; com.vknxworks.docctrl.ui.lock.AppLock.expectReturn(); savingForm = pdf?.formChanged == true; saveCopy.launch(file.name) },
            onPrint = if (pdf == null) null else ({
                popup = null
                Docs.print(context, file.name, count) { dest ->
                    if (pdf.formChanged) kotlinx.coroutines.runBlocking { pdf.write(dest) } else Docs.copyInto(context, file.uri, dest)
                }
            }),
            onProps = { popup = ReaderPopup.Props },
        )
        ReaderPopup.Colours -> ColoursSheet(colours, onDismiss = { popup = null }) { k ->
            popup = null
            colours = k
            ownColours = k.key
        }
        ReaderPopup.Contents -> ContentsSheet(
            doc = doc,
            bookmarks = bookmarks,
            onDismiss = { popup = null },
            onTarget = { t -> popup = null; follow(t) },
            onRemoveBookmark = { b ->
                bookmarks = bookmarks - b
                c.recents.update(uri) { it.without { m -> m == b } }
            },
        )
        ReaderPopup.Pages -> PagesSheet(doc, docKey, filter, page, onDismiss = { popup = null }) { p -> popup = null; jump(p) }
        ReaderPopup.Props -> PropsSheet(doc, file, onDismiss = { popup = null })
        ReaderPopup.GoTo -> GoToDialog(doc, onDismiss = { popup = null }) { p -> popup = null; jump(p) }
        ReaderPopup.AddBookmark -> com.vknxworks.docctrl.ui.components.NameDialog(
            title = stringResource(R.string.add_bookmark),
            initial = stringResource(R.string.page_n, pageLabel(doc, page)),
            confirm = stringResource(R.string.add),
            onDismiss = { popup = null },
        ) { name ->
            popup = null
            val mark = Bookmark(page, name, System.currentTimeMillis())
            bookmarks = (bookmarks + mark).sortedBy { it.page }
            c.recents.update(uri) { it.plus(mark) }
            Toast.makeText(context, R.string.bookmark_added, Toast.LENGTH_SHORT).show()
        }
        ReaderPopup.Leave -> LeaveDialog(
            onDismiss = { popup = null },
            onDiscard = { popup = null; nav.back() },
            onSave = { com.vknxworks.docctrl.ui.lock.AppLock.expectReturn(); formLeave.launch(file.name) },
        )
        is ReaderPopup.Link -> LinkDialog(pp.uri, onDismiss = { popup = null })
        is ReaderPopup.Message -> MessageDialog(pp.text, onDismiss = { popup = null })
        is ReaderPopup.ShowNote -> NoteDialog(pp.note, onDismiss = { popup = null })
        is ReaderPopup.Field -> FieldDialog(pp.field, onDismiss = { popup = null }) { text, indices ->
            popup = null
            scope.launch {
                if (pdf?.editForm(pp.page, pp.field, text = text, indices = indices) == true) {
                    versions[pp.page] = (versions[pp.page] ?: 0) + 1
                    infos[pp.page] = pdf.info(pp.page)
                }
            }
        }
    }
}

const val MIN_ZOOM = 0.5f
const val MAX_ZOOM = 8f

/** How big page [i] shows (in pixels, rotation applied) for a fit, zoom and screen. */
fun displaySize(doc: PagedDoc, i: Int, fit: Fit, zoom: Float, quarter: Int, vw: Int, vh: Int): Pair<Int, Int> {
    val s = pageScale(doc, i, fit, zoom, quarter, vw, vh)
    val (pw, ph) = doc.pageSize(i)
    val (w, h) = if (quarter % 2 == 1) ph to pw else pw to ph
    return (w * s).roundToInt().coerceAtLeast(1) to (h * s).roundToInt().coerceAtLeast(1)
}

/** Pixels per point of page [i]. */
fun pageScale(doc: PagedDoc, i: Int, fit: Fit, zoom: Float, quarter: Int, vw: Int, vh: Int): Float {
    val (pw, ph) = doc.pageSize(i)
    val (w, h) = if (quarter % 2 == 1) ph to pw else pw to ph
    val base = when (fit) {
        Fit.WIDTH -> vw / w
        Fit.PAGE -> minOf(vw / w, vh / h)
    }
    return base * zoom
}

private fun clampPan(p: Offset, zoom: Float, w: Int, h: Int, vw: Int, vh: Int): Offset {
    val mx = maxOf(0f, (w * zoom - vw) / 2f)
    val my = maxOf(0f, (h * zoom - vh) / 2f)
    return Offset(p.x.coerceIn(-mx, mx), p.y.coerceIn(-my, my))
}

/** "iv" or "12": the document's own label, or the number. */
fun pageLabel(doc: PagedDoc, p: Int): String = doc.labels?.getOrNull(p)?.takeIf { it.isNotBlank() } ?: (p + 1).toString()

@Composable
private fun pageOf(doc: PagedDoc, p: Int): String = when (doc.kind) {
    Kind.IMAGE -> stringResource(R.string.picture)
    else -> stringResource(R.string.page_of, p + 1, doc.pageCount)
}

@Composable
private fun pillText(doc: PagedDoc, p: Int): String {
    val label = doc.labels?.getOrNull(p)
    val n = "${p + 1} / ${doc.pageCount}"
    return if (label != null && label != (p + 1).toString()) "$label  ($n)" else n
}

/**
 * Two-finger pinch: [onZoom] gets the change since the last event and the point between the fingers. One finger is
 * left alone (it scrolls the pages), unless [panWhenZoomed], then it moves the zoomed page with [onPan].
 */
fun Modifier.pinchToZoom(
    onStart: () -> Unit,
    onEnd: () -> Unit,
    panWhenZoomed: Boolean = false,
    onPan: (Offset) -> Unit = {},
    onZoom: (Float, Offset) -> Unit,
): Modifier = pointerInput(panWhenZoomed) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var pinching = false
        var lastSpan = 0f
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 2) {
                val a = pressed[0].position
                val b = pressed[1].position
                val span = hypot(a.x - b.x, a.y - b.y)
                val focus = Offset((a.x + b.x) / 2, (a.y + b.y) / 2)
                if (!pinching) {
                    pinching = true
                    onStart()
                } else if (lastSpan > 0f && span > 0f) {
                    val k = span / lastSpan
                    if (abs(k - 1f) > 0.001f) onZoom(k, focus)
                }
                lastSpan = span
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            } else if (pressed.size == 1 && panWhenZoomed && !pinching) {
                val ch = pressed[0]
                val d = ch.position - ch.previousPosition
                if (d != Offset.Zero) {
                    onPan(d)
                    ch.consume()
                }
            } else if (pressed.size < 2 && pinching) {
                lastSpan = 0f
            }
        } while (event.changes.any { it.pressed })
        if (pinching) onEnd()
    }
}

/** The handles at both ends of a selection; drag one to change where it starts or ends. */
@Composable
private fun SelectionHandles(sel: Selection, scale: Float, onChange: (Pair<Float, Float>, Pair<Float, Float>) -> Unit) {
    val density = LocalDensity.current
    val first = sel.piece.rects.first()
    val last = sel.piece.rects.last()
    val size = 20.dp
    val sizePx = with(density) { size.toPx() }
    var from by remember(sel.piece) { mutableStateOf(sel.from) }
    var to by remember(sel.piece) { mutableStateOf(sel.to) }
    val accent = CtrlColors.Accent
    @Composable
    fun Handle(x: Float, y: Float, start: Boolean) {
        var drag by remember { mutableStateOf(Offset.Zero) }
        // Teardrops hanging under the ends of the selection: the start one to the left, the end one to the right.
        val shape = if (start) RoundedCornerShape(topStartPercent = 50, topEndPercent = 0, bottomEndPercent = 50, bottomStartPercent = 50)
        else RoundedCornerShape(topStartPercent = 0, topEndPercent = 50, bottomEndPercent = 50, bottomStartPercent = 50)
        Box(
            Modifier
                .offset { IntOffset((x * scale - (if (start) sizePx else 0f) + drag.x).roundToInt(), (y * scale + drag.y).roundToInt()) }
                .size(size)
                .clip(shape)
                .background(accent)
                .pointerInput(start) {
                    detectDragGestures(onDragEnd = { drag = Offset.Zero }) { change, d ->
                        change.consume()
                        drag += d
                        val px = (x * scale + drag.x) / scale
                        val py = (y * scale + drag.y - sizePx / 2) / scale
                        if (start) from = px to py else to = px to py
                        onChange(from, to)
                    }
                },
        )
    }
    Handle(first.left, first.bottom, true)
    Handle(last.right, last.bottom, false)
}

@Composable
private fun PillAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(CtrlColors.Accent).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = CtrlColors.OnAccent)
        Spacer(Modifier.width(8.dp))
        Text(label, style = CtrlType.Status, color = CtrlColors.OnAccent)
    }
}

@Composable
private fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
    count: String,
    hint: String,
    onSearch: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CtrlSquareButton(Icons.Outlined.Close, stringResource(R.string.close_search), onClose)
            Spacer(Modifier.width(8.dp))
            CtrlTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                placeholder = { Text(hint) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            Spacer(Modifier.width(8.dp))
            CtrlSquareButton(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.previous_match), onPrev)
            Spacer(Modifier.width(6.dp))
            CtrlSquareButton(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.next_match), onNext)
        }
        if (count.isNotEmpty()) Text(count, style = CtrlType.Data, color = CtrlColors.Muted, modifier = Modifier.padding(start = 56.dp, top = 6.dp))
    }
}

/** A handle on the right of long documents: drag it to fly to any page, with the page in a bubble. */
@Composable
private fun FastScroller(
    fraction: () -> Float,
    label: (Float) -> String,
    scrolling: Boolean,
    modifier: Modifier = Modifier,
    onJump: (Float) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) visible = true else { delay(1500); visible = false }
    }
    AnimatedVisibility(visible, modifier.fillMaxHeight(), enter = fadeIn(), exit = fadeOut()) {
        BoxWithConstraints(Modifier.fillMaxHeight().width(36.dp)) {
            val density = LocalDensity.current
            val thumb = with(density) { 48.dp.toPx() }
            val travel = (constraints.maxHeight - thumb).coerceAtLeast(1f)
            val shown = if (dragging) dragFraction else fraction()
            Box(
                Modifier.fillMaxSize().pointerInput(travel) {
                    detectVerticalDragGestures(
                        onDragStart = { at -> dragging = true; dragFraction = ((at.y - thumb / 2) / travel).coerceIn(0f, 1f); onJump(dragFraction) },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                    ) { change, dy ->
                        change.consume()
                        dragFraction = (dragFraction + dy / travel).coerceIn(0f, 1f)
                        onJump(dragFraction)
                    }
                },
            )
            val y = (shown * travel).roundToInt()
            Box(
                Modifier.align(Alignment.TopEnd).offset { IntOffset(0, y) }.padding(end = 4.dp)
                    .size(width = 8.dp, height = 48.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (dragging) CtrlColors.Accent else CtrlColors.Muted.copy(alpha = 0.7f)),
            )
            if (dragging) {
                Text(
                    label(dragFraction),
                    style = CtrlType.Status,
                    color = CtrlColors.OnAccent,
                    modifier = Modifier.align(Alignment.TopEnd)
                        .offset { IntOffset(-with(density) { 44.dp.roundToPx() }, (y + thumb / 2 - with(density) { 18.dp.toPx() }).roundToInt()) }
                        .clip(RoundedCornerShape(14.dp)).background(CtrlColors.Accent).padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/** Full screen, one page at a time fitted to the screen on black. Tap or swipe for the next page, the left third to go back. */
@Composable
private fun Present(doc: PagedDoc, docKey: String, start: Int, filter: androidx.compose.ui.graphics.ColorFilter?, onPage: (Int) -> Unit, onStop: () -> Unit) {
    val context = LocalContext.current
    val window = context.findActivity()?.window
    var p by remember { mutableIntStateOf(start) }
    DisposableEffect(Unit) {
        val ctl = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        ctl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctl?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { ctl?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    BackHandler { onStop() }
    fun go(n: Int) {
        p = n.coerceIn(0, doc.pageCount - 1)
        onPage(p)
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) {
                var dx = 0f
                detectDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (dx < -60) go(p + 1) else if (dx > 60) go(p - 1) }) { ch, d -> ch.consume(); dx += d.x }
            }
            .pointerInput(Unit) {
                detectTapGestures { o -> if (o.x < size.width / 3f) go(p - 1) else go(p + 1) }
            },
        contentAlignment = Alignment.Center,
    ) {
        val (w, h) = displaySize(doc, p, Fit.PAGE, 1f, 0, constraints.maxWidth, constraints.maxHeight)
        PageView(doc, docKey, p, w, h, 0, filter, 0, null, true, Marks(), CtrlColors.Accent)
        TextButton(onClick = onStop, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
            Text(stringResource(R.string.stop_presenting), color = Color.White.copy(alpha = 0.5f), style = CtrlType.Status)
        }
    }
}

/** Removes the file at [uri] when there's nothing in it: the file page made it and nothing was written. An older file you picked stays. */
private fun discardEmpty(context: Context, uri: Uri) {
    runCatching {
        if (context.contentResolver.openInputStream(uri)?.use { it.read() } == -1) DocumentsContract.deleteDocument(context.contentResolver, uri)
    }
}
