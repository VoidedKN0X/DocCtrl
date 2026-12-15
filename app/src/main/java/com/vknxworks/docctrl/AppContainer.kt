package com.vknxworks.docctrl

import android.content.Context
import com.vknxworks.docctrl.data.RecentsRepository
import com.vknxworks.docctrl.data.crypto.DataKeyStore
import com.vknxworks.docctrl.data.crypto.KeystoreWrapper
import com.vknxworks.docctrl.data.lock.LockVault
import com.vknxworks.docctrl.data.settings.AppSettings
import com.vknxworks.docctrl.data.settings.SettingsRepository
import com.vknxworks.docctrl.ui.lock.AppLock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext

/** Manual dependency container; one per process. */
class AppContainer(val context: Context) {
    /**
     * Background work that outlives a screen (saving recents and settings). A failure there (for example a
     * full disk) must never close the app, so it's dropped here instead of crashing.
     */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, _ -> })

    val settings = SettingsRepository(context, appScope)

    /**
     * The key the recent documents are encrypted with at rest. Nothing is asked of the phone's secure hardware
     * here: that happens on a background thread, the first time the list is read or saved.
     */
    private val dataKeys = DataKeyStore(context.filesDir, KeystoreWrapper("docctrl_data_at_rest"))

    /** Recent documents with where you were and your bookmarks. Nothing is kept while "Remember" is off. */
    val recents = RecentsRepository(context, appScope, dataKeys) { settings.settings.value.rememberRecents }

    /** Every document in the library folders. */
    val library = com.vknxworks.docctrl.data.Library(context)

    /** The app lock's PIN and fingerprint key (the shared Ctrl series lock). */
    val vault = LockVault(context, "docctrl")

    /** Turns the app lock on with [pin]. */
    suspend fun enableLock(pin: String) {
        // Unlocked first, so the lock screen doesn't flash up while the PIN is being saved.
        AppLock.markUnlocked()
        withContext(Dispatchers.Default) { vault.setUp(pin) }
    }

    /** Turns the app lock off (after the PIN was confirmed). */
    fun disableLock() {
        vault.disable()
    }

    /**
     * "Forgot PIN?": the PIN can't be recovered, and skipping it would make the lock pointless, so what the lock
     * protects (recent documents, places, bookmarks and page pictures) and every setting are deleted and the lock
     * turned off. The documents themselves are never touched.
     */
    suspend fun forgetEverything() {
        recents.clearAll()
        settings.update { AppSettings() }
        vault.disable()
        AppLock.markUnlocked()
    }

    fun onLocked() {
        vault.close()
    }

    fun onUnlocked() {
        AppLock.markUnlocked()
    }

    init {
        AppLock.onLocked = { onLocked() }
    }
}

val Context.container: AppContainer
    get() = (applicationContext as DocCtrlApp).container
