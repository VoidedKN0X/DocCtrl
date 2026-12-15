package com.vknxworks.docctrl.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.vknxworks.docctrl.data.doc.Kind
import com.vknxworks.docctrl.data.doc.Kinds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** A document in a library folder. */
data class LibraryItem(val uri: String, val name: String, val kind: Kind, val modified: Long, val size: Long, val folder: String)

/**
 * The library: every PDF, e-book and comic in the folders you added (through Android's folder picker, which gives
 * DocCtrl read access to that folder only; no storage permission). Kept in memory once looked through.
 */
class Library(private val context: Context) {
    private val _items = MutableStateFlow<List<LibraryItem>>(emptyList())
    val items: StateFlow<List<LibraryItem>> = _items.asStateFlow()
    private val _looking = MutableStateFlow(false)
    val looking: StateFlow<Boolean> = _looking.asStateFlow()
    private var lookedAt: List<String>? = null

    /** Looks through [folders] again (or the first time); [force] even when they didn't change. */
    suspend fun refresh(folders: List<String>, force: Boolean = false) {
        if (!force && lookedAt == folders) return
        _looking.value = true
        try {
            _items.value = withContext(Dispatchers.IO) { folders.flatMap { scan(Uri.parse(it)) }.distinctBy { it.uri } }
            lookedAt = folders
        } finally {
            _looking.value = false
        }
    }

    private fun scan(tree: Uri): List<LibraryItem> {
        val out = ArrayList<LibraryItem>()
        val rootId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return out
        val folderName = folderName(context, tree)
        val queue = ArrayDeque<Pair<String, Int>>()
        queue += rootId to 0
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        var visited = 0
        while (queue.isNotEmpty() && out.size < MAX_ITEMS && visited < MAX_FOLDERS) {
            val (id, depth) = queue.removeFirst()
            visited++
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
            runCatching {
                context.contentResolver.query(children, cols, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        val docId = c.getString(0) ?: continue
                        val name = c.getString(1) ?: continue
                        val mime = c.getString(2) ?: ""
                        if (name.startsWith(".")) continue
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (depth < MAX_DEPTH) queue += docId to depth + 1
                            continue
                        }
                        val kind = Kinds.listed(name) ?: continue
                        out += LibraryItem(
                            DocumentsContract.buildDocumentUriUsingTree(tree, docId).toString(),
                            name, kind, if (c.isNull(3)) 0 else c.getLong(3), if (c.isNull(4)) -1 else c.getLong(4), folderName,
                        )
                    }
                }
            }
        }
        return out
    }

    companion object {
        private const val MAX_ITEMS = 20_000
        private const val MAX_FOLDERS = 5_000
        private const val MAX_DEPTH = 8

        /** A folder's name as the phone shows it. */
        fun folderName(context: Context, tree: Uri): String = runCatching {
            val id = DocumentsContract.getTreeDocumentId(tree)
            context.contentResolver.query(DocumentsContract.buildDocumentUriUsingTree(tree, id), arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: tree.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/') ?: "?"

        /** Library order: newest first, or by name the way people count. */
        fun sorted(items: List<LibraryItem>, byName: Boolean, query: String): List<LibraryItem> {
            val q = query.trim()
            val f = if (q.isEmpty()) items else items.filter { it.name.contains(q, ignoreCase = true) }
            return if (byName) f.sortedWith { a, b -> Kinds.naturalCompare(a.name, b.name) } else f.sortedByDescending { it.modified }
        }
    }
}
