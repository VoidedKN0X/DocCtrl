package com.vknxworks.docctrl.data

import android.content.Context
import com.vknxworks.docctrl.data.crypto.DataKeyStore
import com.vknxworks.docctrl.data.crypto.SealedFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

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
)

/** Pure list operations, tested on the JVM. */
object RecentList {
    const val MAX = 200

    /** [list] with the entry for [uri] changed (or added), newest first, at most [MAX]; and the entries dropped. */
    fun update(list: List<Recent>, uri: String, f: (Recent) -> Recent): Pair<List<Recent>, List<Recent>> {
        val old = list.firstOrNull { it.uri == uri } ?: Recent(uri)
        val changed = f(old).copy(uri = uri)
        val all = (listOf(changed) + list.filter { it.uri != uri }).sortedByDescending { it.opened }
        return all.take(MAX) to all.drop(MAX)
    }
}

/**
 * Recent documents, each with the page you were on, its zoom, rotation and your bookmarks, in a JSON file in
 * DocCtrl's private storage, encrypted at rest with the app's data key ([DataKeyStore], [SealedFile]); and a
 * small picture of each one's first page in the cache. Nothing is written while "Remember recent documents" is off.
 *
 * A sealed file that can't be opened (the key in the phone's secure storage is gone, or the file is damaged)
 * is never overwritten: it is moved aside as `recents.json.unreadable` and a new list starts. "Clear recent
 * documents" deletes it too.
 */
class RecentsRepository(context: Context, private val scope: CoroutineScope, private val keys: DataKeyStore, private val enabled: () -> Boolean) {
    private val dir: File = context.filesDir
    private val file = File(dir, FILE)
    private val tmp = File(dir, TMP)
    private val thumbs = File(context.cacheDir, "thumbs")
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Recent.serializer())
    private val lock = Mutex()
    private var loaded = false
    private var blocked = false

    private val _list = MutableStateFlow<List<Recent>>(emptyList())

    /** Newest first. */
    val list: StateFlow<List<Recent>> = _list.asStateFlow()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) { lock.withLock { loadLocked() } }
    }

    fun get(uri: String): Recent? = _list.value.firstOrNull { it.uri == uri }

    /** Changes (or adds) the entry for [uri]. Does nothing while recents are off. */
    fun update(uri: String, f: (Recent) -> Recent) {
        if (!enabled()) return
        val (kept, dropped) = RecentList.update(_list.value, uri, f)
        dropped.forEach { thumbFile(it.uri).delete() }
        save(kept)
    }

    fun remove(uri: String) {
        thumbFile(uri).delete()
        save(_list.value.filter { it.uri != uri })
    }

    /** Forgets every recent document, place, bookmark and page picture. */
    fun clearAll() {
        thumbs.listFiles()?.forEach { it.delete() }
        save(emptyList(), dropAside = true)
    }

    /** The first page's picture for [uri]. */
    fun thumbFile(uri: String): File {
        val h = MessageDigest.getInstance("SHA-256").digest(uri.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
        thumbs.mkdirs()
        return File(thumbs, "$h.png")
    }

    private fun save(list: List<Recent>, dropAside: Boolean = false) {
        _list.value = list
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                if (dropAside) {
                    dir.listFiles().orEmpty().filter { it.name.startsWith(ASIDE) }.forEach { it.delete() }
                    blocked = false
                }
                loadLocked()
                if (blocked) return@withLock
                write(_list.value)
            }
        }
    }

    private fun loadLocked() {
        if (loaded) return
        loaded = true
        val fromFile = runCatching { readFile() }.getOrNull().orEmpty()
        if (fromFile.isNotEmpty()) {
            _list.value = (_list.value + fromFile).distinctBy { it.uri }.sortedByDescending { it.opened }.take(RecentList.MAX)
        }
        _ready.value = true
    }

    private fun readFile(): List<Recent>? {
        if (!file.exists()) return null
        val bytes = file.readBytes()
        if (SealedFile.isSealed(bytes)) {
            val key = keys.get(create = false)
            val plain = key?.let { runCatching { SealedFile.open(it, bytes) }.getOrNull() }
            if (plain == null) {
                val moved = runCatching {
                    var aside = File(dir, ASIDE)
                    if (aside.exists()) aside = File(dir, "$ASIDE.${System.currentTimeMillis()}")
                    file.renameTo(aside)
                }.getOrDefault(false)
                if (!moved) blocked = true
                return null
            }
            return decode(plain)
        }
        return decode(bytes)
    }

    private fun decode(plain: ByteArray): List<Recent>? =
        runCatching { json.decodeFromString(serializer, String(plain, Charsets.UTF_8)) }.getOrNull()

    private fun write(list: List<Recent>): Boolean = runCatching {
        if (list.isEmpty()) {
            file.delete()
        } else {
            val plain = json.encodeToString(serializer, list).toByteArray(Charsets.UTF_8)
            val sealed = keys.get(create = true)?.let { SealedFile.sealChecked(it, plain) }
            SealedFile.writeAtomic(file, tmp, sealed ?: plain)
        }
        true
    }.getOrDefault(false)

    companion object {
        private const val FILE = "recents.json"
        private const val TMP = "recents.json.tmp"
        private const val ASIDE = "recents.json.unreadable"
    }
}
