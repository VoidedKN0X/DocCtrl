package com.vknxworks.docctrl.data.doc

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class KeptCopiesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val dir by lazy { File(tmp.root, "kept") }
    private val whole = ByteArray(200_000) { (it % 251).toByte() }

    /** A picked file whose app stops after [room] bytes, or says another length. */
    private class Picked(var content: ByteArray, var room: Int = Int.MAX_VALUE, var says: Long? = null, var opens: Boolean = true) : SavePlace {
        var opened = 0
        override fun holds(part: File) = KeptCopies.same(part, content.inputStream())
        override fun open(): OutputStream {
            if (!opens) throw IOException("not allowed")
            opened++
            content = ByteArray(0)
            return object : ByteArrayOutputStream() {
                override fun write(b: ByteArray, off: Int, len: Int) {
                    val n = minOf(len, room - size())
                    super.write(b, off, n)
                    content = toByteArray()
                    if (n < len) throw IOException("full")
                }
            }
        }
        override fun length() = says ?: content.size.toLong()
    }

    private fun nothingKept(k: KeptCopies) {
        assertNull(k.waiting.value)
        assertEquals(0, dir.listFiles().orEmpty().size)
    }

    private fun put(b: ByteArray): (File) -> Boolean = { it.writeBytes(b); true }

    @Test
    fun aDocumentSavedOverItselfIsReadBeforeItIsEmptied() {
        val k = KeptCopies(dir)
        val picked = Picked(ByteArray(10))
        assertEquals(SaveResult.SAVED, k.save("a.pdf", picked, put(whole)))
        assertTrue(whole.contentEquals(picked.content))
        nothingKept(k)
    }

    @Test
    fun theSameContentIsNotWrittenAgain() {
        val k = KeptCopies(dir)
        val picked = Picked(whole.copyOf())
        assertEquals(SaveResult.SAVED, k.save("a.pdf", picked, put(whole)))
        assertEquals(0, picked.opened)
        nothingKept(k)
    }

    @Test
    fun nothingIsTouchedWhenTheCopyCantBeMade() {
        val old = ByteArray(10)
        val k = KeptCopies(dir)
        val picked = Picked(old)
        assertEquals(SaveResult.FAILED, k.save("a.pdf", picked) { throw IOException("no space") })
        assertEquals(SaveResult.FAILED, k.save("a.pdf", picked) { false })
        nothingKept(k)
        // Not even the folder can be made.
        dir.deleteRecursively(); dir.writeText("in the way")
        assertEquals(SaveResult.FAILED, k.save("a.pdf", picked, put(whole)))
        assertEquals(0, picked.opened)
        assertTrue(old === picked.content)
    }

    @Test
    fun aFileThatCantBeOpenedKeepsNothing() {
        val k = KeptCopies(dir)
        assertEquals(SaveResult.FAILED, k.save("a.pdf", Picked(ByteArray(10), opens = false), put(whole)))
        nothingKept(k)
    }

    @Test
    fun brokenOffHalfwayTheDocumentStaysUntilItIsSavedElsewhere() {
        assertEquals(SaveResult.KEPT, KeptCopies(dir).save("a.pdf", Picked(whole.copyOf(5), room = 70_000), put(whole)))
        // A new start.
        val k = KeptCopies(dir).apply { look() }
        val copy = k.waiting.value!!
        assertEquals("a.pdf", copy.name)
        assertEquals(false, k.saveAgain(copy, Picked(ByteArray(0), room = 3)))
        assertTrue(whole.contentEquals(k.waiting.value!!.file.readBytes()))
        val elsewhere = Picked(ByteArray(0))
        assertEquals(true, k.saveAgain(copy, elsewhere))
        assertTrue(whole.contentEquals(elsewhere.content))
        nothingKept(k)
    }

    @Test
    fun anotherLengthThanWrittenIsNotSavedAndNoLengthIsFine() {
        val k = KeptCopies(dir)
        assertEquals(SaveResult.KEPT, k.save("a.pdf", Picked(ByteArray(0), says = 12), put(whole)))
        k.discard(k.waiting.value!!)
        nothingKept(k)
        assertEquals(SaveResult.SAVED, k.save("a.pdf", Picked(ByteArray(0), says = -1), put(whole)))
        nothingKept(k)
    }

    @Test
    fun aCopyThatWasntWholeYetGoesAtTheNextStart() {
        File(dir, "x").mkdirs()
        File(dir, "x/part").writeText("half")
        val k = KeptCopies(dir).apply { look() }
        nothingKept(k)
    }
}
