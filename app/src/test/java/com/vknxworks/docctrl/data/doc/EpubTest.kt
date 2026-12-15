package com.vknxworks.docctrl.data.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class EpubTest {
    @Test
    fun xhtmlToBlocks() {
        val x = """<?xml version="1.0"?><html><head><title>T</title><style>p{color:red}</style></head><body>
            <h1 id="c1">Chapter &amp; One</h1>
            <p>Some <b>bold</b>   and <i>italic</i> text.<br/>Next line.</p>
            <ul><li>One</li><li>Two <a href="ch2.xhtml#x">link</a></li></ul>
            <blockquote><p>Quoted</p></blockquote>
            <pre>  code
  more</pre>
            <img src="../img/a.png" alt="A picture"/>
            <script>alert(1)</script><hr/></body></html>"""
        val c = Epub.chapter("OEBPS/text/ch1.xhtml", x)
        assertEquals(Block.Heading(1, listOf(Span("Chapter & One"))), c.blocks[0])
        val p = (c.blocks[1] as Block.Para).spans
        assertEquals("Some bold and italic text.\nNext line.", p.joinToString("") { it.text })
        assertTrue(p[1].bold && p[3].italic)
        assertTrue(c.blocks[2] is Block.Item && (c.blocks[2] as Block.Item).depth == 1)
        assertEquals("OEBPS/text/ch2.xhtml#x", (c.blocks[3] as Block.Item).spans[1].link)
        assertTrue(c.blocks[4] is Block.Quote)
        assertEquals(Block.Pre("  code\n  more"), c.blocks[5])
        assertEquals(Block.Picture("OEBPS/img/a.png", "A picture"), c.blocks[6])
        assertEquals(Block.Rule, c.blocks[7])
        assertEquals(8, c.blocks.size)
        assertEquals(0, c.anchors["c1"])
    }

    @Test
    fun pathsAndEntities() {
        assertEquals("OEBPS/text/ch 1.xhtml", Epub.resolve("OEBPS/content.opf", "text/ch%201.xhtml#a"))
        assertEquals("a/d.png", Epub.resolve("a/b/c.xhtml", "../d.png"))
        assertEquals("<AB&unknown;&", Epub.unescape("&lt;&#65;&#x42;&unknown;&amp;"))
        assertEquals("%aéé", Epub.percentDecode("%aé%C3%A9"))
    }

    @Test
    fun tocs() {
        val nav = """<html><body><nav epub:type="toc"><ol><li><a href="a.xhtml">First</a><ol><li><a href="b.xhtml#s">Sub</a></li></ol></li></ol></nav><nav epub:type="landmarks"><ol><li><a href="a.xhtml">X</a></li></ol></nav></body></html>"""
        val idx: (String) -> Int? = { h -> listOf("OEBPS/a.xhtml", "OEBPS/b.xhtml").indexOf(h).takeIf { it >= 0 } }
        val t = Epub.navToc("OEBPS/nav.xhtml", nav, idx)
        assertEquals(2, t.size)
        assertEquals(TocItem("Sub", 1, 1, "s"), t[1])
        val ncx = """<ncx><navMap><navPoint><navLabel><text>One</text></navLabel><content src="a.xhtml"/><navPoint><navLabel><text>Two</text></navLabel><content src="b.xhtml"/></navPoint></navPoint></navMap></ncx>"""
        val n = Epub.ncxToc("OEBPS/toc.ncx", ncx, idx)
        assertEquals(listOf("One" to 0, "Two" to 1), n.map { it.title to it.depth })
    }

    @Test
    fun testBook() {
        val b = Epub.open(ByteSource(Fixtures.bytes("book.epub")))
        assertEquals("The Test Book", b.title)
        assertEquals("Alex Example", b.author)
        assertEquals("A synthetic book for tests.", b.description)
        assertEquals(3, b.chapters.size)
        assertEquals(3, b.toc.size)
        assertNotNull(b.picture("OEBPS/images/cover.png"))
        assertEquals(2 to 0, b.locate("OEBPS/text/ch3.xhtml#c3"))
        assertEquals("Chapter 2", b.chapterTitle(1))
    }

    /** A book cut off anywhere (a stopped download) never opens with blank or missing chapters. */
    @Test
    fun truncatedBook() {
        val full = Fixtures.bytes("book.epub")
        var cut = 40
        while (cut < full.size) {
            try {
                val b = Epub.open(ByteSource(full.copyOf(cut)))
                assertEquals("cut at $cut", 3, b.chapters.size)
                assertTrue("cut at $cut", b.chapters.all { it.blocks.isNotEmpty() })
            } catch (_: IOException) {
            }
            cut += 97
        }
    }

    /** Broken and hostile book text: every parser must give up gracefully, never throw. */
    @Test
    fun hostileTextNeverCrashes() {
        var state = 0x5eed1234abcd0001L
        fun next(): Long { state = state xor (state shl 13); state = state xor (state ushr 7); state = state xor (state shl 17); return state }
        fun below(n: Int) = ((next() ushr 1) % maxOf(n, 1)).toInt()
        val seeds = listOf(
            """<?xml version="1.0"?><html xmlns="http://www.w3.org/1999/xhtml"><head><title>T&amp;é</title></head><body><h1 id="a">Één</h1><p class="x">Tekst &hellip; &#233; &#x1F600; <a href="ch%C3%A92.xhtml#n1">link</a><img src="../img/a%20b.png" alt="é"/><br/></p><ol><li>één</li></ol><table><tr><td>1</td></tr></table></body></html>""",
            """<nav epub:type="toc"><ol><li><a href="text/ch1.xhtml">Één</a><ol><li><a href="text/ch1.xhtml#s">Sub</a></li></ol></li></ol></nav>""",
            """<ncx><navMap><navPoint id="n1" playOrder="1"><navLabel><text>Ch&amp;1</text></navLabel><content src="ch1.xhtml%23x"/><navPoint><navLabel><text>ж</text></navLabel><content src="../ch2.xhtml"/></navPoint></navPoint></navMap></ncx>""",
            "<p>日本語のテキスト<ruby>漢<rt>かん</rt></ruby>&nbsp;🙂 RTL: مرحبا</p>",
            "<<<>>>&&&;;; <a href='x' b=\"y\" c=z d><!-- c --><![CDATA[ x ]]><?pi?>",
            "%%%%e%9%zz%C3%%A9%aé%😀",
        )
        val specials = listOf('<', '>', '&', ';', '%', '"', '\'', '/', '=', '#', 'é', 'ж', '\u0000')
        val index: (String) -> Int? = { h -> if (h.length % 3 == 0) h.length % 5 else null }
        repeat(4000) { round ->
            val c = StringBuilder(seeds[round % seeds.size])
            repeat(1 + below(8)) {
                val i = below(c.length + 1)
                when (below(5)) {
                    0 -> if (c.isNotEmpty()) c.deleteCharAt(minOf(i, c.length - 1))
                    1 -> c.insert(i, specials[below(specials.size)])
                    2 -> c.setLength(below(c.length + 1))
                    3 -> repeat(below(300)) { c.insert(minOf(i, c.length), '<') }
                    else -> c.insert(i, below(0xD000).toChar())
                }
            }
            val s = c.toString()
            Epub.unescape(s); Epub.tokens(s); Epub.attrs(s)
            Epub.chapter("OEBPS/text/ch1.xhtml", s)
            Epub.resolve("OEBPS/text/ch1.xhtml", s); Epub.resolve(s, "../x.xhtml#a")
            Epub.percentDecode(s)
            Epub.navToc("OEBPS/nav.xhtml", s, index); Epub.ncxToc("OEBPS/toc.ncx", s, index)
        }
        assertFalse(Epub.tokens("<p>x").isEmpty())
    }
}
