package com.vknxworks.docctrl.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.docctrl.R
import com.vknxworks.docctrl.container
import com.vknxworks.docctrl.data.doc.ChosenFile
import com.vknxworks.docctrl.data.doc.KeptCopies
import com.vknxworks.docctrl.data.doc.SaveResult
import com.vknxworks.docctrl.ui.lock.AppLock
import com.vknxworks.docctrl.ui.reader.Docs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A save broke off after the file you picked was opened, and DocCtrl still has the whole document. Stays until that is saved
 * somewhere else or thrown away, also after a restart. Put it where the app is unlocked: it says the document's name.
 */
@Composable
fun KeptCopyNotice(copies: KeptCopies) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val waiting by copies.waiting.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    // The one you are asked about once more.
    var sure by rememberSaveable { mutableStateOf(false) }
    // The type doesn't matter to Android here; with this one it leaves the name as it is.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { to ->
        if (to != null) {
            busy = true
            // Not with this page's scope: turning the phone must not leave the outcome unsaid.
            context.container.appScope.launch(Dispatchers.Main) {
                val ok = withContext(Dispatchers.IO) {
                    // Android may have ended DocCtrl behind the file page.
                    if (copies.waiting.value == null) copies.look()
                    copies.waiting.value?.let { copies.saveAgain(it, Docs.PickedFile(context.applicationContext, to)) }.let { ok ->
                        if (ok != true) ChosenFile.deleteIfEmpty(context.applicationContext.contentResolver, to)
                        ok == true
                    }
                }
                if (ok) Docs.tell(context.applicationContext, SaveResult.SAVED)
                failed = !ok
                busy = false
            }
        }
    }
    val copy = waiting ?: return
    CtrlAlertDialog(
        onDismissRequest = { if (sure && !busy) sure = false },
        title = { Text(stringResource(if (sure) R.string.kept_sure else R.string.kept_title)) },
        text = {
            val body = stringResource(if (sure) R.string.kept_sure_body else R.string.kept_body, copy.name)
            Text(if (failed && !sure) body + "\n\n" + stringResource(R.string.kept_failed) else body, Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = {
            if (sure) {
                TextButton({
                    busy = true
                    scope.launch {
                        withContext(Dispatchers.IO) { copies.discard(copy) }
                        sure = false
                        failed = false
                        busy = false
                    }
                }, enabled = !busy) { Text(stringResource(R.string.kept_discard)) }
            } else {
                TextButton({
                    failed = false
                    AppLock.expectReturn()
                    pick.launch(copy.name)
                }, enabled = !busy) { Text(stringResource(R.string.kept_elsewhere)) }
            }
        },
        dismissButton = {
            if (sure) TextButton({ sure = false }, enabled = !busy) { Text(stringResource(R.string.cancel)) }
            else TextButton({ sure = true }, enabled = !busy) { Text(stringResource(R.string.kept_discard)) }
        },
        guard = sure,
    )
}
