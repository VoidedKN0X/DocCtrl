package com.vknxworks.docctrl.ui.reader

import com.vknxworks.docctrl.ui.components.textLines
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextIncrease
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.docctrl.R
import com.vknxworks.docctrl.container
import com.vknxworks.docctrl.data.Bookmark
import com.vknxworks.docctrl.data.doc.Block
import com.vknxworks.docctrl.data.doc.Book
import com.vknxworks.docctrl.data.doc.Span
import com.vknxworks.docctrl.data.settings.PageColours
import com.vknxworks.docctrl.data.settings.TEXT_SIZES
import com.vknxworks.docctrl.ui.components.CtrlBottomSheet
import com.vknxworks.docctrl.ui.components.CtrlSquareButton
import com.vknxworks.docctrl.ui.components.CtrlTextField
import com.vknxworks.docctrl.ui.components.GroupRow
import com.vknxworks.docctrl.ui.components.NameDialog
import com.vknxworks.docctrl.ui.components.SectionLabel
import com.vknxworks.docctrl.ui.lock.AppLock
import com.vknxworks.docctrl.ui.nav.LocalNavigator
import com.vknxworks.docctrl.ui.theme.CtrlColors
import com.vknxworks.docctrl.ui.theme.CtrlType
import com.vknxworks.docctrl.ui.theme.Gutter
import com.vknxworks.docctrl.ui.theme.LocalCtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One block of the book in reading order. */
private data class Item(val chapter: Int, val block: Int, val content: Block)

private sealed class BookPopup {
    data object Menu : BookPopup()
    data object Contents : BookPopup()
    data object Colours : BookPopup()
    data object Details : BookPopup()
    data object AddBookmark : BookPopup()
    data class Link(val uri: String) : BookPopup()
}

/**
 * EPUB books as reflowing text in your font and size: the book's table of contents, links inside the book (with
 * Back), search, text selection, bookmarks and page colours. Styles, scripts and anything online are ignored.
 */
@Composable
fun BookReader(book: Book, file: DocFile, startChapter: Int) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val uri = file.uri.toString()
    val recent = remember { c.recents.get(uri) }
    val appDark = LocalCtrlColors.current.isDark

    val items = remember(book) { book.chapters.flatMapIndexed { ch, chapter -> chapter.blocks.mapIndexed { b, block -> Item(ch, b, block) } } }
    fun indexOf(ch: Int, block: Int): Int = items.indexOfFirst { it.chapter == ch && it.block >= block }.takeIf { it >= 0 }
        ?: items.indexOfFirst { it.chapter >= ch }.coerceAtLeast(0)

    var size by remember { mutableIntStateOf(settings.textSize) }
    var serif by remember { mutableStateOf(settings.serif) }
    var colours by remember { mutableStateOf(PageColours.entries.firstOrNull { it.key == recent?.colours } ?: settings.colours) }
    var ownColours by remember { mutableStateOf(recent?.colours) }
    var chrome by remember { mutableStateOf(true) }
    var popup by remember { mutableStateOf<BookPopup?>(null) }
    var bookmarks by remember { mutableStateOf(recent?.bookmarks ?: emptyList()) }
    // The list couldn't be opened at first and can now: its bookmarks join the ones made meanwhile.
    val listShut by c.recents.unreadable.collectAsStateWithLifecycle()
    LaunchedEffect(listShut) { if (!listShut) c.recents.get(uri)?.let { bookmarks = it.bookmarks } }
    val back = remember { mutableStateOf(listOf<Int>()) }
    val start = if (startChapter >= 0) indexOf(startChapter, 0) else indexOf(recent?.page ?: 0, recent?.block ?: 0)
    val list = rememberLazyListState(start)

    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<Int>>(emptyList()) }
    var hitIndex by remember { mutableIntStateOf(-1) }
    var searched by remember { mutableStateOf("") }

    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    val here by remember { derivedStateOf { items.getOrNull(list.firstVisibleItemIndex) } }
    fun saveState() {
        val it0 = items.getOrNull(list.firstVisibleItemIndex) ?: return
        c.recents.update(uri) {
            it.copy(
                name = file.name, kind = "epub", pages = book.chapters.size, page = it0.chapter, block = it0.block,
                position = if (items.size > 1) list.firstVisibleItemIndex.toFloat() / (items.size - 1) else 0f,
                colours = ownColours,
                opened = if (it.opened == 0L) System.currentTimeMillis() else it.opened,
            )
        }
    }
    LaunchedEffect(Unit) {
        c.recents.update(uri) { it.copy(name = file.name, kind = "epub", pages = book.chapters.size, opened = System.currentTimeMillis()) }
        // The cover for Recent.
        if (settings.rememberRecents) withContext(Dispatchers.IO) {
            val f = c.recents.thumbFile(uri)
            if (!f.exists()) {
                val path = book.pictures.keys.firstOrNull { it.contains("cover", ignoreCase = true) }
                    ?: items.firstNotNullOfOrNull { (it.content as? Block.Picture)?.path }
                path?.let { book.picture(it) }?.let { decodePicture(it, 240) }?.let { b ->
                    runCatching { f.outputStream().use { o -> b.compress(Bitmap.CompressFormat.PNG, 90, o) } }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { list.firstVisibleItemIndex to ownColours }.distinctUntilChanged().collectLatest { delay(800); saveState() }
    }
    DisposableEffect(Unit) { onDispose { saveState() } }

    fun go(i: Int, remember: Boolean = true) {
        if (remember) back.value = back.value + list.firstVisibleItemIndex
        scope.launch { list.scrollToItem(i.coerceIn(0, (items.size - 1).coerceAtLeast(0))) }
    }

    fun follow(link: String) {
        if (link.contains("://") || link.startsWith("mailto:")) { popup = BookPopup.Link(link); return }
        book.locate(link)?.let { (ch, b) -> go(indexOf(ch, b)) }
    }

    fun search() {
        val q = query.trim()
        searched = q
        if (q.isEmpty()) { hits = emptyList(); hitIndex = -1; return }
        val first = list.firstVisibleItemIndex
        val found = items.indices.filter { items[it].content.plain().contains(q, ignoreCase = true) }
        hits = found.filter { it >= first } + found.filter { it < first }
        hitIndex = if (hits.isEmpty()) -1 else 0
        hits.firstOrNull()?.let { go(it, remember = false) }
    }

    BackHandler(enabled = searching || back.value.isNotEmpty()) {
        when {
            searching -> { searching = false; hits = emptyList(); searched = "" }
            else -> { val l = back.value; back.value = l.dropLast(1); go(l.last(), remember = false) }
        }
    }

    val night = colours == PageColours.NIGHT || (colours == PageColours.AUTO && appDark)
    val sepia = colours == PageColours.SEPIA
    val paper = when {
        night -> Color(0xFF1B1C1F)
        sepia -> Color(0xFFF4ECD8)
        else -> CtrlColors.Background
    }
    val ink = when {
        night -> Color(0xFFDADCE0)
        sepia -> Color(0xFF5B4636)
        else -> CtrlColors.Text
    }
    val linkColor = if (sepia) Color(0xFF8A4B14) else CtrlColors.AccentText
    val family = if (serif) FontFamily.Serif else FontFamily.Default
    val base = 17f * size / 100f
    val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize().background(paper)) {
        SelectionContainer {
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { chrome = !chrome } },
                contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = topInset + 72.dp, bottom = bottomInset + 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                items(items.size, key = { it }) { i ->
                    val item = items[i]
                    val first = i == 0 || items[i - 1].chapter != item.chapter
                    Column(Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
                        if (first && i > 0) Spacer(Modifier.height(40.dp))
                        BlockView(book, item.content, base, family, ink, linkColor, if (hits.isNotEmpty() && i in hits) searched else null, i == hits.getOrNull(hitIndex)) { follow(it) }
                    }
                }
            }
        }

        AnimatedVisibility(chrome || searching, enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxWidth().background(CtrlColors.Background.copy(alpha = 0.97f)).statusBarsPadding()) {
                if (!searching) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CtrlSquareButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), { nav.back() })
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(book.title.ifBlank { file.name }, style = MaterialTheme.typography.titleMedium, maxLines = textLines(1), overflow = TextOverflow.Ellipsis, color = CtrlColors.Text)
                            val ch = here?.chapter ?: 0
                            Text(
                                book.chapterTitle(ch).ifBlank { stringResource(R.string.chapter_of, ch + 1, book.chapters.size) },
                                style = CtrlType.Data, color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis,
                            )
                        }
                        CtrlSquareButton(Icons.Outlined.Search, stringResource(R.string.find_in_book), { searching = true })
                        Spacer(Modifier.width(8.dp))
                        CtrlSquareButton(Icons.Outlined.MoreVert, stringResource(R.string.more), { popup = BookPopup.Menu })
                    }
                } else {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CtrlSquareButton(Icons.Outlined.Close, stringResource(R.string.close_search), { searching = false; hits = emptyList(); searched = "" })
                            Spacer(Modifier.width(8.dp))
                            CtrlTextField(
                                value = query, onValueChange = { query = it }, singleLine = true,
                                placeholder = { Text(stringResource(R.string.find_in_book)) },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { search() }),
                                modifier = Modifier.weight(1f).focusRequester(focus),
                            )
                            Spacer(Modifier.width(8.dp))
                            CtrlSquareButton(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.previous_match), {
                                if (hits.isNotEmpty()) { hitIndex = (hitIndex - 1 + hits.size) % hits.size; go(hits[hitIndex], remember = false) }
                            })
                            Spacer(Modifier.width(6.dp))
                            CtrlSquareButton(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.next_match), {
                                if (hits.isNotEmpty()) { hitIndex = (hitIndex + 1) % hits.size; go(hits[hitIndex], remember = false) }
                            })
                        }
                        val count = when {
                            searched.isEmpty() -> ""
                            hits.isEmpty() -> stringResource(R.string.no_matches)
                            else -> stringResource(R.string.match_of, hitIndex + 1, hits.size)
                        }
                        if (count.isNotEmpty()) Text(count, style = CtrlType.Data, color = CtrlColors.Muted, modifier = Modifier.padding(start = 56.dp, top = 6.dp))
                    }
                }
            }
        }
        if (back.value.isNotEmpty() && chrome) {
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp).clip(RoundedCornerShape(50))
                    .background(CtrlColors.Accent).clickable { val l = back.value; back.value = l.dropLast(1); go(l.last(), remember = false) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, Modifier.padding(end = 8.dp), tint = CtrlColors.OnAccent)
                Text(stringResource(R.string.back), style = CtrlType.Status, color = CtrlColors.OnAccent)
            }
        }
    }

    val saveCopy = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/epub+zip")) { out ->
        if (out == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) { Docs.copyFile(context, file, out) }
            Docs.tell(context, result)
        }
    }
    when (val p = popup) {
        null -> {}
        BookPopup.Menu -> CtrlBottomSheet(onDismissRequest = { popup = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                GroupRow(stringResource(R.string.contents_and_bookmarks), icon = Icons.AutoMirrored.Outlined.MenuBook, onClick = { popup = BookPopup.Contents })
                GroupRow(stringResource(R.string.bookmark_this_place), icon = Icons.Outlined.BookmarkAdd, onClick = {
                    popup = if (settings.rememberRecents) BookPopup.AddBookmark else {
                        Toast.makeText(context, R.string.bookmarks_need_recents, Toast.LENGTH_LONG).show()
                        null
                    }
                })
                SectionLabel(stringResource(R.string.view), Modifier.padding(start = Gutter, top = 16.dp, bottom = 4.dp))
                GroupRow(stringResource(R.string.bigger_text), icon = Icons.Outlined.TextIncrease, value = "$size %", onClick = {
                    size = TEXT_SIZES.firstOrNull { it > size } ?: size
                })
                GroupRow(stringResource(R.string.smaller_text), icon = Icons.Outlined.TextDecrease, onClick = {
                    size = TEXT_SIZES.lastOrNull { it < size } ?: size
                })
                GroupRow(stringResource(R.string.serif_font), icon = Icons.Outlined.FontDownload, onClick = { serif = !serif },
                    trailing = if (serif) ({ Icon(Icons.Outlined.Check, null, tint = CtrlColors.Accent) }) else null)
                GroupRow(stringResource(R.string.page_colours), icon = Icons.Outlined.Palette, showChevron = true, onClick = { popup = BookPopup.Colours })
                SectionLabel(stringResource(R.string.more), Modifier.padding(start = Gutter, top = 16.dp, bottom = 4.dp))
                GroupRow(stringResource(R.string.open_with_menu), icon = Icons.AutoMirrored.Outlined.OpenInNew, onClick = { popup = null; Docs.openWith(context, file.uri, file.mime ?: "application/epub+zip") })
                GroupRow(stringResource(R.string.share), icon = Icons.Outlined.Share, onClick = { popup = null; Docs.share(context, file.uri, file.mime ?: "application/epub+zip", file.name) })
                GroupRow(stringResource(R.string.save_copy_menu), icon = Icons.Outlined.Save, onClick = { popup = null; AppLock.expectReturn(); saveCopy.launch(file.name) })
                GroupRow(stringResource(R.string.book_details), icon = Icons.Outlined.Info, onClick = { popup = BookPopup.Details })
                Spacer(Modifier.navigationBarsPadding().height(12.dp))
            }
        }
        BookPopup.Colours -> ColoursSheet(colours, onDismiss = { popup = null }) { k -> popup = null; colours = k; ownColours = k.key }
        BookPopup.Contents -> BookContents(book, bookmarks, listShut, onDismiss = { popup = null }, onGo = { ch, b -> popup = null; go(indexOf(ch, b)) }) { b ->
            bookmarks = bookmarks - b
            c.recents.update(uri) { it.without { m -> m == b } }
        }
        BookPopup.Details -> BookDetails(book, file) { popup = null }
        BookPopup.AddBookmark -> {
            val at = here ?: Item(0, 0, Block.Rule)
            NameDialog(
                title = stringResource(R.string.add_bookmark),
                initial = book.chapterTitle(at.chapter).ifBlank { stringResource(R.string.chapter_n, at.chapter + 1) }.take(40),
                confirm = stringResource(R.string.add),
                onDismiss = { popup = null },
            ) { name ->
                popup = null
                val mark = Bookmark(at.chapter, name, System.currentTimeMillis(), at.block)
                bookmarks = (bookmarks + mark).sortedWith(compareBy({ it.page }, { it.block }))
                c.recents.update(uri) { it.plus(mark) }
                Toast.makeText(context, R.string.bookmark_added, Toast.LENGTH_SHORT).show()
            }
        }
        is BookPopup.Link -> LinkDialog(p.uri, book = true) { popup = null }
    }
    // The settings' text size and font are the defaults; changes here are for this reading.
    LaunchedEffect(size, serif) {
        if (size != settings.textSize || serif != settings.serif) c.settings.update { it.copy(textSize = size, serif = serif) }
    }
}

/** One block: a heading, paragraph, quote, list item, code, picture or line. */
@Composable
private fun BlockView(book: Book, b: Block, base: Float, family: FontFamily, ink: Color, link: Color, match: String?, current: Boolean, onLink: (String) -> Unit) {
    val body = TextStyle(fontFamily = family, fontSize = base.sp, lineHeight = (base * 1.55f).sp, color = ink)
    val mark = if (current) CtrlColors.Accent.copy(alpha = 0.55f) else Color(0x66FFD54F)
    when (b) {
        is Block.Heading -> Text(
            spans(b.spans, link, match, mark, onLink),
            style = body.copy(fontSize = (base * when (b.level) { 1 -> 1.6f; 2 -> 1.35f; 3 -> 1.2f; else -> 1.05f }).sp, lineHeight = (base * 1.9f).sp, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(top = 18.dp, bottom = 10.dp),
        )
        is Block.Para -> Text(spans(b.spans, link, match, mark, onLink), style = body, modifier = Modifier.padding(vertical = 6.dp))
        is Block.Quote -> Text(
            spans(b.spans, link, match, mark, onLink),
            style = body.copy(fontStyle = FontStyle.Italic),
            modifier = Modifier.padding(start = 18.dp, top = 6.dp, bottom = 6.dp),
        )
        is Block.Item -> Row(Modifier.padding(start = (12 * (b.depth - 1)).dp, top = 3.dp, bottom = 3.dp)) {
            Text("•  ", style = body)
            Text(spans(b.spans, link, match, mark, onLink), style = body)
        }
        is Block.Pre -> Text(
            highlight(b.text, match, mark),
            style = body.copy(fontFamily = FontFamily.Monospace, fontSize = (base * 0.85f).sp, lineHeight = (base * 1.3f).sp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(10.dp)).background(ink.copy(alpha = 0.06f)).padding(12.dp),
        )
        is Block.Picture -> {
            val bmp by produceState<Bitmap?>(null, b.path) { value = withContext(Dispatchers.IO) { book.picture(b.path)?.let { decodePicture(it, 1400) } } }
            bmp?.let {
                Image(
                    it.asImageBitmap(), b.alt.ifBlank { null },
                    Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(max = 640.dp),
                    contentScale = ContentScale.Fit,
                )
            }
        }
        Block.Rule -> Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            Text("⁂", style = body.copy(color = ink.copy(alpha = 0.5f)))
        }
    }
}

private fun spans(list: List<Span>, link: Color, match: String?, mark: Color, onLink: (String) -> Unit): AnnotatedString = buildAnnotatedString {
    for (s in list) {
        val style = SpanStyle(
            fontWeight = if (s.bold) FontWeight.Bold else null,
            fontStyle = if (s.italic) FontStyle.Italic else null,
            fontFamily = if (s.mono) FontFamily.Monospace else null,
            baselineShift = if (s.sup) BaselineShift.Superscript else null,
            fontSize = if (s.sup) 0.75.em else androidx.compose.ui.unit.TextUnit.Unspecified,
        )
        val target = s.link
        if (target != null) {
            withLink(LinkAnnotation.Clickable(target, TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline))) { onLink(target) }) {
                withStyle(style) { append(s.text) }
            }
        } else {
            withStyle(style) { append(s.text) }
        }
    }
    if (!match.isNullOrEmpty()) addMatches(this, toAnnotatedString().text, match, mark)
}

private fun highlight(text: String, match: String?, mark: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    if (!match.isNullOrEmpty()) addMatches(this, text, match, mark)
}

private fun addMatches(b: AnnotatedString.Builder, text: String, q: String, mark: Color) {
    var i = text.indexOf(q, ignoreCase = true)
    while (i >= 0) {
        b.addStyle(SpanStyle(background = mark), i, i + q.length)
        i = text.indexOf(q, i + q.length, ignoreCase = true)
    }
}

private fun decodePicture(bytes: ByteArray, maxWidth: Int): Bitmap? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var sample = 1
    while (o.outWidth / (sample * 2) >= maxWidth) sample *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

@Composable
private fun BookContents(book: Book, bookmarks: List<Bookmark>, listShut: Boolean, onDismiss: () -> Unit, onGo: (Int, Int) -> Unit, onRemove: (Bookmark) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    CtrlBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.chapters, R.string.bookmarks).forEachIndexed { i, label ->
                val on = tab == i
                Text(
                    stringResource(label), style = CtrlType.Status, color = if (on) CtrlColors.OnAccent else CtrlColors.Text,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) CtrlColors.Accent else CtrlColors.Raised).clickable { tab = i }.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 560.dp)) {
            if (tab == 0) {
                val toc = book.toc.ifEmpty { book.chapters.indices.map { com.vknxworks.docctrl.data.doc.TocItem(book.chapterTitle(it), 0, it, null) } }
                LazyColumn {
                    items(toc) { t ->
                        Text(
                            t.title.ifBlank { stringResource(R.string.chapter_n, t.chapter + 1) },
                            style = if (t.depth == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                            maxLines = textLines(2), overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().clickable {
                                val block = t.anchor?.let { a -> book.chapters.getOrNull(t.chapter)?.anchors?.get(a) } ?: 0
                                onGo(t.chapter, block)
                            }.padding(start = Gutter + (t.depth.coerceAtMost(6) * 16).dp, end = Gutter, top = 12.dp, bottom = 12.dp),
                        )
                    }
                }
            } else if (bookmarks.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(Gutter), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(if (listShut) R.string.bookmarks_shut else R.string.no_bookmarks), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(if (listShut) R.string.bookmarks_shut_body else R.string.no_bookmarks_book_body), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
                }
            } else {
                LazyColumn {
                    if (listShut) item { ShutNote() }
                    items(bookmarks) { b ->
                        GroupRow(
                            b.title, book.chapterTitle(b.page).ifBlank { stringResource(R.string.chapter_n, b.page + 1) },
                            icon = Icons.Outlined.BookmarkAdd, onClick = { onGo(b.page, b.block) },
                            trailing = {
                                Icon(Icons.Outlined.Delete, stringResource(R.string.remove_bookmark), tint = CtrlColors.Muted,
                                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onRemove(b) }.padding(8.dp))
                            },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(12.dp))
    }
}

@Composable
private fun BookDetails(book: Book, file: DocFile, onDismiss: () -> Unit) {
    val context = LocalContext.current
    CtrlBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Gutter)) {
            SectionLabel(stringResource(R.string.book_details), Modifier.padding(bottom = 8.dp))
            listOf(
                R.string.prop_title to book.title,
                R.string.author to book.author,
                R.string.publisher to book.publisher,
                R.string.language to book.language,
                R.string.description to book.description,
                R.string.chapters to book.chapters.size.toString(),
                R.string.file_name to file.name,
                R.string.size to if (file.size >= 0) Formatter.formatShortFileSize(context, file.size) else "",
                R.string.scripts to stringResource(R.string.book_scripts_never),
            ).filter { it.second.isNotBlank() }.forEach { (label, value) ->
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(stringResource(label), style = CtrlType.Label, color = CtrlColors.Muted)
                    Text(value, style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Text)
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(16.dp))
        }
    }
}
