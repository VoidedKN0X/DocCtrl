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

    @Test
    fun aListThatOpensAgainJoinsWhatYouReadMeanwhile() {
        val older = listOf(
            Recent("content://a", "A", page = 7, zoom = 2f, opened = 10, bookmarks = listOf(Bookmark(7, "old"), Bookmark(2, "both"))),
            Recent("content://b", "B", page = 3, opened = 9),
            Recent("content://c", "C", page = 5, opened = 8, bookmarks = listOf(Bookmark(5, "c"))),
        )
        val now = listOf(
            Recent("content://d", "D", page = 1, opened = 30),
            // Opened at its start, because its place wasn't known; a bookmark was added.
            Recent("content://a", "A", page = 0, opened = 20, bookmarks = listOf(Bookmark(2, "both"), Bookmark(4, "new"))),
            // Read on: today's place counts.
            Recent("content://c", "C", page = 9, opened = 25),
        )
        val all = RecentList.join(now, older)
        assertEquals(listOf("content://d", "content://c", "content://a", "content://b"), all.map { it.uri })
        val a = all[2]
        assertEquals(7, a.page)
        assertEquals(2f, a.zoom)
        assertEquals(20, a.opened)
        assertEquals(listOf(2, 4, 7), a.bookmarks.map { it.page })
        assertEquals(9, all[1].page)
        assertEquals(1, all[1].bookmarks.size)
    }

    @Test
    fun aBookmarkAddedOrRemovedLeavesTheOnesTheReaderDoesNotKnowOf() {
        // The old list joined, and the open document hasn't seen it yet.
        val joined = Recent("content://a", "A", bookmarks = listOf(Bookmark(2, "old"), Bookmark(7, "old too")))
        val more = joined.plus(Bookmark(4, "new"))
        assertEquals(listOf("old", "new", "old too"), more.bookmarks.map { it.title })
        assertEquals(joined.bookmarks, more.without { it == Bookmark(4, "new") }.bookmarks)
        assertEquals(listOf(4, 7), more.without { it.page == 2 }.bookmarks.map { it.page })
    }

    @Test
    fun aListThatGrewByJoiningKeepsItsLength() {
        val now = List(150) { Recent("content://now/$it", opened = 1000L + it) }
        val older = List(150) { Recent("content://old/$it", opened = 1L + it) }
        val (left, dropped) = RecentList.update(RecentList.join(now, older), "content://new") { it.copy(opened = 5000) }
        assertEquals(300, left.size)
        assertEquals(listOf("content://old/0"), dropped.map { it.uri })
        assertEquals("content://new", left.first().uri)
    }
}
