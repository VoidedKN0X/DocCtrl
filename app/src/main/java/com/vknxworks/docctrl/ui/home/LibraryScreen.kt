package com.vknxworks.docctrl.ui.home

import com.vknxworks.docctrl.ui.components.textLines
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.docctrl.R
import com.vknxworks.docctrl.container
import com.vknxworks.docctrl.data.Library
import com.vknxworks.docctrl.ui.components.CtrlSquareButton
import com.vknxworks.docctrl.ui.components.CtrlTextField
import com.vknxworks.docctrl.ui.components.MessageView
import com.vknxworks.docctrl.ui.components.TabTitle
import com.vknxworks.docctrl.ui.components.bottomClearance
import com.vknxworks.docctrl.ui.lock.AppLock
import com.vknxworks.docctrl.ui.nav.LibraryRoute
import com.vknxworks.docctrl.ui.nav.LocalNavigator
import com.vknxworks.docctrl.ui.nav.ReaderRoute
import com.vknxworks.docctrl.ui.nav.rememberTabListState
import com.vknxworks.docctrl.ui.theme.CtrlColors
import com.vknxworks.docctrl.ui.theme.CtrlType
import com.vknxworks.docctrl.ui.theme.Gutter
import com.vknxworks.docctrl.ui.theme.glass
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Adds a library folder: Android's folder picker, then read access to that folder is kept. */
@Composable
fun rememberAddFolder(): () -> Unit {
    val context = LocalContext.current
    val c = context.container
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
        if (tree == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        c.appScope.launch { c.settings.update { s -> s.copy(folders = (s.folders + tree.toString()).distinct()) } }
    }
    return {
        AppLock.expectReturn()
        runCatching { pick.launch(null) }
    }
}

/** Every PDF, e-book and comic in your library folders, newest first or by name, with search. */
@Composable
fun LibraryScreen() {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val items by c.library.items.collectAsStateWithLifecycle()
    val looking by c.library.looking.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val addFolder = rememberAddFolder()
    val open = rememberOpenDocument()
    LaunchedEffect(settings.folders) { c.library.refresh(settings.folders) }
    val shown = remember(items, settings.librarySortByName, query) { Library.sorted(items, settings.librarySortByName, query) }

    Column(Modifier.fillMaxSize()) {
        TabTitle(stringResource(R.string.tab_library), Modifier.statusBarsPadding()) {
            CtrlSquareButton(
                if (settings.librarySortByName) Icons.Outlined.SortByAlpha else Icons.AutoMirrored.Outlined.Sort,
                stringResource(if (settings.librarySortByName) R.string.sort_newest else R.string.sort_by_name),
                { c.appScope.launch { c.settings.update { it.copy(librarySortByName = !it.librarySortByName) } } },
            )
            CtrlSquareButton(Icons.Outlined.Refresh, stringResource(R.string.look_again), { scope.launch { c.library.refresh(settings.folders, force = true) } })
        }
        when {
            settings.folders.isEmpty() -> MessageView(
                Icons.Outlined.FolderOpen, stringResource(R.string.no_folders), stringResource(R.string.no_folders_body),
                actionLabel = stringResource(R.string.add_folder), onAction = addFolder,
            )
            looking && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = CtrlColors.Accent)
                    Text(stringResource(R.string.looking), style = CtrlType.Data, color = CtrlColors.Muted)
                }
            }
            items.isEmpty() -> MessageView(
                Icons.Outlined.CreateNewFolder, stringResource(R.string.no_documents_found), stringResource(R.string.no_documents_found_body),
                actionLabel = stringResource(R.string.open_document), onAction = open,
            )
            else -> LazyColumn(
                state = rememberTabListState(LibraryRoute),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 0.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    CtrlTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.search_by_name)) },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    )
                }
                items(shown, key = { it.uri }) { d ->
                    Row(
                        Modifier.fillMaxWidth().glass().clickable { nav.navigate(ReaderRoute(d.uri, d.name)) }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(CtrlColors.Raised), contentAlignment = Alignment.Center) {
                            Icon(kindIcon(d.kind), null, tint = CtrlColors.Text)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.name, style = MaterialTheme.typography.titleSmall, maxLines = textLines(2), overflow = TextOverflow.Ellipsis)
                            val sub = listOfNotNull(
                                d.folder,
                                d.modified.takeIf { it > 0 }?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) },
                                d.size.takeIf { it >= 0 }?.let { Formatter.formatShortFileSize(context, it) },
                            ).joinToString(" · ")
                            Text(sub, style = CtrlType.Data, color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                item { Spacer(Modifier.bottomClearance()) }
            }
        }
    }
}
