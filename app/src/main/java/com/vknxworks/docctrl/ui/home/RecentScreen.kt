package com.vknxworks.docctrl.ui.home

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.vknxworks.docctrl.ui.components.textLines
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.docctrl.R
import com.vknxworks.docctrl.container
import com.vknxworks.docctrl.data.Recent
import com.vknxworks.docctrl.data.doc.Kind
import com.vknxworks.docctrl.data.doc.Kinds
import com.vknxworks.docctrl.ui.components.WarningCard
import com.vknxworks.docctrl.ui.components.CtrlBottomSheet
import com.vknxworks.docctrl.ui.components.CtrlSquareButton
import com.vknxworks.docctrl.ui.components.GroupRow
import com.vknxworks.docctrl.ui.components.MessageView
import com.vknxworks.docctrl.ui.components.TabTitle
import com.vknxworks.docctrl.ui.components.bottomClearance
import com.vknxworks.docctrl.ui.lock.AppLock
import com.vknxworks.docctrl.ui.nav.LocalNavigator
import com.vknxworks.docctrl.ui.nav.ReaderRoute
import com.vknxworks.docctrl.ui.nav.RecentRoute
import com.vknxworks.docctrl.ui.nav.SettingsRoute
import com.vknxworks.docctrl.ui.nav.rememberTabListState
import com.vknxworks.docctrl.ui.reader.Docs
import com.vknxworks.docctrl.ui.theme.CtrlColors
import com.vknxworks.docctrl.ui.theme.CtrlType
import com.vknxworks.docctrl.ui.theme.Gutter
import com.vknxworks.docctrl.ui.theme.glass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** Opens the system's file picker for a document and then the reader. */
@Composable
fun rememberOpenDocument(): () -> Unit {
    val context = LocalContext.current
    val nav = LocalNavigator.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            Docs.keep(context, uri)
            nav.navigate(ReaderRoute(uri.toString()))
        }
    }
    return {
        AppLock.expectReturn()
        runCatching { pick.launch(Kinds.PICK_TYPES) }
    }
}

/** The documents you opened, newest first, with a picture of the first page and where you were. */
@Composable
fun RecentScreen() {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val list by c.recents.list.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val open = rememberOpenDocument()
    var menu by remember { mutableStateOf<Recent?>(null) }

    Column(Modifier.fillMaxSize()) {
        TabTitle(stringResource(R.string.tab_recent), Modifier.statusBarsPadding()) {
            CtrlSquareButton(Icons.Outlined.FileOpen, stringResource(R.string.open_document), open)
        }
        val shut by c.recents.unreadable.collectAsStateWithLifecycle()
        val aside by c.recents.aside.collectAsStateWithLifecycle()
        if (shut || aside) {
            WarningCard(
                stringResource(if (shut) R.string.recents_unreadable else R.string.recents_aside), Icons.Outlined.Lock,
                Modifier.padding(horizontal = Gutter, vertical = 6.dp).then(if (shut) Modifier.clickable { c.recents.retry() } else Modifier),
            )
        }
        when {
            !settings.rememberRecents && list.isEmpty() -> MessageView(
                Icons.Outlined.History, stringResource(R.string.recents_off), stringResource(R.string.recents_off_body),
                actionLabel = stringResource(R.string.settings), onAction = { nav.navigate(SettingsRoute) },
            )
            list.isEmpty() -> if (!shut && !aside) MessageView(
                Icons.AutoMirrored.Outlined.Article, stringResource(R.string.nothing_read), stringResource(R.string.nothing_read_body),
                actionLabel = stringResource(R.string.open_document), onAction = open,
            )
            else -> LazyColumn(
                state = rememberTabListState(RecentRoute),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(list, key = { it.uri }) { r ->
                    RecentRow(r, onOpen = { nav.navigate(ReaderRoute(r.uri, r.name)) }, onMore = { menu = r })
                }
                item { Spacer(Modifier.bottomClearance()) }
            }
        }
    }
    menu?.let { r ->
        CtrlBottomSheet(onDismissRequest = { menu = null }) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(r.name, style = MaterialTheme.typography.titleMedium, maxLines = textLines(2), overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp))
                GroupRow(stringResource(R.string.open_with_menu), stringResource(R.string.open_with_sub), icon = Icons.AutoMirrored.Outlined.OpenInNew, onClick = {
                    menu = null
                    val kind = Kind.fromKey(r.kind)
                    Docs.openWith(context, Uri.parse(r.uri), Docs.mimeFor(kind, r.name))
                })
                GroupRow(stringResource(R.string.remove_from_recent), stringResource(R.string.remove_from_recent_sub), icon = Icons.Outlined.Delete, onClick = {
                    menu = null
                    c.recents.remove(r.uri)
                })
                Spacer(Modifier.navigationBarsPadding().height(12.dp))
            }
        }
    }
}

@Composable
private fun RecentRow(r: Recent, onOpen: () -> Unit, onMore: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val thumb by produceState<Bitmap?>(null, r.uri) {
        value = withContext(Dispatchers.IO) { c.recents.thumbFile(r.uri).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) } }
    }
    val kind = Kind.fromKey(r.kind)
    Row(
        Modifier.fillMaxWidth().glass().clickable(onClick = onOpen).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(width = 52.dp, height = 68.dp).clip(RoundedCornerShape(8.dp)).background(CtrlColors.Raised),
            contentAlignment = Alignment.Center,
        ) {
            val t = thumb
            if (t != null) Image(t.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(kindIcon(kind), null, tint = CtrlColors.Muted)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(r.name, style = MaterialTheme.typography.titleSmall, maxLines = textLines(2), overflow = TextOverflow.Ellipsis, color = CtrlColors.Text)
            // With large text the date goes to a second line rather than being cut to "T…".
            Text("${progress(r)} · ${whenOpened(r.opened)}", style = CtrlType.Data, color = CtrlColors.Muted, maxLines = textLines(2), overflow = TextOverflow.Ellipsis)
            if (r.pages > 1 && kind != Kind.IMAGE) {
                val f = if (kind == Kind.EPUB) r.position else (r.page + 1f) / r.pages
                Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(CtrlColors.ProgressTrack)) {
                    Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(2.dp)).background(CtrlColors.Accent))
                }
            }
        }
        CtrlSquareButton(Icons.Outlined.MoreVert, stringResource(R.string.more), onMore, size = 40.dp)
    }
}

fun kindIcon(k: Kind): ImageVector = when (k) {
    Kind.PDF -> Icons.Outlined.PictureAsPdf
    Kind.EPUB -> Icons.Outlined.AutoStories
    Kind.COMIC -> Icons.Outlined.Image
    Kind.IMAGE -> Icons.Outlined.Image
}

@Composable
private fun progress(r: Recent): String = when (Kind.fromKey(r.kind)) {
    Kind.EPUB -> stringResource(R.string.chapter_of, r.page + 1, maxOf(r.pages, 1))
    Kind.IMAGE -> stringResource(R.string.picture)
    else -> stringResource(R.string.page_of, r.page + 1, maxOf(r.pages, 1))
}

@Composable
private fun whenOpened(t: Long): String {
    val today = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    return when {
        t >= today -> stringResource(R.string.today)
        t >= today - 86_400_000L -> stringResource(R.string.yesterday)
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(t))
    }
}
