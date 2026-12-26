package com.vknxworks.docctrl.ui.reader

import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vknxworks.docctrl.R
import com.vknxworks.docctrl.container
import com.vknxworks.docctrl.data.doc.Book
import com.vknxworks.docctrl.data.doc.ImageDoc
import com.vknxworks.docctrl.data.doc.IncompleteBookException
import com.vknxworks.docctrl.data.doc.Kind
import com.vknxworks.docctrl.data.doc.PagedDoc
import com.vknxworks.docctrl.data.doc.PdfDoc
import com.vknxworks.docctrl.data.doc.PdfPasswordException
import com.vknxworks.docctrl.data.doc.openBook
import com.vknxworks.docctrl.ui.components.CtrlTextField
import com.vknxworks.docctrl.ui.components.MessageView
import com.vknxworks.docctrl.ui.components.PillButton
import com.vknxworks.docctrl.ui.components.ScreenTopBar
import com.vknxworks.docctrl.ui.nav.LocalNavigator
import com.vknxworks.docctrl.ui.nav.ReaderRoute
import com.vknxworks.docctrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private sealed class Loaded {
    data object Loading : Loaded()
    data class Failed(val message: Int) : Loaded()
    data class Password(val file: DocFile, val wrong: Boolean) : Loaded()
    data class Paged(val doc: PagedDoc, val file: DocFile) : Loaded()
    data class Reading(val book: Book, val pfd: ParcelFileDescriptor, val file: DocFile) : Loaded()
}

/** Opens a document: PDFs, comics and pictures in the page reader, e-books in the book reader. */
@Composable
fun ReaderScreen(route: ReaderRoute) {
    val context = LocalContext.current
    val nav = LocalNavigator.current
    var state by remember { mutableStateOf<Loaded>(Loaded.Loading) }
    var password by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val uri = remember { Uri.parse(route.uri) }

    LaunchedEffect(attempt) {
        // Opened from another app, right at the start: where you were is read first. Never waited for long.
        withTimeoutOrNull(3_000) { context.container.recents.ready.first { it } }
        state = withContext(Dispatchers.IO) {
            val file = Docs.describe(context, uri, route.name) ?: return@withContext Loaded.Failed(R.string.open_failed)
            when (file.kind) {
                null -> Loaded.Failed(R.string.cant_open_kind)
                Kind.PDF -> try {
                    Loaded.Paged(PdfDoc.open(context, uri, password), file)
                } catch (e: PdfPasswordException) {
                    Loaded.Password(file, wrong = password != null)
                } catch (e: Throwable) {
                    Loaded.Failed(R.string.damaged)
                }
                Kind.COMIC -> runCatching { Loaded.Paged(ImageDoc.openComic(context, uri), file) }.getOrElse { Loaded.Failed(R.string.damaged) }
                Kind.IMAGE -> runCatching { Loaded.Paged(ImageDoc.openImage(context, uri), file) }.getOrElse { Loaded.Failed(R.string.damaged) }
                Kind.EPUB -> try {
                    val (book, pfd) = openBook(context, uri)
                    Loaded.Reading(book, pfd, file)
                } catch (e: IncompleteBookException) {
                    Loaded.Failed(R.string.book_incomplete)
                } catch (e: Throwable) {
                    Loaded.Failed(R.string.damaged)
                }
            }
        }
    }
    // The document is closed when you leave it.
    val current = state
    DisposableEffect(current) {
        onDispose {
            when (current) {
                is Loaded.Paged -> current.doc.close()
                is Loaded.Reading -> runCatching { current.pfd.close() }
                else -> {}
            }
        }
    }

    when (val s = current) {
        Loaded.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CtrlColors.Accent) }
        is Loaded.Failed -> Column(Modifier.fillMaxSize()) {
            ScreenTopBar(route.name.ifBlank { stringResource(R.string.app_name) })
            MessageView(Icons.Outlined.ErrorOutline, stringResource(R.string.open_failed), stringResource(s.message), actionLabel = stringResource(R.string.back), onAction = { nav.back() })
        }
        is Loaded.Password -> PasswordView(s.file.name, s.wrong) { pw ->
            password = pw
            state = Loaded.Loading
            attempt++
        }
        is Loaded.Paged -> PagedReader(s.doc, s.file, route.page)
        is Loaded.Reading -> BookReader(s.book, s.file, route.page)
    }
}

/** Asks for a PDF's password. It stays in memory while the document is open, never in a file. */
@Composable
private fun PasswordView(name: String, wrong: Boolean, onOpen: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenTopBar(name)
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(Icons.Outlined.Lock, null, tint = CtrlColors.Muted)
                Text(stringResource(R.string.protected_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(
                    stringResource(if (wrong) R.string.password_wrong else R.string.protected_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (wrong) CtrlColors.Error else CtrlColors.Muted,
                    textAlign = TextAlign.Center,
                )
                CtrlTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.password)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onGo = { if (text.isNotEmpty()) onOpen(text) }),
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(4.dp))
                PillButton(stringResource(R.string.open), { onOpen(text) }, Modifier.fillMaxWidth(), enabled = text.isNotEmpty())
            }
        }
    }
}
