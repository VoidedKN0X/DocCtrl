package com.vknxworks.docctrl.data.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vknxworks.docctrl.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "docctrl")

/** How long DocCtrl can be in the background before the app lock asks again (-1: only after a restart). */
enum class LockTimeout(@StringRes val label: Int, val millis: Long) {
    IMMEDIATELY(R.string.lock_again_immediately, 0L),
    MINUTE_1(R.string.lock_again_1m, 60_000L),
    MINUTES_5(R.string.lock_again_5m, 5 * 60_000L),
    MINUTES_15(R.string.lock_again_15m, 15 * 60_000L),
    HOUR_1(R.string.lock_again_1h, 60 * 60_000L),
    RESTART(R.string.lock_again_restart, -1L),
}

/** How a document fits the screen when it's opened for the first time. Keys as in DocCtrl for Linux. */
enum class Fit(val key: String, @StringRes val label: Int) {
    WIDTH("width", R.string.fit_width),
    PAGE("page", R.string.fit_page),
}

/** The page colours: as the document has them, dark (inverted, hues kept), sepia, or dark only while the app is dark. */
enum class PageColours(val key: String, @StringRes val label: Int) {
    NORMAL("normal", R.string.colours_normal),
    NIGHT("night", R.string.colours_night),
    SEPIA("sepia", R.string.colours_sepia),
    AUTO("auto", R.string.colours_auto),
}

/** Scrolling: one long column of pages, or one page at a time (swipe sideways). */
enum class Scroll(val key: String, @StringRes val label: Int) {
    CONTINUOUS("continuous", R.string.scroll_continuous),
    SINGLE("single", R.string.scroll_single),
}

/** E-book text sizes, in percent. */
val TEXT_SIZES = listOf(80, 90, 100, 115, 130, 150, 175)

data class AppSettings(
    val fit: Fit = Fit.WIDTH,
    val colours: PageColours = PageColours.NORMAL,
    val scroll: Scroll = Scroll.CONTINUOUS,
    /** The screen stays on while a document is open. */
    val keepScreenOn: Boolean = true,
    /** Recent documents (with the page you were on, zoom and bookmarks) are remembered. */
    val rememberRecents: Boolean = true,
    /** E-books: text size in percent, and a serif or sans-serif font. */
    val textSize: Int = 100,
    val serif: Boolean = true,
    /** Library folders (tree URIs the user picked). */
    val folders: List<String> = emptyList(),
    /** Library: by name instead of newest first. */
    val librarySortByName: Boolean = false,
    /** App lock: when it asks again after DocCtrl was in the background. */
    val lockTimeout: LockTimeout = LockTimeout.IMMEDIATELY,
    /** "Hide in screenshots": FLAG_SECURE on the app's windows (screenshots, recordings and the Recents preview). */
    val hideScreenshots: Boolean = false,
    /** "Hide in recent apps": the Recents view shows a blank card. Screenshots still work. */
    val hideRecents: Boolean = false,
)

class SettingsRepository(private val context: Context, scope: CoroutineScope) {
    private object K {
        val fit = stringPreferencesKey("fit")
        val colours = stringPreferencesKey("colours")
        val scroll = stringPreferencesKey("scroll")
        val keepScreenOn = booleanPreferencesKey("keep_screen_on")
        val rememberRecents = booleanPreferencesKey("remember_recents")
        val textSize = intPreferencesKey("text_size")
        val serif = booleanPreferencesKey("serif")
        val folders = stringSetPreferencesKey("folders")
        val sortByName = booleanPreferencesKey("library_sort_name")
        val lockTimeout = stringPreferencesKey("lock_timeout")
        val hideScreenshots = booleanPreferencesKey("hide_screenshots")
        val hideRecents = booleanPreferencesKey("hide_recents")
    }

    /** The settings file. While it can't be read, no document is remembered. */
    val safe = SafePrefs(context.appDataStore, File(context.filesDir, "datastore/docctrl.preferences_pb")) {
        it[K.hideScreenshots] = true
        it[K.hideRecents] = true
        it[K.rememberRecents] = false
    }

    private val prefs: Flow<Preferences> = safe.dataOrCautious

    private val current = MutableStateFlow(safe.cautious.toSettings())
    private val read = MutableStateFlow(false)

    /** The settings; the cautious ones ([safe]) until the saved ones have been read (see [loaded]). */
    val settings: StateFlow<AppSettings> = current

    /**
     * True once the saved settings have been read from storage. Always set after [settings] got its first
     * saved value, so whoever sees `true` here also sees the saved settings.
     */
    val loaded: StateFlow<Boolean> = read

    init {
        scope.launch {
            prefs.map { it.toSettings() }.collect { s ->
                current.value = s
                read.value = true
            }
        }
    }

    /** The user's own settings, once they were read; null while they can't be. For whatever leaves the app, such as a settings file. */
    suspend fun known(): AppSettings? = prefs.first().takeIf { it !== safe.cautious }?.toSettings()

    private fun Preferences.toSettings() = AppSettings(
        fit = Fit.entries.firstOrNull { it.key == this[K.fit] } ?: Fit.WIDTH,
        colours = PageColours.entries.firstOrNull { it.key == this[K.colours] } ?: PageColours.NORMAL,
        scroll = Scroll.entries.firstOrNull { it.key == this[K.scroll] } ?: Scroll.CONTINUOUS,
        keepScreenOn = this[K.keepScreenOn] ?: true,
        rememberRecents = this[K.rememberRecents] ?: true,
        textSize = this[K.textSize]?.takeIf { it in TEXT_SIZES } ?: 100,
        serif = this[K.serif] ?: true,
        folders = this[K.folders]?.sorted() ?: emptyList(),
        librarySortByName = this[K.sortByName] ?: false,
        lockTimeout = enumOr(this[K.lockTimeout], LockTimeout.IMMEDIATELY),
        hideScreenshots = this[K.hideScreenshots] ?: false,
        hideRecents = this[K.hideRecents] ?: false,
    )

    private val _notSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** A change that couldn't be saved although the settings can be read: the app says so ([com.vknxworks.docctrl.ui.components.NotSavedNotice]). */
    val notSaved: SharedFlow<Unit> = _notSaved

    /** Saves a change. False when that isn't possible: then nothing changed. */
    suspend fun update(quiet: Boolean = false, transform: (AppSettings) -> AppSettings): Boolean {
        try {
            safe.edit { p ->
                val s = transform(p.toSettings())
                p[K.fit] = s.fit.key
                p[K.colours] = s.colours.key
                p[K.scroll] = s.scroll.key
                p[K.keepScreenOn] = s.keepScreenOn
                p[K.rememberRecents] = s.rememberRecents
                p[K.textSize] = s.textSize
                p[K.serif] = s.serif
                p[K.folders] = s.folders.toSet()
                p[K.sortByName] = s.librarySortByName
                p[K.lockTimeout] = s.lockTimeout.name
                p[K.hideScreenshots] = s.hideScreenshots
                p[K.hideRecents] = s.hideRecents
            }
            return true
        } catch (_: IOException) {
            if (!quiet && !safe.unreadable.value) _notSaved.tryEmit(Unit)
            // The settings stay as they were.
            return false
        }
    }
}

private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
