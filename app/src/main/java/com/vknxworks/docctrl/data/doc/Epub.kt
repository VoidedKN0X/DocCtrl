package com.vknxworks.docctrl.data.doc

import java.io.IOException

/**
 * EPUB e-books, read without a web engine: the book's chapters (XHTML) are turned into headings,
 * paragraphs, lists, quotes, code and pictures, shown as reflowing text in the font and size you
 * choose. Styles, scripts and anything online in the book are ignored. Pure Kotlin (tested on the JVM).
 */
data class Span(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val mono: Boolean = false,
    val sup: Boolean = false,
    /** Where it links to (a chapter file and anchor inside the book, or a web address). */
    val link: String? = null,
)

sealed class Block {
    data class Heading(val level: Int, val spans: List<Span>) : Block()
    data class Para(val spans: List<Span>) : Block()
    data class Quote(val spans: List<Span>) : Block()
    data class Item(val depth: Int, val spans: List<Span>) : Block()
    data class Pre(val text: String) : Block()
    /** A picture: its path inside the book, and its description. */
    data class Picture(val path: String, val alt: String) : Block()
    data object Rule : Block()

    /** The text of the block, for search and selection. */
    fun plain(): String = when (this) {
        is Heading -> spans.joinToString("") { it.text }
        is Para -> spans.joinToString("") { it.text }
        is Quote -> spans.joinToString("") { it.text }
        is Item -> spans.joinToString("") { it.text }
        is Pre -> text
        is Picture -> alt
        Rule -> ""
    }
}

data class Chapter(
    /** Its path inside the book. */
    val href: String,
    val blocks: List<Block>,
    /** Element ids and the block they start at. */
    val anchors: Map<String, Int>,
)

data class TocItem(val title: String, val depth: Int, val chapter: Int, val anchor: String?)

class Book(
    val title: String,
    val author: String,
    val language: String,
    val publisher: String,
    val description: String,
    val chapters: List<Chapter>,
    val toc: List<TocItem>,
    /** Pictures by their path inside the book; read when shown. */
    val pictures: Map<String, ArchiveEntry>,
    private val archive: Archive? = null,
) {
    /** A picture's bytes, or null when it's missing or damaged. */
    fun picture(path: String): ByteArray? {
        val e = pictures[path] ?: return null
        return runCatching { archive?.read(e, 32L * 1024 * 1024) }.getOrNull()
    }

    /** The chapter and block a link inside the book points at. */
    fun locate(link: String): Pair<Int, Int>? {
        val file = link.substringBefore('#')
        val frag = if (link.contains('#')) link.substringAfter('#') else ""
        val ch = chapters.indexOfFirst { it.href == file }
        if (ch < 0) return null
        val block = if (frag.isEmpty()) 0 else chapters[ch].anchors[frag] ?: 0
        return ch to block
    }

    /** A chapter's title from the table of contents, else its first heading. */
    fun chapterTitle(ch: Int): String {
        val t = toc.firstOrNull { it.chapter == ch && it.anchor == null } ?: toc.firstOrNull { it.chapter == ch }
        if (t != null) return t.title
        return chapters.getOrNull(ch)?.blocks?.firstNotNullOfOrNull { (it as? Block.Heading)?.spans?.joinToString("") { s -> s.text } } ?: ""
    }
}

/** The book is cut off or damaged part-way (a download that stopped). */
class IncompleteBookException : IOException("incomplete")

object Epub {
    private const val MAX_FILE = 32L * 1024 * 1024

    // ---------- A small, forgiving XML/HTML reader ----------

    sealed class Tok {
        data class Open(val name: String, val attrs: List<Pair<String, String>>, val selfClose: Boolean) : Tok()
        data class Close(val name: String) : Tok()
        data class Text(val text: String) : Tok()
    }

    private val ENTITIES = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "mdash" to "—", "ndash" to "–", "hellip" to "…", "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“",
        "rdquo" to "”", "laquo" to "«", "raquo" to "»", "copy" to "©", "reg" to "®", "trade" to "™",
        "shy" to "­", "middot" to "·", "bull" to "•", "eacute" to "é", "egrave" to "è", "agrave" to "à",
        "euml" to "ë", "iuml" to "ï", "ouml" to "ö", "uuml" to "ü", "auml" to "ä", "szlig" to "ß", "ccedil" to "ç",
    )

    private fun entity(name: String): String? {
        val hex = name.removePrefix("#x").removePrefix("#X")
        if (hex != name && name.length > 2) return hex.toIntOrNull(16)?.let(::cp)
        if (name.startsWith("#")) return name.substring(1).toIntOrNull()?.let(::cp)
        return ENTITIES[name]
    }

    private fun cp(c: Int): String? = if (c in 1..0x10FFFF && c !in 0xD800..0xDFFF) String(Character.toChars(c)) else null

    fun unescape(s: String): String {
        if (!s.contains('&')) return s
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val amp = s.indexOf('&', i)
            if (amp < 0) { out.append(s, i, s.length); break }
            out.append(s, i, amp)
            val semi = s.indexOf(';', amp + 1)
            val e = if (semi > amp && semi - amp - 1 <= 10) entity(s.substring(amp + 1, semi)) else null
            if (e != null) {
                out.append(e)
                i = semi + 1
            } else {
                out.append('&')
                i = amp + 1
            }
        }
        return out.toString()
    }

    private fun local(name: String): String = name.substringAfterLast(':').lowercase()

    internal fun attrs(s: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        var i = 0
        val n = s.length
        while (i < n) {
            while (i < n && (s[i].isWhitespace() || s[i] == '/')) i++
            val start = i
            while (i < n && !s[i].isWhitespace() && s[i] != '=' && s[i] != '/') i++
            if (start == i) { i++; continue }
            val name = s.substring(start, i).lowercase()
            while (i < n && s[i].isWhitespace()) i++
            if (i < n && s[i] == '=') {
                i++
                while (i < n && s[i].isWhitespace()) i++
                val v: String
                if (i < n && (s[i] == '"' || s[i] == '\'')) {
                    val q = s[i]
                    i++
                    val vs = i
                    while (i < n && s[i] != q) i++
                    v = s.substring(vs, minOf(i, n))
                    i++
                } else {
                    val vs = i
                    while (i < n && !s[i].isWhitespace()) i++
                    v = s.substring(vs, i)
                }
                out += name to unescape(v)
            } else {
                out += name to ""
            }
        }
        return out
    }

    fun tokens(s: String): List<Tok> {
        val out = ArrayList<Tok>()
        var i = 0
        val n = s.length
        while (i < n) {
            val lt = s.indexOf('<', i)
            if (lt < 0) { out += Tok.Text(unescape(s.substring(i))); break }
            if (lt > i) out += Tok.Text(unescape(s.substring(i, lt)))
            i = lt
            if (s.startsWith("<!--", i)) {
                val e = s.indexOf("-->", i + 4)
                i = if (e < 0) n else e + 3
                continue
            }
            if (s.startsWith("<![CDATA[", i)) {
                val e = s.indexOf("]]>", i + 9)
                val end = if (e < 0) n else e
                out += Tok.Text(s.substring(i + 9, end))
                i = if (e < 0) n else e + 3
                continue
            }
            if (s.startsWith("<!", i) || s.startsWith("<?", i)) {
                val e = s.indexOf('>', i)
                i = if (e < 0) n else e + 1
                continue
            }
            val gt = s.indexOf('>', i)
            if (gt < 0) break
            val inner = s.substring(i + 1, gt)
            i = gt + 1
            if (inner.startsWith("/")) {
                out += Tok.Close(local(inner.substring(1).trim()))
                continue
            }
            val selfClose = inner.endsWith("/")
            val body = inner.trimEnd('/')
            val sp = body.indexOfFirst { it.isWhitespace() }
            val name = local(if (sp < 0) body else body.substring(0, sp))
            val a = if (sp < 0) "" else body.substring(sp + 1)
            // Raw text: what's in a script or style is skipped whole.
            if (!selfClose && (name == "script" || name == "style")) {
                val end = s.indexOf("</$name", i, ignoreCase = true)
                i = if (end < 0) n else s.indexOf('>', end).let { if (it < 0) n else it + 1 }
                continue
            }
            out += Tok.Open(name, attrs(a), selfClose)
        }
        return out
    }

    private fun attr(a: List<Pair<String, String>>, name: String): String? =
        a.firstOrNull { it.first == name || local(it.first) == name }?.second

    /** "a/b/../c.png" relative to [base]'s folder, without "..", "." and "#fragment". */
    fun resolve(base: String, href: String): String {
        val h = percentDecode(href.substringBefore('#'))
        if (h.isEmpty()) return base
        val parts = if (h.startsWith("/")) ArrayList() else base.split('/').toMutableList().also { it.removeAt(it.size - 1) }
        for (p in h.split('/')) {
            when (p) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
                else -> parts += p
            }
        }
        return parts.joinToString("/")
    }

    fun percentDecode(s: String): String {
        val b = s.toByteArray(Charsets.UTF_8)
        val out = java.io.ByteArrayOutputStream(b.size)
        var i = 0
        while (i < b.size) {
            if (b[i] == '%'.code.toByte() && i + 2 < b.size) {
                val h = Character.digit(b[i + 1].toInt().toChar(), 16)
                val l = Character.digit(b[i + 2].toInt().toChar(), 16)
                if (b[i + 1] >= 0 && b[i + 2] >= 0 && h >= 0 && l >= 0) {
                    out.write(h * 16 + l)
                    i += 3
                    continue
                }
            }
            out.write(b[i].toInt())
            i++
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    // ---------- Chapters ----------

    private class Builder {
        val blocks = ArrayList<Block>()
        val anchors = HashMap<String, Int>()
        var spans = ArrayList<Span>()
        /** What the text being collected becomes: null (a paragraph or quote), a heading or a list item. */
        var kind: Block? = null
        var bold = 0
        var italic = 0
        var mono = 0
        var sup = 0
        val link = ArrayList<String?>()
        var pre = 0
        val preText = StringBuilder()
        var quote = 0
        var list = 0
        var skip = 0

        fun pushText(text: String) {
            if (skip > 0) return
            if (pre > 0) { preText.append(text); return }
            val t = StringBuilder(text.length)
            var space = spans.lastOrNull()?.text?.endsWith(' ') ?: true
            for (c in text) {
                if (c.isWhitespace() && c != ' ') {
                    if (!space) { t.append(' '); space = true }
                } else {
                    t.append(c)
                    space = false
                }
            }
            if (t.isEmpty()) return
            val l = link.asReversed().firstOrNull { it != null }
            val span = Span(t.toString(), bold > 0, italic > 0, mono > 0, sup > 0, l)
            val last = spans.lastOrNull()
            if (last != null && last.bold == span.bold && last.italic == span.italic && last.mono == span.mono && last.sup == span.sup && last.link == span.link) {
                spans[spans.size - 1] = last.copy(text = last.text + span.text)
                return
            }
            spans += span
        }

        fun lineBreak() {
            val last = spans.lastOrNull() ?: return
            spans[spans.size - 1] = last.copy(text = last.text.trimEnd() + "\n")
        }

        fun flush() {
            val s = spans
            spans = ArrayList()
            if (s.isNotEmpty()) s[0] = s[0].copy(text = s[0].text.trimStart())
            if (s.isNotEmpty()) s[s.size - 1] = s[s.size - 1].copy(text = s[s.size - 1].text.trimEnd())
            s.removeAll { it.text.isEmpty() }
            if (s.isEmpty()) return
            val k = kind
            kind = null
            blocks += when {
                k is Block.Heading -> Block.Heading(k.level, s)
                k is Block.Item -> Block.Item(k.depth, s)
                quote > 0 -> Block.Quote(s)
                else -> Block.Para(s)
            }
        }

        fun start(k: Block?) {
            flush()
            kind = k
        }
    }

    private val PARA = setOf("p", "div", "section", "article", "dd", "dt", "figcaption", "caption", "tr", "aside", "header", "footer", "center")
    private val HEADINGS = setOf("h1", "h2", "h3", "h4", "h5", "h6")
    private val BOLD = setOf("b", "strong", "th")
    private val ITALIC = setOf("i", "em", "cite", "var", "dfn")
    private val MONO = setOf("code", "tt", "kbd", "samp")

    /** A chapter's blocks from its XHTML; [href] is its path inside the book (for pictures and links). */
    fun chapter(href: String, xhtml: String): Chapter {
        val b = Builder()
        var inBody = !xhtml.contains("<body")
        for (tok in tokens(xhtml)) {
            when (tok) {
                is Tok.Open -> {
                    val name = tok.name
                    val a = tok.attrs
                    if (name == "body") inBody = true
                    if (!inBody) continue
                    val id = attr(a, "id") ?: if (name == "a") attr(a, "name") else null
                    // An anchor points at the block being built (or the next one).
                    if (id != null && id !in b.anchors) b.anchors[id] = b.blocks.size
                    when {
                        name in HEADINGS -> b.start(Block.Heading(name.substring(1).toIntOrNull() ?: 2, emptyList()))
                        name in PARA -> b.start(null)
                        name == "li" -> b.start(Block.Item(maxOf(b.list, 1), emptyList()))
                        name == "ul" || name == "ol" -> { b.flush(); b.list = minOf(b.list + 1, 255) }
                        name == "blockquote" -> { b.flush(); b.quote++ }
                        name == "pre" -> { b.flush(); b.pre++ }
                        name == "br" -> b.lineBreak()
                        name == "hr" -> { b.flush(); b.blocks += Block.Rule }
                        name in BOLD -> b.bold++
                        name in ITALIC -> b.italic++
                        name in MONO -> b.mono++
                        name == "sup" -> b.sup++
                        name == "td" -> b.pushText(" ")
                        name == "a" -> b.link += attr(a, "href")?.let { h ->
                            when {
                                h.contains("://") || h.startsWith("mailto:") -> h
                                h.startsWith("#") -> "$href$h"
                                else -> {
                                    val r = resolve(href, h.substringBefore('#'))
                                    val f = if (h.contains('#')) h.substringAfter('#') else ""
                                    if (f.isEmpty()) r else "$r#$f"
                                }
                            }
                        }
                        name == "img" || name == "image" -> {
                            val src = attr(a, "src") ?: attr(a, "href") ?: ""
                            if (src.isNotEmpty() && !src.contains("://")) {
                                b.flush()
                                b.blocks += Block.Picture(resolve(href, src), attr(a, "alt") ?: "")
                            }
                        }
                        (name == "head" || name == "title") && !tok.selfClose -> b.skip++
                    }
                    if (tok.selfClose && name == "a" && b.link.isNotEmpty()) b.link.removeAt(b.link.size - 1)
                }
                is Tok.Close -> {
                    if (!inBody) continue
                    val name = tok.name
                    when {
                        name in HEADINGS || name in PARA || name == "li" -> b.flush()
                        name == "ul" || name == "ol" -> { b.flush(); b.list = maxOf(b.list - 1, 0) }
                        name == "blockquote" -> { b.flush(); b.quote = maxOf(b.quote - 1, 0) }
                        name == "pre" -> {
                            b.pre = maxOf(b.pre - 1, 0)
                            if (b.pre == 0) {
                                val t = b.preText.toString().trim('\n')
                                b.preText.setLength(0)
                                if (t.isNotEmpty()) b.blocks += Block.Pre(t)
                            }
                        }
                        name in BOLD -> b.bold = maxOf(b.bold - 1, 0)
                        name in ITALIC -> b.italic = maxOf(b.italic - 1, 0)
                        name in MONO -> b.mono = maxOf(b.mono - 1, 0)
                        name == "sup" -> b.sup = maxOf(b.sup - 1, 0)
                        name == "a" -> if (b.link.isNotEmpty()) b.link.removeAt(b.link.size - 1)
                        name == "head" || name == "title" -> b.skip = maxOf(b.skip - 1, 0)
                        name == "body" -> b.flush()
                    }
                }
                is Tok.Text -> if (inBody) b.pushText(tok.text)
            }
        }
        b.flush()
        return Chapter(href, b.blocks, b.anchors)
    }

    // ---------- The book ----------

    private class Manifest(val id: String, val href: String, val media: String, val props: String)

    private fun textOf(toks: List<Tok>, from: Int): Pair<String, Int> {
        val s = StringBuilder()
        var depth = 0
        var i = from
        while (i < toks.size) {
            when (val t = toks[i]) {
                is Tok.Open -> if (!t.selfClose) depth++
                is Tok.Close -> { if (depth == 0) break; depth-- }
                is Tok.Text -> s.append(t.text)
            }
            i++
        }
        return s.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ") to i
    }

    /** The table of contents from an EPUB 3 navigation document. */
    internal fun navToc(base: String, xhtml: String, index: (String) -> Int?): List<TocItem> {
        val toks = tokens(xhtml)
        val out = ArrayList<TocItem>()
        var inToc = false
        var navDepth = 0
        var depth = 0
        var i = 0
        while (i < toks.size) {
            val t = toks[i]
            when {
                t is Tok.Open && t.name == "nav" -> {
                    navDepth++
                    val type = attr(t.attrs, "epub:type") ?: attr(t.attrs, "type")
                    if (type?.contains("toc") == true || attr(t.attrs, "role") == "doc-toc") inToc = true
                }
                t is Tok.Close && t.name == "nav" -> {
                    navDepth--
                    if (navDepth <= 0 && inToc) return out
                }
                inToc && t is Tok.Open && !t.selfClose && t.name == "ol" -> depth++
                inToc && t is Tok.Close && t.name == "ol" -> depth = maxOf(depth - 1, 0)
                inToc && t is Tok.Open && !t.selfClose && t.name == "a" -> {
                    val href = attr(t.attrs, "href") ?: ""
                    val (title, end) = textOf(toks, i + 1)
                    val ch = index(resolve(base, href))
                    if (ch != null) out += TocItem(title, maxOf(depth - 1, 0), ch, if (href.contains('#')) href.substringAfter('#') else null)
                    i = end
                }
            }
            i++
        }
        return out
    }

    /** The table of contents from an EPUB 2 NCX file. */
    internal fun ncxToc(base: String, xml: String, index: (String) -> Int?): List<TocItem> {
        val toks = tokens(xml)
        val out = ArrayList<TocItem>()
        var depth = 0
        var title = ""
        var i = 0
        while (i < toks.size) {
            val t = toks[i]
            when {
                t is Tok.Open && !t.selfClose && t.name == "navpoint" -> { depth++; title = "" }
                t is Tok.Close && t.name == "navpoint" -> depth = maxOf(depth - 1, 0)
                t is Tok.Open && !t.selfClose && t.name == "text" && depth > 0 && title.isEmpty() -> {
                    val (s, end) = textOf(toks, i + 1)
                    title = s
                    i = end
                }
                t is Tok.Open && t.name == "content" && depth > 0 -> {
                    val src = attr(t.attrs, "src") ?: ""
                    val ch = index(resolve(base, src))
                    if (ch != null) out += TocItem(title, depth - 1, ch, if (src.contains('#')) src.substringAfter('#') else null)
                }
            }
            i++
        }
        return out
    }

    private val PICTURE_EXTS = listOf(".png", ".jpg", ".jpeg", ".gif", ".webp", ".bmp")
    private val TEXT_EXTS = listOf(".xhtml", ".html", ".htm", ".xml", ".opf", ".ncx")

    /** Opens a book. Throws [IncompleteBookException] for a cut-off or damaged one, IOException otherwise. */
    fun open(src: RandomSource): Book {
        val zip = try {
            ZipArchive(src)
        } catch (e: DamagedArchiveException) {
            throw IncompleteBookException()
        }
        val pictures = HashMap<String, ArchiveEntry>()
        val files = HashMap<String, ArchiveEntry>()
        for (e in zip.entries) {
            val lower = e.name.lowercase()
            when {
                PICTURE_EXTS.any { lower.endsWith(it) } -> pictures[e.name] = e
                TEXT_EXTS.any { lower.endsWith(it) } -> files[e.name] = e
            }
        }
        fun text(name: String): String? {
            val e = files[name] ?: return null
            return try {
                String(zip.read(e, MAX_FILE), Charsets.UTF_8)
            } catch (_: DamagedArchiveException) {
                throw IncompleteBookException()
            }
        }
        val container = text("META-INF/container.xml") ?: throw IOException("no container")
        val opfPath = tokens(container).firstNotNullOfOrNull { if (it is Tok.Open && it.name == "rootfile") attr(it.attrs, "full-path") else null }
            ?: throw IOException("no package")
        val opf = text(opfPath) ?: throw IOException("no package")
        val toks = tokens(opf)
        val meta = HashMap<String, String>()
        val manifest = ArrayList<Manifest>()
        val spine = ArrayList<String>()
        var ncxId: String? = null
        var i = 0
        while (i < toks.size) {
            val t = toks[i]
            if (t is Tok.Open) {
                when (t.name) {
                    "title", "creator", "language", "publisher", "description" -> if (!t.selfClose) {
                        val (s, end) = textOf(toks, i + 1)
                        if (meta[t.name].isNullOrEmpty()) meta[t.name] = s
                        i = end
                    }
                    "item" -> manifest += Manifest(
                        attr(t.attrs, "id") ?: "",
                        resolve(opfPath, attr(t.attrs, "href") ?: ""),
                        attr(t.attrs, "media-type") ?: "",
                        attr(t.attrs, "properties") ?: "",
                    )
                    "spine" -> ncxId = attr(t.attrs, "toc")
                    "itemref" -> spine += attr(t.attrs, "idref") ?: ""
                }
            }
            i++
        }
        // A description may be HTML itself.
        val description = tokens(meta["description"] ?: "").filterIsInstance<Tok.Text>().joinToString("") { it.text }
        val chapters = ArrayList<Chapter>()
        for (id in spine) {
            val m = manifest.firstOrNull { it.id == id } ?: continue
            if (!m.media.contains("html") && !m.href.endsWith("html") && !m.href.endsWith(".htm")) continue
            val x = text(m.href) ?: continue
            chapters += chapter(m.href, x)
        }
        if (chapters.isEmpty()) throw IOException("no chapters")
        val hrefs = chapters.map { it.href }
        val index: (String) -> Int? = { h -> hrefs.indexOf(h).takeIf { it >= 0 } }
        var toc: List<TocItem> = emptyList()
        manifest.firstOrNull { m -> m.props.split(' ').any { it == "nav" } }?.let { nav ->
            text(nav.href)?.let { toc = navToc(nav.href, it, index) }
        }
        if (toc.isEmpty()) {
            val ncx = ncxId?.let { id -> manifest.firstOrNull { it.id == id } } ?: manifest.firstOrNull { it.media.contains("ncx") }
            if (ncx != null) text(ncx.href)?.let { toc = ncxToc(ncx.href, it, index) }
        }
        return Book(
            title = meta["title"] ?: "",
            author = meta["creator"] ?: "",
            language = meta["language"] ?: "",
            publisher = meta["publisher"] ?: "",
            description = description,
            chapters = chapters,
            toc = toc,
            pictures = pictures,
            archive = zip,
        )
    }
}

