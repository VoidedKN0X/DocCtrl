package com.vknxworks.docctrl.data

import com.vknxworks.docctrl.data.doc.Kind
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentsTest {
    @Test
    fun updateAndOrder() {
        var (l, _) = RecentList.update(emptyList(), "content://a") { it.copy(opened = 1, page = 4) }
        l = RecentList.update(l, "content://b") { it.copy(opened = 2) }.first
        assertEquals("content://b", l[0].uri)
        l = RecentList.update(l, "content://a") { it.copy(opened = 3) }.first
        assertEquals(listOf("content://a", "content://b"), l.map { it.uri })
        assertEquals(4, l[0].page)
    }

    @Test
    fun keepsAtMostMax() {
        var l = emptyList<Recent>()
        var dropped = emptyList<Recent>()
        for (i in 0..RecentList.MAX + 4) {
            val r = RecentList.update(l, "content://$i") { it.copy(opened = i.toLong()) }
            l = r.first
            dropped = dropped + r.second
        }
        assertEquals(RecentList.MAX, l.size)
        assertEquals(5, dropped.size)
        assertEquals("content://0", dropped.first().uri)
    }

    @Test
    fun librarySorting() {
        val items = listOf(
            LibraryItem("u1", "Book 10.epub", Kind.EPUB, 3, 0, "Books"),
            LibraryItem("u2", "book 2.pdf", Kind.PDF, 9, 0, "Books"),
            LibraryItem("u3", "Comic.cbz", Kind.COMIC, 5, 0, "Comics"),
        )
        assertEquals(listOf("u2", "u3", "u1"), Library.sorted(items, byName = false, query = "").map { it.uri })
        assertEquals(listOf("u2", "u1", "u3"), Library.sorted(items, byName = true, query = "").map { it.uri })
        assertEquals(listOf("u2", "u1"), Library.sorted(items, byName = true, query = "BOOK").map { it.uri })
    }
}
