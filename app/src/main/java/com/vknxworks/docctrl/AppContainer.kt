package com.vknxworks.docctrl

import android.content.Context
import com.vknxworks.docctrl.data.RecentsRepository
import com.vknxworks.docctrl.data.crypto.DataKeyStore
import com.vknxworks.docctrl.data.crypto.KeystoreWrapper
import com.vknxworks.docctrl.data.lock.LockReset
import com.vknxworks.docctrl.data.lock.LockVault
import com.vknxworks.docctrl.data.settings.SettingsRepository
import com.vknxworks.docctrl.ui.lock.AppLock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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
    val recents = RecentsRepository(context.filesDir, context.cacheDir, appScope, dataKeys, onNotSaved = {
        android.os.Handler(android.os.Looper.getMainLooper()).post { android.widget.Toast.makeText(context, R.string.not_saved, android.widget.Toast.LENGTH_LONG).show() }
    }) { settings.settings.value.rememberRecents }

    /** Documents whose save broke off. Not in the cache: Android may empty that when storage is short. */
    val keptCopies = com.vknxworks.docctrl.data.doc.KeptCopies(java.io.File(context.noBackupFilesDir, "kept"))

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

    /** After the PIN was confirmed. Nothing is sealed with the lock here. Throws, still on, when it can't or the app locked. */
    fun disableLock() = vault.turnOff()

    /**
     * The key behind the PIN can't be used any more and the fingerprint doesn't open the lock either. Unlike "Forgot
     * PIN?" everything stays: nothing is encrypted with that key. The old lock stays until [pin] is saved, so cut off
     * before that, this can be done again.
     */
    suspend fun replaceLostLock(pin: String): Unit = withContext(Dispatchers.Default) { vault.setUp(pin) }

    /**
     * "Forgot PIN?": the PIN can't be recovered, and skipping it would make the lock pointless, so what the lock
     * protects (recent documents, places, bookmarks and page pictures) and every setting are erased with the lock.
     * The documents themselves are never touched.
     * It is written down before anything goes and finished at the next start when it is cut off ([LockReset]).
     */
    fun resetLock() {
        appScope.launch { runReset(LockReset.ERASE) }
    }

    /** At the start, before anything is shown: finishes a reset that was cut off. */
    fun finishReset() {
        vault.unfinishedReset?.let { appScope.launch { runReset(it) } }
    }

    private suspend fun runReset(what: String) {
        val ok = LockReset.run(vault, what, eraseAll = { LockReset.eraseApp(context) }) { error("DocCtrl erases everything") }
        if (!ok) LockReset.tellFailed(context)
    }

    fun onLocked() {
        vault.close()
    }

    fun onUnlocked() {
        AppLock.markUnlocked()
    }

    init {
        AppLock.onLocked = { onLocked() }
        appScope.launch(Dispatchers.IO) { keptCopies.look() }
    }
}

val Context.container: AppContainer
    get() = (applicationContext as DocCtrlApp).container
