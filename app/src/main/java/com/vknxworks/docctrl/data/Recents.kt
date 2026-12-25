package com.vknxworks.docctrl.data

import com.vknxworks.docctrl.data.crypto.DataKeyStore
import com.vknxworks.docctrl.data.crypto.Kept
import com.vknxworks.docctrl.data.crypto.KeptFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/** How long a change that can't be saved is tried again: for a day, as long as the app runs. */
internal val KEEP_TRYING: List<Long> = listOf(300L, 1_000L, 4_000L, 15_000L, 60_000L) + List(288) { 300_000L }

@Serializable
data class Bookmark(
    /** Page index (0-based); e-books: the chapter. */
    val page: Int,
    val title: String = "",
    val created: Long = 0,
    /** E-books: the block in the chapter. */
    val block: Int = 0,
)

/** A recent document with where you were in it. The same fields as DocCtrl for Linux's recents.json. */
@Serializable
data class Recent(
    val uri: String,
    val name: String = "",
    /** pdf, epub, comic or image. */
    val kind: String = "pdf",
    val pages: Int = 0,
    /** The page you were on (0-based); e-books: the chapter. */
    val page: Int = 0,
    /** width, page or free (a zoom of your own). */
    val fit: String = "",
    val zoom: Float = 1f,
    /** Quarter turns clockwise. */
    val rotation: Int = 0,
    /** This document's own scrolling (continuous/single), when changed from the menu. */
    val scroll: String? = null,
    /** This document's own page colours, when changed from the menu. */
    val colours: String? = null,
    /** E-books: where you were, as a fraction of the book; and the block in the chapter. */
    val position: Float = 0f,
    val block: Int = 0,
    val opened: Long = 0,
    val bookmarks: List<Bookmark> = emptyList(),
) {
    /** With one bookmark more. Only the change: an open document may not know yet which others there are. */
    fun plus(mark: Bookmark) = copy(bookmarks = (bookmarks + mark).sortedWith(compareBy({ it.page }, { it.block })))

    /** Without the bookmarks that [which] says; the others stay. */
    fun without(which: (Bookmark) -> Boolean) = copy(bookmarks = bookmarks.filterNot(which))
}

/** Pure list operations, tested on the JVM. */
object RecentList {
    const val MAX = 200

    /** [list] with the entry for [uri] changed (or added), newest first, at most [MAX]; and the entries dropped. */
    fun update(list: List<Recent>, uri: String, f: (Recent) -> Recent): Pair<List<Recent>, List<Recent>> {
        val old = list.firstOrNull { it.uri == uri } ?: Recent(uri)
        val changed = f(old).copy(uri = uri)
        val all = (listOf(changed) + list.filter { it.uri != uri }).sortedByDescending { it.opened }
        // A list that an old one joined can be longer: it keeps that length, and doesn't lose all of the rest at once.
        val room = maxOf(MAX, list.size)
        return all.take(room) to all.drop(room)
    }

    /** [now] with what [older], a list that couldn't be opened for a while, knows besides it. */
    fun join(now: List<Recent>, older: List<Recent>): List<Recent> {
        val before = older.associateBy { it.uri }
        return (now.map { n -> before[n.uri]?.let { join(n, it) } ?: n } + older.filter { o -> now.none { it.uri == o.uri } }).sortedByDescending { it.opened }
    }

    /** The same document in both. It opened at its start when its place wasn't known: that doesn't replace the place. */
    private fun join(now: Recent, older: Recent): Recent {
        val marks = (now.bookmarks + older.bookmarks).distinctBy { it.page to it.block }.sortedWith(compareBy({ it.page }, { it.block }))
        return if (now.page == 0 && now.block == 0) older.copy(name = now.name.ifEmpty { older.name }, opened = maxOf(now.opened, older.opened), bookmarks = marks)
        else now.copy(bookmarks = marks)
    }
}

/**
 * Recent documents, each with the page you were on, its zoom, rotation and your bookmarks, in a JSON file in
 * DocCtrl's private storage, encrypted at rest with the app's data key and never written unencrypted ([Kept]); and a
 * small picture of each one's first page in the cache. Nothing is written while "Remember recent documents" is off.
 *
 * Documents open without this list. While it can't be opened, new places and bookmarks are kept in memory and join it
 * once it opens. If its key is really lost it is kept aside, a new list starts, and it still joins if it ever opens
 * again. "Clear recent documents" deletes it too.
 */
class RecentsRepository(
    private val dir: File,
    cacheDir: File,
    private val scope: CoroutineScope,
    keys: DataKeyStore,
    onNotSaved: () -> Unit = {},
    retries: List<Long>? = null,
    private val enabled: () -> Boolean,
) {
    private val thumbs = File(cacheDir, "thumbs")
    private val _list = MutableStateFlow<List<Recent>>(emptyList())
    private val kept = file(dir, keys).let { f ->
        Kept(f, emptyList(), keys, scope, onChange = { _list.value = it }, goOn = true, onNotSaved = onNotSaved, retries = retries ?: KEEP_TRYING)
    }

    /** Newest first. */
    val list: StateFlow<List<Recent>> = _list.asStateFlow()
    /** The list has been read, or can't be opened. */
    val ready: StateFlow<Boolean> = kept.ready
    /** The list can't be opened now. What you do meanwhile joins it later. */
    val unreadable: StateFlow<Boolean> = kept.unreadable
    /** There is an earlier list that can't be opened: the one in use, or one kept aside. */
    val aside: StateFlow<Boolean> = kept.aside

    init {
        kept.start()
    }

    fun get(uri: String): Recent? = _list.value.firstOrNull { it.uri == uri }

    /** "Try again". */
    fun retry() = kept.retry()

    /** Changes (or adds) the entry for [uri]. Does nothing while recents are off. */
    fun update(uri: String, f: (Recent) -> Recent) {
        if (!enabled()) return
        kept.post { now ->
            val (left, dropped) = RecentList.update(now, uri, f)
            dropped.forEach { thumbFile(it.uri).delete() }
            left
        }
    }

    fun remove(uri: String) {
        thumbFile(uri).delete()
        kept.post { now -> now.filter { it.uri != uri } }
    }

    /** Forgets every recent document, place, bookmark and page picture, also a list that can't be opened. */
    fun clearAll(done: (Boolean) -> Unit = {}) {
        scope.launch(Dispatchers.IO) {
            thumbs.listFiles()?.forEach { it.delete() }
            done(try { kept.wipe(); true } catch (_: java.io.IOException) { false })
        }
    }

    /** The first page's picture for [uri]. */
    fun thumbFile(uri: String): File {
        val h = MessageDigest.getInstance("SHA-256").digest(uri.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
        thumbs.mkdirs()
        return File(thumbs, "$h.png")
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val serializer = ListSerializer(Recent.serializer())

        fun file(dir: File, keys: DataKeyStore) = KeptFile(
            dir, "recents.json", keys, emptyList(),
            decode = { json.decodeFromString(serializer, it) }, encode = { json.encodeToString(serializer, it) }, merge = RecentList::join,
        )
    }
}
