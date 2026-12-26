package com.vknxworks.docctrl.data.doc

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Arrays
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** How a save ended. [KEPT]: the file you picked was opened but not written whole; the document is still in [KeptCopies]. */
enum class SaveResult { SAVED, FAILED, KEPT }

/** The file somebody picked to save to. */
interface SavePlace {
    /** Whether [part] is in it already, so that nothing has to be written. */
    fun holds(part: File): Boolean
    /** Opens it to write, which empties it. */
    fun open(): OutputStream
    /** How long it is now; negative when its app doesn't say. */
    fun length(): Long
}

/**
 * Documents on their way to a file you picked. That file can be the document itself, and opening it to write empties it. So the
 * document is whole in [dir] before that, and stays there until the picked file is written and closed. What is still in [dir]
 * at a later start is one that may be the only whole one left: [waiting], until you saved it elsewhere or threw it away.
 */
class KeptCopies(private val dir: File) {
    class Copy internal constructor(internal val folder: File) {
        val file = File(folder, DOC)
        val name: String get() = runCatching { File(folder, NAME).readText() }.getOrNull()?.ifBlank { null } ?: "document"
    }

    private val _waiting = MutableStateFlow<Copy?>(null)

    /** The copy to ask about, one at a time. */
    val waiting: StateFlow<Copy?> = _waiting

    /** Being saved at this moment, by this process. */
    private val running = mutableSetOf<String>()

    /** What an earlier start left. A copy that wasn't whole yet goes: the picked file hadn't been touched. */
    @Synchronized
    fun look() {
        val here = dir.listFiles().orEmpty().filter { it.name !in running }.sortedBy { it.lastModified() }
        here.filterNot { File(it, DOC).isFile }.forEach { it.deleteRecursively() }
        _waiting.value = here.firstOrNull { File(it, DOC).isFile }?.let(::Copy)
    }

    /** Saves to [place] what [write] puts in the file it is given; [name] is what the document is called. */
    fun save(name: String, place: SavePlace, write: (File) -> Boolean): SaveResult {
        val folder = File(dir, UUID.randomUUID().toString())
        synchronized(this) { running += folder.name }
        var kept = false
        try {
            val whole = runCatching {
                check(folder.mkdirs())
                val part = File(folder, PART)
                File(folder, NAME).writeText(name)
                check(write(part) && part.renameTo(File(folder, DOC)))
            }.isSuccess
            if (!whole) return SaveResult.FAILED
            val result = into(place, File(folder, DOC))
            kept = result == SaveResult.KEPT
            return result
        } finally {
            if (!kept) folder.deleteRecursively()
            synchronized(this) { running -= folder.name }
            if (kept) look()
        }
    }

    /** Saves a kept copy somewhere else. It goes only when that worked. */
    fun saveAgain(copy: Copy, place: SavePlace): Boolean {
        val ok = into(place, copy.file) == SaveResult.SAVED
        if (ok) discard(copy)
        return ok
    }

    fun discard(copy: Copy) {
        copy.folder.deleteRecursively()
        look()
    }

    private fun into(place: SavePlace, doc: File): SaveResult {
        if (runCatching { place.holds(doc) }.getOrDefault(false)) return SaveResult.SAVED
        val out = runCatching { place.open() }.getOrNull() ?: return SaveResult.FAILED
        val written = runCatching { out.use { o -> doc.inputStream().use { it.copyTo(o, 1 shl 16) } } }.isSuccess
        val length = runCatching { place.length() }.getOrDefault(-1L)
        return if (written && (length < 0 || length == doc.length())) SaveResult.SAVED else SaveResult.KEPT
    }

    companion object {
        private const val PART = "part"
        private const val DOC = "doc"
        private const val NAME = "name"

        /** Whether [other] has exactly what is in [file]. */
        fun same(file: File, other: InputStream): Boolean = file.inputStream().use { mine ->
            val a = ByteArray(1 shl 16)
            val b = ByteArray(a.size)
            while (true) {
                val n = mine.readNBytes(a, 0, a.size)
                if (n != other.readNBytes(b, 0, b.size) || !Arrays.equals(a, 0, n, b, 0, n)) return false
                if (n == 0) return true
            }
            @Suppress("UNREACHABLE_CODE") false
        }
    }
}
