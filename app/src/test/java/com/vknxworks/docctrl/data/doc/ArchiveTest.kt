package com.vknxworks.docctrl.data.doc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class ArchiveTest {
    private val pages = (1..12).map { "pages/p$it.png" to (Fixtures.pngHead + ByteArray(it * 100) { k -> (k % 7).toByte() }) }

    @Test
    fun zipStoredAndDeflated() {
        val z = Fixtures.zip(pages + ("notes.txt" to "hello".toByteArray()), stored = setOf("pages/p1.png", "notes.txt"))
        val a = Archive.open(ByteSource(z))
        assertTrue(a is ZipArchive)
        assertEquals(13, a.entries.size)
        for ((name, data) in pages) assertArrayEquals(name, data, a.read(a.find(name)!!))
        assertEquals("hello", String(a.read(a.find("notes.txt")!!)))
        // The first bytes without reading all of it, deflated or not.
        assertEquals(2 to 3, ImageSize.of(a.readHead(a.find("pages/p5.png")!!, 64)))
        assertEquals(2 to 3, ImageSize.of(a.readHead(a.find("pages/p1.png")!!, 64)))
    }

    @Test
    fun cutOffZipIsDamaged() {
        val z = Fixtures.zip(pages)
        for (cut in listOf(z.size - 10, z.size / 2, 40)) {
            try {
                val a = Archive.open(ByteSource(z.copyOf(cut)))
                a.entries.forEach { a.read(it) }
                fail("cut at $cut opened")
            } catch (e: IOException) {
                // Damaged or not readable: never a crash or wrong data.
            }
        }
    }

    @Test
    fun corruptEntryFailsItsChecksum() {
        val z = Fixtures.zip(listOf("a.txt" to ByteArray(4000) { 'x'.code.toByte() }), stored = setOf("a.txt"))
        val bad = z.copyOf().also { it[100] = 'y'.code.toByte() }
        val a = Archive.open(ByteSource(bad))
        try {
            a.read(a.entries[0])
            fail("corrupt data read")
        } catch (_: DamagedArchiveException) {
        }
    }

    @Test
    fun tar() {
        val t = Fixtures.tar(pages.take(3))
        val a = Archive.open(ByteSource(t))
        assertTrue(a is TarArchive)
        assertEquals(pages.take(3).map { it.first }, a.entries.map { it.name })
        assertArrayEquals(pages[2].second, a.read(a.entries[2]))
        assertEquals(2 to 3, ImageSize.of(a.readHead(a.entries[0], 32)))
    }

    @Test
    fun notAnArchive() {
        try {
            Archive.open(ByteSource("just text".toByteArray()))
            fail()
        } catch (_: IOException) {
        }
    }
}
