package com.vknxworks.docctrl.data.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KindsTest {
    @Test
    fun kinds() {
        assertEquals(Kind.PDF, Kinds.kindFor("a.PDF"))
        assertEquals(Kind.COMIC, Kinds.kindFor("x.cbz"))
        assertEquals(Kind.COMIC, Kinds.kindFor("x.cbt"))
        assertNull(Kinds.kindFor("x.cbr"))
        assertEquals(Kind.PDF, Kinds.kindFor("noext", head = "%PDF-1.7\n".toByteArray()))
        assertEquals(Kind.EPUB, Kinds.kindFor("noext", head = "PK\u0003\u0004....mimetypeapplication/epub+zip".toByteArray()))
        assertEquals(Kind.COMIC, Kinds.kindFor("noext", head = "PK\u0003\u0004....".toByteArray()))
        assertEquals(Kind.IMAGE, Kinds.kindFor("noext", head = Fixtures.pngHead))
        assertEquals(Kind.PDF, Kinds.kindFor("document", mime = "application/pdf"))
        assertNull(Kinds.kindFor("noext", head = "hello".toByteArray()))
        assertNull(Kinds.listed("photo.jpg"))
        assertEquals(Kind.EPUB, Kinds.listed("Book.EPUB"))
    }

    @Test
    fun naturalOrder() {
        val v = listOf("p10.jpg", "p2.jpg", "P1.jpg", "p02b.jpg").sortedWith(Kinds.naturalOrder)
        assertEquals(listOf("P1.jpg", "p2.jpg", "p02b.jpg", "p10.jpg"), v)
    }

    @Test
    fun pictureSizes() {
        assertEquals(2 to 3, ImageSize.of(Fixtures.pngHead))
        val gif = "GIF89a".toByteArray() + byteArrayOf(5, 0, 7, 0)
        assertEquals(5 to 7, ImageSize.of(gif))
        // A JPEG with an APP0 segment, then SOF0 (height 16, width 32).
        val jpg = byteArrayOf(-1, -40, -1, -32, 0, 4, 0, 0, -1, -64, 0, 11, 8, 0, 16, 0, 32, 3, 0, 0, 0)
        assertEquals(32 to 16, ImageSize.of(jpg))
        assertNull(ImageSize.of(ByteArray(3)))
    }

    @Test
    fun rects() {
        val r = PageRect(10f, 30f, 20f, 10f)
        assertTrue(r.contains(15f, 20f))
        assertEquals(5f, r.distance(25f, 20f))
        assertTrue(r.grow(1f).contains(9.5f, 9.5f))
    }

    @Test
    fun pageLabels() {
        assertEquals("xiv", PageLabels.format("r", 14))
        assertEquals("MMXXVI", PageLabels.format("R", 2026))
        assertEquals("AA", PageLabels.format("A", 27))
        assertEquals("b", PageLabels.format("a", 2))
        assertEquals("", PageLabels.format(null, 3))
    }

    @Test
    fun pdfDates() {
        assertEquals(1767346200000L, PdfDate.parse("D:20260102103000+01'00'"))
        assertEquals(1767225600000L, PdfDate.parse("D:20260101"))
        assertNull(PdfDate.parse("yesterday"))
    }
}
