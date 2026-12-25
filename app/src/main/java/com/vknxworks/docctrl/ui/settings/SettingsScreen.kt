package com.vknxworks.docctrl.ui.settings

import com.vknxworks.docctrl.ui.theme.PulseAccent
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.docctrl.R
import com.vknxworks.docctrl.container
import com.vknxworks.docctrl.data.lock.LockVault
import com.vknxworks.docctrl.data.settings.AppSettings
import com.vknxworks.docctrl.data.settings.LockTimeout
import com.vknxworks.docctrl.data.settings.Fit
import com.vknxworks.docctrl.data.settings.PageColours
import com.vknxworks.docctrl.data.settings.Scroll
import com.vknxworks.docctrl.data.settings.TEXT_SIZES
import com.vknxworks.docctrl.data.Library
import com.vknxworks.docctrl.ui.home.rememberAddFolder
import com.vknxworks.docctrl.ui.theme.CtrlColors
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.content.Intent
import android.net.Uri
import com.vknxworks.docctrl.ui.components.ConfirmDialog
import com.vknxworks.docctrl.ui.components.Group
import com.vknxworks.docctrl.ui.components.GroupChoice
import com.vknxworks.docctrl.ui.components.GroupRow
import com.vknxworks.docctrl.ui.components.GroupSwitch
import com.vknxworks.docctrl.ui.components.ScreenTopBar
import com.vknxworks.docctrl.ui.lock.AppLock
import com.vknxworks.docctrl.ui.lock.PinRequest
import com.vknxworks.docctrl.ui.lock.findActivity
import kotlinx.coroutines.launch

/**
 * Settings, opened from the You page (tap the profile picture). DocCtrl follows the phone's dark theme
 * setting (Ctrl / Signal), so there are no theme settings.
 */
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    fun set(transform: (AppSettings) -> AppSettings) {
        scope.launch { c.settings.update(transform) }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.settings))
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(top = 4.dp, bottom = 24.dp),
        ) {
            ReadingGroup(settings) { t -> set(t) }

            LibraryGroup(settings)

            RecentsGroup(settings)

            BackupGroup()

            PrivacyAndSecurityGroup(settings)
        }
    }
}

/** How documents open: fit, page colours, scrolling, the screen, and e-books' text. */
@Composable
private fun ReadingGroup(settings: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Group(stringResource(R.string.group_reading)) {
        GroupChoice(
            stringResource(R.string.fit_title),
            Fit.entries.map { it to stringResource(if (it == Fit.WIDTH) R.string.fit_width_sub else R.string.fit_page_sub) },
            settings.fit,
            icon = Icons.Outlined.FitScreen,
        ) { f -> set { it.copy(fit = f) } }
        GroupChoice(
            stringResource(R.string.page_colours),
            PageColours.entries.map { it to stringResource(it.label) },
            settings.colours,
            icon = Icons.Outlined.Palette,
        ) { k -> set { it.copy(colours = k) } }
        GroupChoice(
            stringResource(R.string.scrolling),
            Scroll.entries.map { it to stringResource(it.label) },
            settings.scroll,
            icon = Icons.Outlined.SwapVert,
        ) { k -> set { it.copy(scroll = k) } }
        GroupSwitch(
            stringResource(R.string.keep_screen_on),
            stringResource(R.string.keep_screen_on_sub),
            checked = settings.keepScreenOn,
            icon = Icons.Outlined.LightMode,
        ) { on -> set { it.copy(keepScreenOn = on) } }
        GroupChoice(
            stringResource(R.string.ebook_text_size),
            TEXT_SIZES.map { it to "$it %" },
            settings.textSize,
            icon = Icons.Outlined.FormatSize,
        ) { v -> set { it.copy(textSize = v) } }
        GroupSwitch(
            stringResource(R.string.serif_font),
            stringResource(R.string.serif_font_sub),
            checked = settings.serif,
            icon = Icons.Outlined.FontDownload,
        ) { on -> set { it.copy(serif = on) } }
    }
}

/** The folders whose documents show in Library. */
@Composable
private fun LibraryGroup(settings: AppSettings) {
    val context = LocalContext.current
    val c = context.container
    val add = rememberAddFolder()
    Group(stringResource(R.string.library_folders), footer = stringResource(R.string.library_footer)) {
        settings.folders.forEach { f ->
            val name = remember(f) { Library.folderName(context, Uri.parse(f)) }
            GroupRow(
                name,
                stringResource(R.string.folder_sub),
                icon = Icons.Outlined.Folder,
                trailing = {
                    TextButton(onClick = {
                        runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(f), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                        c.appScope.launch { c.settings.update { s -> s.copy(folders = s.folders - f) } }
                    }) { Text(stringResource(R.string.remove), color = CtrlColors.Error) }
                },
            )
        }
        GroupRow(stringResource(R.string.add_folder), icon = Icons.Outlined.CreateNewFolder, onClick = add)
    }
}

/** Remembering recent documents, and forgetting them. */
@Composable
private fun RecentsGroup(settings: AppSettings) {
    val context = LocalContext.current
    val c = context.container
    val list by c.recents.list.collectAsStateWithLifecycle()
    val aside by c.recents.aside.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    Group(stringResource(R.string.group_recents)) {
        GroupSwitch(
            stringResource(R.string.remember_recents),
            stringResource(R.string.remember_recents_sub),
            checked = settings.rememberRecents,
            icon = Icons.Outlined.History,
        ) { on -> c.appScope.launch { c.settings.update { it.copy(rememberRecents = on) } } }
        GroupRow(
            stringResource(R.string.clear_recents),
            stringResource(R.string.clear_recents_sub),
            icon = Icons.Outlined.DeleteSweep,
            onClick = if (list.isNotEmpty() || aside) ({ confirmClear = true }) else null,
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.clear_recents_title),
            body = stringResource(R.string.clear_recents_sub) + if (aside) ". " + stringResource(R.string.clear_recents_aside) else "",
            confirm = stringResource(R.string.clear),
            onDismiss = { confirmClear = false },
            onConfirm = {
                val app = context.applicationContext
                c.recents.clearAll { ok ->
                    app.mainExecutor.execute { Toast.makeText(app, if (ok) R.string.recents_cleared else R.string.settings_unreadable_failed, Toast.LENGTH_LONG).show() }
                }
                confirmClear = false
            },
        )
    }
}

/** Privacy and security: the shared Ctrl series app lock, then hiding DocCtrl in screenshots. */
@Composable
private fun PrivacyAndSecurityGroup(settings: AppSettings) {
    val context = LocalContext.current
    val c = context.container
    val bioAvailable = remember { AppLock.biometricAvailable(context) }
    val lockOn = c.vault.enabled
    Group(androidx.compose.ui.res.stringResource(R.string.pulse_appearance)) {
        GroupSwitch(
            androidx.compose.ui.res.stringResource(R.string.pulse_wallpaper),
            androidx.compose.ui.res.stringResource(R.string.pulse_wallpaper_subtitle),
            checked = PulseAccent.enabled,
            onChange = { PulseAccent.set(it) },
        )
        GroupSwitch(
            androidx.compose.ui.res.stringResource(R.string.island_reduce_transparency),
            androidx.compose.ui.res.stringResource(R.string.island_reduce_transparency_subtitle),
            checked = PulseAccent.reduceTransparency,
            onChange = { PulseAccent.changeReduceTransparency(it) },
        )
    }
    Group(stringResource(R.string.group_privacy), footer = stringResource(R.string.privacy_footer)) {
        GroupRow(stringResource(R.string.network), stringResource(R.string.network_sub), icon = Icons.Outlined.WifiOff)
        GroupSwitch(
            stringResource(R.string.app_lock),
            stringResource(R.string.app_lock_subtitle),
            checked = lockOn,
            icon = Icons.Outlined.Lock,
        ) { on -> AppLock.request = if (on) PinRequest.ENABLE else PinRequest.DISABLE }
        if (lockOn) {
            GroupRow(
                stringResource(R.string.lock_change_pin),
                stringResource(R.string.lock_change_pin_subtitle, LockVault.PIN_MIN),
                icon = Icons.Outlined.Password,
                showChevron = true,
                onClick = { AppLock.request = PinRequest.CHANGE },
            )
            GroupSwitch(
                stringResource(R.string.lock_fingerprint),
                stringResource(if (bioAvailable || c.vault.biometricEnabled) R.string.lock_fingerprint_subtitle else R.string.lock_fingerprint_unavailable),
                checked = c.vault.biometricEnabled,
                icon = Icons.Outlined.Fingerprint,
            ) { on ->
                if (!on) {
                    c.vault.disableBiometric()
                } else if (bioAvailable) {
                    val activity = context.findActivity()
                    val cipher = c.vault.biometricEnrolCipher()
                    if (activity == null || cipher == null) {
                        Toast.makeText(context, context.getString(R.string.lock_fingerprint_setup_failed), Toast.LENGTH_SHORT).show()
                    } else {
                        AppLock.biometricPrompt(
                            activity,
                            context.getString(R.string.lock_fingerprint_enable_title),
                            context.getString(R.string.lock_fingerprint_enable_subtitle),
                            cipher,
                        ) { unlocked ->
                            if (!c.vault.finishBiometricEnrol(unlocked)) {
                                Toast.makeText(context, context.getString(R.string.lock_fingerprint_setup_failed), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
            GroupChoice(
                stringResource(R.string.lock_again),
                LockTimeout.entries.map { it to stringResource(it.label) },
                settings.lockTimeout,
                icon = Icons.Outlined.Timer,
            ) { t -> c.appScope.launch { c.settings.update { it.copy(lockTimeout = t) } } }
        }
        GroupSwitch(
            stringResource(R.string.hide_screenshots),
            stringResource(R.string.hide_screenshots_subtitle),
            checked = settings.hideScreenshots,
            icon = Icons.Outlined.VisibilityOff,
        ) { on -> c.appScope.launch { c.settings.update { it.copy(hideScreenshots = on) } } }
        GroupSwitch(
            stringResource(R.string.hide_recents),
            stringResource(R.string.hide_recents_subtitle),
            checked = settings.hideRecents,
            icon = Icons.Outlined.Layers,
        ) { on -> c.appScope.launch { c.settings.update { it.copy(hideRecents = on) } } }
    }
}
