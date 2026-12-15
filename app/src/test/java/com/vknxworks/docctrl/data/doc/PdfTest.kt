package com.vknxworks.docctrl.data.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater

class PdfTest {
    private fun meta(name: String, pw: String? = null) = PdfMeta(PdfFile(ByteSource(Fixtures.bytes(name)), pw))

    @Test
    fun multipageOutlineLabelsAndProps() {
        val m = meta("multipage.pdf")
        assertEquals(12, m.pageCount)
        val o = m.outline()
        assertEquals(12, o.size)
        assertEquals("Chapter 1", o[0].title)
        assertEquals(0, o[0].depth)
        assertEquals("Part two", o[1].title)
        assertEquals(1, o[1].depth)
        assertTrue(o[0].target is Target.Page)
        val labels = m.pageLabels(12)!!
        assertEquals(listOf("i", "ii", "1", "2"), labels.take(4))
        val p = m.props()
        assertEquals("DocCtrl test document", p.title)
        assertEquals("Alex Example", p.author)
        assertEquals("1.7", p.version)
        assertTrue(p.hasScripts)
        assertTrue(!p.encrypted)
    }

    @Test
    fun linksSayWhatTheyDo() {
        val m = meta("multipage.pdf")
        val all = (0 until m.pageCount).flatMap { m.links(it) }.map { it.target }
        assertTrue(all.any { it is Target.Uri && it.uri == "https://example.org/docctrl-test" })
        assertTrue(all.any { it is Target.Script })
        assertTrue(all.any { it is Target.Launch })
        assertTrue(all.any { it is Target.Page })
        // "Go to chapter 3 (page 6)": the top of page index 5, the link near the top left of page 1.
        val go = m.links(0).first { it.target is Target.Page }
        assertEquals(Target.Page(5, 0f, 0f), go.target)
        assertTrue(go.rect.left in 60f..80f && go.rect.top in 0f..792f)
    }

    @Test
    fun notes() {
        val m = meta("multipage.pdf")
        val n = (0 until m.pageCount).flatMap { m.notes(it) }
        assertTrue(n.isNotEmpty())
        assertTrue(n.any { it.kind == "Text" && it.text.isNotBlank() })
        assertTrue(n.any { it.kind == "Highlight" })
        // Rectangles are from the top of the page.
        n.forEach { assertTrue(it.rect.top >= 0f && it.rect.bottom <= 792f) }
    }

    @Test
    fun formFields() {
        val p = meta("form.pdf").props()
        assertTrue(p.formFields >= 5)
    }

    @Test
    fun encryptedNeedsItsPassword() {
        try {
            meta("encrypted.pdf")
            fail("opened without a password")
        } catch (_: PdfPasswordException) {
        }
        try {
            meta("encrypted.pdf", "wrong")
            fail("opened with a wrong password")
        } catch (_: PdfPasswordException) {
        }
        val m = meta("encrypted.pdf", "secret")
        assertTrue(m.props().encrypted)
        assertTrue(m.pageCount > 0)
        // Strings are decrypted: the title reads as text.
        val t = m.props().title
        assertTrue("title: $t", t.isEmpty() || t.all { it.code in 32..0x2FFF })
        // The owner password opens it too.
        assertNotNull(meta("encrypted.pdf", "owner-secret"))
    }

    @Test
    fun brokenCrossReferencesAreScanned() {
        val b = Fixtures.bytes("multipage.pdf")
        val s = String(b, Charsets.ISO_8859_1)
        val at = s.lastIndexOf("startxref")
        // A wrong startxref offset: the file is read by finding its objects.
        val broken = (s.substring(0, at) + "startxref\n12345\n%%EOF\n").toByteArray(Charsets.ISO_8859_1)
        val m = PdfMeta(PdfFile(ByteSource(broken)))
        assertEquals(12, m.pageCount)
        assertEquals(12, m.outline().size)
    }

    /** PDF 1.5 files: a compressed cross-reference stream (PNG predictor) and objects inside an object stream. */
    @Test
    fun xrefStreamAndObjectStream() {
        val out = ByteArrayOutputStream()
        fun w(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))
        w("%PDF-1.5\n")
        val offs = HashMap<Int, Int>()
        // Objects 1 (catalog), 2 (pages), 3 (page), 4 (info) inside object stream 5.
        val objs = listOf(
            1 to "<< /Type /Catalog /Pages 2 0 R /Outlines 6 0 R /PageLabels << /Nums [0 << /S /A /P (App-) >>] >> >>",
            2 to "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            3 to "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Rotate 90 /Annots [<< /Subtype /Text /Rect [10 10 30 30] /Contents (Hi) /T (Ann) >>] >>",
            4 to "<< /Title <FEFF00C9006C00E9> /Producer (unit test) >>",
        )
        val body = StringBuilder()
        val heads = StringBuilder()
        for ((n, o) in objs) { heads.append("$n ${body.length} "); body.append(o).append('\n') }
        val streamData = (heads.toString() + body).toByteArray(Charsets.ISO_8859_1)
        val first = heads.length
        val z = deflate(streamData)
        offs[5] = out.size()
        w("5 0 obj\n<< /Type /ObjStm /N 4 /First $first /Filter /FlateDecode /Length ${z.size} >>\nstream\n")
        out.write(z)
        w("\nendstream\nendobj\n")
        offs[6] = out.size()
        w("6 0 obj\n<< /First 7 0 R /Count 1 >>\nendobj\n")
        offs[7] = out.size()
        w("7 0 obj\n<< /Title (Only chapter) /Dest [3 0 R /XYZ 0 800 0] >>\nendobj\n")
        // The cross-reference stream: W [1 2 1], PNG Up predictor on 4-byte rows.
        val rows = ArrayList<ByteArray>()
        fun row(t: Int, a: Int, b: Int) = rows.add(byteArrayOf(t.toByte(), (a shr 8).toByte(), a.toByte(), b.toByte()))
        row(0, 0, 0)
        for (n in 1..4) row(2, 5, n - 1)
        row(1, offs[5]!!, 0); row(1, offs[6]!!, 0); row(1, offs[7]!!, 0)
        val xrefAt = out.size()
        row(1, xrefAt, 0)
        val pred = ByteArrayOutputStream()
        var prev = ByteArray(4)
        for (r in rows) {
            pred.write(2)
            for (i in 0 until 4) pred.write((r[i] - prev[i]) and 0xFF)
            prev = r
        }
        val zx = deflate(pred.toByteArray())
        w("8 0 obj\n<< /Type /XRef /Size 9 /W [1 2 1] /Root 1 0 R /Info 4 0 R /Filter /FlateDecode /DecodeParms << /Predictor 12 /Columns 4 >> /Length ${zx.size} >>\nstream\n")
        out.write(zx)
        w("\nendstream\nendobj\nstartxref\n$xrefAt\n%%EOF\n")

        val m = PdfMeta(PdfFile(ByteSource(out.toByteArray())))
        assertEquals(1, m.pageCount)
        assertEquals(842f to 595f, m.pageSize(0))
        assertEquals("Only chapter", m.outline().single().title)
        assertEquals(listOf("App-A"), m.pageLabels(1))
        assertEquals("Élé", m.props().title)
        assertEquals("unit test", m.props().producer)
        val note = m.notes(0).single()
        assertEquals("Hi", note.text)
        assertEquals("Ann", note.author)
        // Rotated 90 degrees: the note at the bottom left of the page shows at its top left.
        assertTrue(note.rect.left in 9f..31f && note.rect.top in 9f..31f)
    }

    @Test
    fun garbageIsRefused() {
        try {
            PdfFile(ByteSource("not a pdf at all".toByteArray()))
            fail()
        } catch (_: java.io.IOException) {
        }
        // Hostile nesting gives up instead of overflowing the stack.
        val deep = "%PDF-1.4\n1 0 obj\n" + "[".repeat(5000) + "\nendobj\ntrailer << /Root 1 0 R >>\n%%EOF"
        val f = runCatching { PdfFile(ByteSource(deep.toByteArray())) }.getOrNull()
        assertNull(f?.let { PdfMeta(it).outline().firstOrNull() })
    }

    @Test
    fun paperNames() {
        assertEquals("A4 (210 × 297 mm)", com.vknxworks.docctrl.ui.reader.paperName(595f, 842f))
        assertEquals("Letter (216 × 279 mm)", com.vknxworks.docctrl.ui.reader.paperName(612f, 792f))
    }

    private fun deflate(b: ByteArray): ByteArray {
        val d = Deflater()
        d.setInput(b)
        d.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return out.toByteArray()
    }
}
