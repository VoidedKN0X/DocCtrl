package com.vknxworks.docctrl.ui.reader

import com.vknxworks.docctrl.ui.components.textLines
import android.graphics.Bitmap
import android.graphics.pdf.models.FormWidgetInfo
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.WidthNormal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.docctrl.R
import com.vknxworks.docctrl.data.Bookmark
import com.vknxworks.docctrl.data.doc.FormField
import com.vknxworks.docctrl.data.doc.Kind
import com.vknxworks.docctrl.data.doc.Note
import com.vknxworks.docctrl.data.doc.OutlineItem
import com.vknxworks.docctrl.data.doc.PagedDoc
import com.vknxworks.docctrl.data.doc.PdfDate
import com.vknxworks.docctrl.data.doc.PdfDoc
import com.vknxworks.docctrl.data.doc.PdfProps
import com.vknxworks.docctrl.data.doc.Target
import com.vknxworks.docctrl.data.settings.Fit
import com.vknxworks.docctrl.data.settings.PageColours
import com.vknxworks.docctrl.ui.components.CtrlAlertDialog
import com.vknxworks.docctrl.ui.components.CtrlBottomSheet
import com.vknxworks.docctrl.ui.components.CtrlTextField
import com.vknxworks.docctrl.ui.components.GroupRow
import com.vknxworks.docctrl.ui.components.SectionLabel
import com.vknxworks.docctrl.ui.theme.CtrlColors
import com.vknxworks.docctrl.ui.theme.CtrlType
import com.vknxworks.docctrl.ui.theme.Gutter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** The reader's menu, as a sheet like every Ctrl app's menus. */
@Composable
fun ReaderMenu(
    doc: PagedDoc,
    fit: Fit?,
    single: Boolean,
    bookmarked: Boolean,
    onDismiss: () -> Unit,
    onContents: () -> Unit,
    onPages: () -> Unit,
    onGoTo: () -> Unit,
    onBookmark: () -> Unit,
    onFit: (Fit) -> Unit,
    onSingle: () -> Unit,
    onRotate: () -> Unit,
    onColours: () -> Unit,
    onPresent: () -> Unit,
    onOpenWith: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onPrint: (() -> Unit)?,
    onProps: () -> Unit,
) {
    val many = doc.pageCount > 1
    CtrlBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val check: @Composable () -> Unit = { Icon(Icons.Outlined.Check, null, tint = CtrlColors.Accent) }
            if (doc.kind == Kind.PDF || many) {
                GroupRow(stringResource(if (doc.kind == Kind.PDF) R.string.contents_and_bookmarks else R.string.bookmarks), icon = Icons.AutoMirrored.Outlined.MenuBook, onClick = onContents)
            }
            if (many) {
                GroupRow(stringResource(R.string.all_pages), icon = Icons.Outlined.GridView, onClick = onPages)
                GroupRow(stringResource(R.string.go_to_page_menu), icon = Icons.Outlined.Pin, onClick = onGoTo)
                GroupRow(
                    stringResource(if (bookmarked) R.string.remove_bookmark else R.string.bookmark_this_page),
                    icon = if (bookmarked) Icons.Outlined.BookmarkRemove else Icons.Outlined.BookmarkAdd,
                    onClick = onBookmark,
                )
            }
            SectionLabel(stringResource(R.string.view), Modifier.padding(start = Gutter, top = 16.dp, bottom = 4.dp))
            GroupRow(stringResource(R.string.fit_width), icon = Icons.Outlined.WidthNormal, onClick = { onFit(Fit.WIDTH) }, trailing = if (fit == Fit.WIDTH) check else null)
            GroupRow(stringResource(R.string.fit_page), icon = Icons.Outlined.FitScreen, onClick = { onFit(Fit.PAGE) }, trailing = if (fit == Fit.PAGE) check else null)
            if (many) GroupRow(stringResource(R.string.page_by_page), icon = Icons.Outlined.SwapHoriz, onClick = onSingle, trailing = if (single) check else null)
            GroupRow(stringResource(R.string.rotate), icon = Icons.AutoMirrored.Outlined.RotateRight, onClick = onRotate)
            GroupRow(stringResource(R.string.page_colours), icon = Icons.Outlined.Palette, showChevron = true, onClick = onColours)
            SectionLabel(stringResource(R.string.more), Modifier.padding(start = Gutter, top = 16.dp, bottom = 4.dp))
            if (many) GroupRow(stringResource(R.string.present), icon = Icons.Outlined.Slideshow, onClick = onPresent)
            GroupRow(stringResource(R.string.open_with_menu), icon = Icons.AutoMirrored.Outlined.OpenInNew, onClick = onOpenWith)
            GroupRow(stringResource(R.string.share), icon = Icons.Outlined.Share, onClick = onShare)
            GroupRow(stringResource(R.string.save_copy_menu), icon = Icons.Outlined.Save, onClick = onSave)
            if (onPrint != null) GroupRow(stringResource(R.string.print_menu), icon = Icons.Outlined.Print, onClick = onPrint)
            GroupRow(stringResource(R.string.document_properties), icon = Icons.Outlined.Info, onClick = onProps)
            Spacer(Modifier.navigationBarsPadding().height(12.dp))
        }
    }
}

@Composable
fun ColoursSheet(current: PageColours, onDismiss: () -> Unit, onPick: (PageColours) -> Unit) {
    CtrlBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SectionLabel(stringResource(R.string.page_colours), Modifier.padding(start = Gutter, bottom = 8.dp))
            PageColours.entries.forEach { k ->
                GroupRow(stringResource(k.label), onClick = { onPick(k) }, trailing = if (k == current) ({ Icon(Icons.Outlined.Check, null, tint = CtrlColors.Accent) }) else null)
            }
            Spacer(Modifier.navigationBarsPadding().height(12.dp))
        }
    }
}

/** Above the bookmarks added now: earlier ones can't be shown. */
@Composable
internal fun ShutNote() {
    Text(
        stringResource(R.string.bookmarks_shut_body), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted,
        modifier = Modifier.padding(horizontal = Gutter, vertical = 10.dp),
    )
}

/** Contents, bookmarks and notes, in one sheet. */
@Composable
fun ContentsSheet(
    doc: PagedDoc,
    bookmarks: List<Bookmark>,
    /** The saved list can't be opened now: there may be more bookmarks than these. */
    listShut: Boolean,
    onDismiss: () -> Unit,
    onTarget: (Target) -> Unit,
    onRemoveBookmark: (Bookmark) -> Unit,
) {
    val pdf = doc as? PdfDoc
    var tab by remember { mutableStateOf(if (pdf != null) 0 else 1) }
    val outline by produceState<List<OutlineItem>?>(null, pdf) { value = withContext(Dispatchers.IO) { pdf?.meta?.outline().orEmpty() } }
    val notes by produceState<List<Note>?>(null, pdf, tab) {
        if (tab != 2) return@produceState
        value = withContext(Dispatchers.IO) { pdf?.meta?.let { m -> (0 until doc.pageCount).flatMap { m.notes(it) }.filter { it.text.isNotBlank() || it.kind != "Link" } }.orEmpty() }
    }
    CtrlBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        if (pdf != null) {
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(R.string.contents, R.string.bookmarks, R.string.notes).forEachIndexed { i, label ->
                    val on = tab == i
                    Text(
                        stringResource(label),
                        style = CtrlType.Status,
                        color = if (on) CtrlColors.OnAccent else CtrlColors.Text,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) CtrlColors.Accent else CtrlColors.Raised)
                            .clickable { tab = i }.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 560.dp)) {
            when (tab) {
                0 -> {
                    val list = outline
                    if (list != null && list.isEmpty()) Empty(stringResource(R.string.no_contents), stringResource(R.string.no_contents_body))
                    else LazyColumn {
                        items(list.orEmpty()) { item ->
                            val p = (item.target as? Target.Page)?.page
                            Row(
                                Modifier.fillMaxWidth().clickable { onTarget(item.target) }
                                    .padding(start = Gutter + (item.depth.coerceAtMost(6) * 16).dp, end = Gutter, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(item.title.ifBlank { "—" }, style = if (item.depth == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = textLines(2), overflow = TextOverflow.Ellipsis)
                                if (p != null) Text(pageLabel(doc, p), style = CtrlType.Data, color = CtrlColors.Muted)
                            }
                        }
                    }
                }
                1 -> if (bookmarks.isEmpty()) Empty(
                    stringResource(if (listShut) R.string.bookmarks_shut else R.string.no_bookmarks),
                    stringResource(if (listShut) R.string.bookmarks_shut_body else R.string.no_bookmarks_body),
                )
                else LazyColumn {
                    if (listShut) item { ShutNote() }
                    items(bookmarks) { b ->
                        GroupRow(
                            b.title.ifBlank { stringResource(R.string.page_n, pageLabel(doc, b.page)) },
                            stringResource(R.string.page_n, pageLabel(doc, b.page)),
                            icon = Icons.Outlined.BookmarkAdd,
                            onClick = { onTarget(Target.Page(b.page)) },
                            trailing = {
                                Icon(
                                    Icons.Outlined.Delete, stringResource(R.string.remove_bookmark), tint = CtrlColors.Muted,
                                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onRemoveBookmark(b) }.padding(8.dp),
                                )
                            },
                        )
                    }
                }
                else -> {
                    val list = notes
                    if (list != null && list.isEmpty()) Empty(stringResource(R.string.no_notes), stringResource(R.string.no_notes_body))
                    else LazyColumn {
                        items(list.orEmpty()) { n ->
                            GroupRow(
                                n.text.ifBlank { stringResource(noteKind(n.kind)) },
                                listOf(stringResource(noteKind(n.kind)), n.author, stringResource(R.string.page_n, pageLabel(doc, n.page))).filter { it.isNotBlank() }.joinToString(" · "),
                                onClick = { onTarget(Target.Page(n.page, n.rect.top.coerceAtLeast(0f))) },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(12.dp))
    }
}

@Composable
private fun Empty(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(Gutter), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
    }
}

fun noteKind(k: String): Int = when (k) {
    "Text" -> R.string.note_note
    "FreeText" -> R.string.note_text_box
    "Highlight" -> R.string.note_highlight
    "Underline" -> R.string.note_underline
    "Squiggly" -> R.string.note_squiggly
    "StrikeOut" -> R.string.note_strikethrough
    "Stamp" -> R.string.note_stamp
    "Ink", "Line", "Square", "Circle", "Polygon", "PolyLine" -> R.string.note_drawing
    "FileAttachment" -> R.string.note_attached_file
    "Sound" -> R.string.note_sound
    else -> R.string.note_comment
}

/** Every page as a small picture; tap one to go there. */
@Composable
fun PagesSheet(doc: PagedDoc, docKey: String, filter: ColorFilter?, current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val grid = rememberLazyGridState((current - 3).coerceAtLeast(0))
    CtrlBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        SectionLabel(stringResource(R.string.all_pages), Modifier.padding(start = Gutter, bottom = 8.dp))
        LazyVerticalGrid(
            GridCells.Adaptive(104.dp),
            state = grid,
            modifier = Modifier.fillMaxWidth().heightIn(max = 600.dp).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(doc.pageCount) { p ->
                val (pw, ph) = doc.pageSize(p)
                val bmp by produceState<Bitmap?>(PageCache.get("$docKey:thumb:$p"), p) {
                    if (value != null) return@produceState
                    val w = 200
                    value = doc.render(p, w, (w * ph / pw).roundToInt().coerceIn(1, 600))?.also { PageCache.put("$docKey:thumb:$p", it) }
                }
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp)).clickable { onPick(p) }.padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio((pw / ph).coerceIn(0.3f, 3f)).clip(RoundedCornerShape(6.dp))
                            .background(paperColor(filter))
                            .then(if (p == current) Modifier.background(CtrlColors.Accent.copy(alpha = 0.3f)) else Modifier),
                    ) {
                        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth, colorFilter = filter) }
                    }
                    Text(pageLabel(doc, p), style = CtrlType.Data, color = if (p == current) CtrlColors.AccentText else CtrlColors.Muted, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(12.dp))
    }
}

/** Go to a page by number or by the document's own label. */
@Composable
fun GoToDialog(doc: PagedDoc, onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    var text by remember { mutableStateOf("") }
    fun target(): Int? {
        val t = text.trim()
        if (t.isEmpty()) return null
        doc.labels?.indexOfFirst { it.equals(t, ignoreCase = true) }?.takeIf { it >= 0 }?.let { return it }
        return t.toIntOrNull()?.minus(1)?.takeIf { it in 0 until doc.pageCount }
    }
    // The dialog is only there to type in: the keyboard comes up with it.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(150)
        runCatching { focus.requestFocus() }
    }
    CtrlAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.go_to_page), style = MaterialTheme.typography.titleLarge) },
        text = {
            CtrlTextField(
                value = text,
                onValueChange = { text = it.take(20) },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.one_to_n, doc.pageCount)) },
                keyboardOptions = KeyboardOptions(keyboardType = if (doc.labels == null) KeyboardType.Number else KeyboardType.Text, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { target()?.let(onGo) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { target()?.let(onGo) }, enabled = target() != null) { Text(stringResource(R.string.go)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
    )
}

/** Document properties: the file, the pages, what the PDF says about itself and what it allows. */
@Composable
fun PropsSheet(doc: PagedDoc, file: DocFile, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val pdf = doc as? PdfDoc
    val props by produceState<PdfProps?>(null, pdf) { value = withContext(Dispatchers.IO) { runCatching { pdf?.meta?.props() }.getOrNull() } }
    CtrlBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Gutter)) {
            SectionLabel(stringResource(R.string.document_properties), Modifier.padding(bottom = 8.dp))
            val no = stringResource(R.string.no)
            val yes = stringResource(R.string.yes)
            val rows = buildList {
                add(R.string.file_name to file.name)
                if (file.size >= 0) add(R.string.size to Formatter.formatShortFileSize(context, file.size))
                if (doc.kind != Kind.IMAGE) add(R.string.pages to doc.pageCount.toString())
                val (pw, ph) = doc.pageSize(0)
                if (doc.kind == Kind.PDF) add(R.string.page_size to paperName(pw, ph)) else add(R.string.picture_size to "${pw.roundToInt()} × ${ph.roundToInt()}")
                props?.let { p ->
                    add(R.string.prop_title to p.title)
                    add(R.string.author to p.author)
                    add(R.string.subject to p.subject)
                    add(R.string.keywords to p.keywords)
                    add(R.string.made_with to p.creator)
                    add(R.string.pdf_producer to p.producer)
                    add(R.string.created to date(p.created))
                    add(R.string.modified to date(p.modified))
                    add(R.string.pdf_version to p.version)
                    add(R.string.password_protected to if (pdf?.protected == true) yes else no)
                    add(R.string.web_optimised to if (pdf?.linearized == true) yes else no)
                    add(R.string.form_fields to if (p.formFields > 0) p.formFields.toString() else no)
                    add(R.string.attached_files to if (p.attachments > 0) p.attachments.toString() else no)
                    add(R.string.scripts to context.getString(R.string.scripts_never_run))
                    if (p.permissions != -1) add(R.string.allows to allows(context, p.permissions))
                }
            }
            rows.filter { it.second.isNotBlank() }.forEach { (label, value) ->
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(stringResource(label), style = CtrlType.Label, color = CtrlColors.Muted)
                    Text(value, style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Text)
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(16.dp))
        }
    }
}

private fun date(s: String): String = PdfDate.parse(s)?.let { DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(it)) } ?: s

/** What an encrypted PDF allows, from its permission flags. */
private fun allows(context: android.content.Context, p: Int): String {
    val list = buildList {
        if (p and (1 shl 2) != 0) add(context.getString(R.string.allow_printing))
        if (p and (1 shl 4) != 0) add(context.getString(R.string.allow_copying))
        if (p and (1 shl 3) != 0) add(context.getString(R.string.allow_changing))
        if (p and (1 shl 5) != 0) add(context.getString(R.string.allow_notes))
        if (p and (1 shl 8) != 0) add(context.getString(R.string.allow_forms))
    }
    return if (list.isEmpty()) context.getString(R.string.allow_nothing) else list.joinToString(", ")
}

/** "A4 (210 × 297 mm)", "Letter (8.5 × 11 in)" or the size in millimetres. */
fun paperName(pw: Float, ph: Float): String {
    val wmm = pw / 72f * 25.4f
    val hmm = ph / 72f * 25.4f
    val (a, b) = if (wmm <= hmm) wmm to hmm else hmm to wmm
    val named = listOf("A3" to (297f to 420f), "A4" to (210f to 297f), "A5" to (148f to 210f), "A6" to (105f to 148f), "B5" to (176f to 250f), "Letter" to (215.9f to 279.4f), "Legal" to (215.9f to 355.6f))
        .firstOrNull { (_, s) -> kotlin.math.abs(s.first - a) < 3f && kotlin.math.abs(s.second - b) < 3f }?.first
    val mm = "${wmm.roundToInt()} × ${hmm.roundToInt()} mm"
    return if (named != null) "$named ($mm)" else mm
}

@Composable
fun LinkDialog(uri: String, book: Boolean = false, onDismiss: () -> Unit) {
    val context = LocalContext.current
    CtrlAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.open_link_title), style = MaterialTheme.typography.titleLarge) },
        text = { Text(stringResource(if (book) R.string.link_body_book else R.string.link_body, uri.take(400)), style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = { onDismiss(); Docs.openLink(context, uri) }) { Text(stringResource(R.string.open)) } },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    Docs.copy(context, "link", uri)
                    Toast.makeText(context, R.string.link_copied, Toast.LENGTH_SHORT).show()
                    onDismiss()
                }) { Text(stringResource(R.string.copy_link), color = CtrlColors.Text) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) }
            }
        },
    )
}

@Composable
fun MessageDialog(text: String, onDismiss: () -> Unit) {
    CtrlAlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}

@Composable
fun NoteDialog(note: Note, onDismiss: () -> Unit) {
    CtrlAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(noteKind(note.kind)), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (note.author.isNotBlank()) Text(note.author, style = CtrlType.Data, color = CtrlColors.Muted)
                Text(note.text, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
fun LeaveDialog(onDismiss: () -> Unit, onDiscard: () -> Unit, onSave: () -> Unit) {
    CtrlAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_form_title), style = MaterialTheme.typography.titleLarge) },
        text = { Text(stringResource(R.string.save_form_body), style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onSave) { Text(stringResource(R.string.save_copy)) } },
        dismissButton = {
            Row {
                TextButton(onClick = onDiscard) { Text(stringResource(R.string.discard), color = CtrlColors.Error) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) }
            }
        },
    )
}

/** Fills in a text field or picks from a list. Form scripts never run. */
@Composable
fun FieldDialog(field: FormField, onDismiss: () -> Unit, onDone: (String?, IntArray?) -> Unit) {
    val isList = field.type == FormWidgetInfo.WIDGET_TYPE_COMBOBOX || field.type == FormWidgetInfo.WIDGET_TYPE_LISTBOX
    var text by remember { mutableStateOf(field.value) }
    var picked by remember { mutableStateOf(field.options.mapIndexedNotNull { i, o -> if (o.second) i else null }.toSet()) }
    CtrlAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(field.label.ifBlank { stringResource(R.string.form_field) }, style = MaterialTheme.typography.titleLarge, maxLines = textLines(2), overflow = TextOverflow.Ellipsis) },
        text = {
            if (isList && !(field.type == FormWidgetInfo.WIDGET_TYPE_COMBOBOX && field.editable && field.options.isEmpty())) {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(field.options.size) { i ->
                        val on = i in picked
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                picked = if (field.multiSelect) (if (on) picked - i else picked + i) else setOf(i)
                            }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(field.options[i].first, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            if (on) Icon(Icons.Outlined.Check, null, tint = CtrlColors.Accent)
                        }
                    }
                }
            } else {
                CtrlTextField(
                    value = text,
                    onValueChange = { text = if (field.maxLength > 0) it.take(field.maxLength) else it },
                    singleLine = !field.multiline,
                    minLines = if (field.multiline) 3 else 1,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (isList && !(field.type == FormWidgetInfo.WIDGET_TYPE_COMBOBOX && field.editable && field.options.isEmpty())) onDone(null, picked.sorted().toIntArray())
                else onDone(text, null)
            }) { Text(stringResource(R.string.done)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
    )
}
