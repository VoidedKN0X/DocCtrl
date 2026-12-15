package com.vknxworks.docctrl.data.doc

/** Where a link or outline item goes. */
sealed class Target {
    /** A page (0-based), with the point to show at the top left, in points from the page's top. */
    data class Page(val page: Int, val top: Float? = null, val left: Float? = null) : Target()
    /** A web page or e-mail address: asked about first. */
    data class Uri(val uri: String) : Target()
    /** Another file: not followed. */
    data class Remote(val file: String) : Target()
    /** Starting a program: never done. */
    data class Launch(val what: String) : Target()
    /** JavaScript: never run. */
    data object Script : Target()
    /** NextPage, PrevPage, FirstPage, LastPage, GoBack, ... */
    data class Action(val name: String) : Target()
    data object None : Target()
}

data class OutlineItem(val title: String, val depth: Int, val target: Target)

/** A note someone left in the document: a comment, highlight, stamp, drawing, ... */
data class Note(val page: Int, val kind: String, val author: String, val text: String, val rect: PageRect)

/** A link on a page as the file has it (PdfRenderer only gives web and page links). */
data class LinkArea(val rect: PageRect, val target: Target)

data class PdfProps(
    val title: String,
    val author: String,
    val subject: String,
    val keywords: String,
    val creator: String,
    val producer: String,
    val created: String,
    val modified: String,
    val version: String,
    val encrypted: Boolean,
    val formFields: Int,
    val signatures: Int,
    val attachments: Int,
    val hasScripts: Boolean,
    /** -1 when everything is allowed. */
    val permissions: Int,
)

/**
 * What PdfRenderer doesn't tell: the outline, page labels, document properties, notes and what each
 * link does. Every lookup is guarded: a damaged part of the file gives an empty answer, never a crash.
 */
class PdfMeta(val file: PdfFile) {
    private class PageNode(val ref: Int, val dict: PObj.Dict, val box: FloatArray, val rotate: Int)

    private val pages: List<PageNode> by lazy { runCatching { walkPages() }.getOrDefault(emptyList()) }
    private val pageIndex: Map<Int, Int> by lazy { pages.withIndex().associate { it.value.ref to it.index } }
    private val root: PObj.Dict? get() = file.dict(file.trailer["Root"])

    val pageCount get() = pages.size

    private fun walkPages(): List<PageNode> {
        val out = ArrayList<PageNode>()
        val seen = HashSet<Int>()
        fun walk(ref: PObj?, box: FloatArray?, rotate: Int, depth: Int) {
            if (depth > 64 || out.size > 200_000) return
            val num = (ref as? PObj.Ref)?.num ?: -1
            if (num >= 0 && !seen.add(num)) return
            val d = file.dict(ref) ?: return
            val myBox = rect(d["CropBox"]) ?: rect(d["MediaBox"]) ?: box
            val myRot = (file.resolve(d["Rotate"]) as? PObj.Num)?.int ?: rotate
            val kids = file.resolve(d["Kids"]) as? PObj.Arr
            val type = (file.resolve(d["Type"]) as? PObj.Name)?.v
            if (kids != null && type != "Page") {
                for (k in kids.items) walk(k, myBox, myRot, depth + 1)
            } else {
                out += PageNode(num, d, myBox ?: floatArrayOf(0f, 0f, 612f, 792f), ((myRot % 360) + 360) % 360)
            }
        }
        walk(root?.get("Pages"), null, 0, 0)
        return out
    }

    private fun num(o: PObj?): Float? = (file.resolve(o) as? PObj.Num)?.v?.toFloat()

    private fun rect(o: PObj?): FloatArray? {
        val a = file.resolve(o) as? PObj.Arr ?: return null
        if (a.items.size < 4) return null
        val v = a.items.take(4).map { num(it) ?: return null }
        return floatArrayOf(minOf(v[0], v[2]), minOf(v[1], v[3]), maxOf(v[0], v[2]), maxOf(v[1], v[3]))
    }

    private fun str(o: PObj?): String = (file.resolve(o) as? PObj.Str)?.let { PdfText.decode(it.bytes) } ?: ""

    /** The size of a page as shown (rotation applied), in points. */
    fun pageSize(i: Int): Pair<Float, Float>? {
        val p = pages.getOrNull(i) ?: return null
        val w = p.box[2] - p.box[0]
        val h = p.box[3] - p.box[1]
        return if (p.rotate == 90 || p.rotate == 270) h to w else w to h
    }

    /** A point in a page's user space as a point from the shown page's top left. */
    private fun toView(p: PageNode, x: Float, y: Float): Pair<Float, Float> {
        val ux = x - p.box[0]
        val uy = y - p.box[1]
        val w = p.box[2] - p.box[0]
        val h = p.box[3] - p.box[1]
        return when (p.rotate) {
            90 -> uy to ux
            180 -> (w - ux) to uy
            270 -> (h - uy) to (w - ux)
            else -> ux to (h - uy)
        }
    }

    private fun viewRect(p: PageNode, r: FloatArray): PageRect {
        val (ax, ay) = toView(p, r[0], r[1])
        val (bx, by) = toView(p, r[2], r[3])
        return PageRect(minOf(ax, bx), minOf(ay, by), maxOf(ax, bx), maxOf(ay, by))
    }

    // ---------- Destinations and actions ----------

    private fun destination(d: PObj?, depth: Int = 0): Target {
        if (depth > 8) return Target.None
        return when (val x = file.resolve(d)) {
            is PObj.Arr -> {
                val first = x.items.firstOrNull()
                val page = when (first) {
                    is PObj.Ref -> pageIndex[first.num]
                    is PObj.Num -> first.int // a page number (remote destinations)
                    else -> null
                } ?: return Target.None
                val node = pages.getOrNull(page)
                val kind = (file.resolve(x.items.getOrNull(1)) as? PObj.Name)?.v
                var top: Float? = null
                var left: Float? = null
                if (node != null) {
                    when (kind) {
                        "XYZ" -> {
                            val l = num(x.items.getOrNull(2))
                            val t = num(x.items.getOrNull(3))
                            if (t != null || l != null) {
                                val (vx, vy) = toView(node, l ?: node.box[0], t ?: node.box[3])
                                if (t != null) top = vy
                                if (l != null) left = vx
                            }
                        }
                        "FitH", "FitBH" -> num(x.items.getOrNull(2))?.let { top = toView(node, node.box[0], it).second }
                        "FitR" -> num(x.items.getOrNull(5))?.let { top = toView(node, node.box[0], it).second }
                    }
                }
                Target.Page(page, top?.coerceAtLeast(0f), left?.coerceAtLeast(0f))
            }
            is PObj.Name -> named(x.v)?.let { destination(it, depth + 1) } ?: Target.None
            is PObj.Str -> named(String(x.bytes, Charsets.ISO_8859_1))?.let { destination(it, depth + 1) } ?: Target.None
            is PObj.Dict -> destination(x["D"], depth + 1)
            else -> Target.None
        }
    }

    /** A named destination: the catalog's Dests dictionary, or the Dests name tree. */
    private fun named(name: String): PObj? {
        val r = root ?: return null
        file.dict(r["Dests"])?.get(name)?.let { return it }
        val tree = file.dict(file.dict(r["Names"])?.get("Dests")) ?: return null
        return nameTreeLookup(tree, name, 0)
    }

    private fun nameTreeLookup(node: PObj.Dict, key: String, depth: Int): PObj? {
        if (depth > 32) return null
        (file.resolve(node["Names"]) as? PObj.Arr)?.items?.let { items ->
            var i = 0
            while (i + 1 < items.size) {
                val k = file.resolve(items[i]) as? PObj.Str
                if (k != null && String(k.bytes, Charsets.ISO_8859_1) == key) return items[i + 1]
                i += 2
            }
        }
        (file.resolve(node["Kids"]) as? PObj.Arr)?.items?.forEach { kid ->
            val kd = file.dict(kid) ?: return@forEach
            val lim = file.resolve(kd["Limits"]) as? PObj.Arr
            if (lim != null && lim.items.size == 2) {
                val lo = (file.resolve(lim.items[0]) as? PObj.Str)?.let { String(it.bytes, Charsets.ISO_8859_1) }
                val hi = (file.resolve(lim.items[1]) as? PObj.Str)?.let { String(it.bytes, Charsets.ISO_8859_1) }
                if (lo != null && hi != null && (key < lo || key > hi)) return@forEach
            }
            nameTreeLookup(kd, key, depth + 1)?.let { return it }
        }
        return null
    }

    private fun nameTreeCount(node: PObj.Dict?, depth: Int = 0): Int {
        if (node == null || depth > 32) return 0
        var n = ((file.resolve(node["Names"]) as? PObj.Arr)?.items?.size ?: 0) / 2
        (file.resolve(node["Kids"]) as? PObj.Arr)?.items?.forEach { n += nameTreeCount(file.dict(it), depth + 1) }
        return n
    }

    private fun action(a: PObj?): Target {
        val d = file.dict(a) ?: return Target.None
        return when ((file.resolve(d["S"]) as? PObj.Name)?.v) {
            "GoTo" -> destination(d["D"])
            "URI" -> (file.resolve(d["URI"]) as? PObj.Str)?.let { Target.Uri(String(it.bytes, Charsets.UTF_8).trim()) } ?: Target.None
            "GoToR", "GoToE" -> Target.Remote(fileSpec(d["F"]))
            "Launch" -> Target.Launch(fileSpec(d["F"]).ifEmpty { str(file.dict(d["Win"])?.get("F")) })
            "JavaScript", "Rendition" -> Target.Script
            "Named" -> Target.Action((file.resolve(d["N"]) as? PObj.Name)?.v ?: "")
            else -> Target.None
        }
    }

    private fun fileSpec(o: PObj?): String = when (val x = file.resolve(o)) {
        is PObj.Str -> PdfText.decode(x.bytes)
        is PObj.Dict -> str(x["UF"]).ifEmpty { str(x["F"]) }
        else -> ""
    }

    // ---------- Outline ----------

    fun outline(): List<OutlineItem> = runCatching {
        val out = ArrayList<OutlineItem>()
        val seen = HashSet<Int>()
        fun walk(first: PObj?, depth: Int) {
            var cur = first
            while (cur != null && depth < 32 && out.size < 20_000) {
                val num = (cur as? PObj.Ref)?.num ?: -1
                if (num >= 0 && !seen.add(num)) return
                val d = file.dict(cur) ?: return
                val title = str(d["Title"])
                val target = if (d["Dest"] != null) destination(d["Dest"]) else action(d["A"])
                out += OutlineItem(title, depth, target)
                d["First"]?.let { walk(it, depth + 1) }
                cur = d["Next"]
            }
        }
        walk(file.dict(root?.get("Outlines"))?.get("First"), 0)
        out
    }.getOrDefault(emptyList())

    // ---------- Page labels ----------

    /** The document's own page labels (i, ii, A-1, ...), or null when it has none. */
    fun pageLabels(count: Int): List<String>? = runCatching {
        val tree = file.dict(root?.get("PageLabels")) ?: return null
        val ranges = ArrayList<Pair<Int, PObj.Dict?>>()
        fun walk(node: PObj.Dict, depth: Int) {
            if (depth > 32) return
            (file.resolve(node["Nums"]) as? PObj.Arr)?.items?.let { items ->
                var i = 0
                while (i + 1 < items.size) {
                    val start = (file.resolve(items[i]) as? PObj.Num)?.int
                    if (start != null) ranges += start to file.dict(items[i + 1])
                    i += 2
                }
            }
            (file.resolve(node["Kids"]) as? PObj.Arr)?.items?.forEach { k -> file.dict(k)?.let { walk(it, depth + 1) } }
        }
        walk(tree, 0)
        if (ranges.isEmpty()) return null
        ranges.sortBy { it.first }
        List(count) { p ->
            val (start, d) = ranges.lastOrNull { it.first <= p } ?: return@List (p + 1).toString()
            val style = (d?.get("S")?.let(file::resolve) as? PObj.Name)?.v
            val prefix = str(d?.get("P"))
            val st = (d?.get("St")?.let(file::resolve) as? PObj.Num)?.int ?: 1
            prefix + PageLabels.format(style, st + p - start)
        }
    }.getOrNull()

    // ---------- Notes and links ----------

    private val NOTE_KINDS = setOf("Text", "FreeText", "Highlight", "Underline", "Squiggly", "StrikeOut", "Stamp", "Ink", "Line", "Square", "Circle", "Polygon", "PolyLine", "Caret", "FileAttachment", "Sound")

    /** The notes on a page. */
    fun notes(page: Int): List<Note> = runCatching {
        val p = pages.getOrNull(page) ?: return emptyList()
        val annots = file.resolve(p.dict["Annots"]) as? PObj.Arr ?: return emptyList()
        annots.items.mapNotNull { a ->
            val d = file.dict(a) ?: return@mapNotNull null
            val kind = (file.resolve(d["Subtype"]) as? PObj.Name)?.v ?: return@mapNotNull null
            if (kind !in NOTE_KINDS) return@mapNotNull null
            val r = rect(d["Rect"]) ?: return@mapNotNull null
            Note(page, kind, str(d["T"]), str(d["Contents"]).ifEmpty { str(d["RC"]).let(::stripTags) }, viewRect(p, r))
        }
    }.getOrDefault(emptyList())

    private fun stripTags(s: String) = s.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()

    /** Every link on a page with what it does (scripts and programs included, so they can be refused). */
    fun links(page: Int): List<LinkArea> = runCatching {
        val p = pages.getOrNull(page) ?: return emptyList()
        val annots = file.resolve(p.dict["Annots"]) as? PObj.Arr ?: return emptyList()
        annots.items.mapNotNull { a ->
            val d = file.dict(a) ?: return@mapNotNull null
            if ((file.resolve(d["Subtype"]) as? PObj.Name)?.v != "Link") return@mapNotNull null
            val r = rect(d["Rect"]) ?: return@mapNotNull null
            val t = if (d["Dest"] != null) destination(d["Dest"]) else action(d["A"])
            LinkArea(viewRect(p, r), t)
        }
    }.getOrDefault(emptyList())

    // ---------- Properties ----------

    fun props(): PdfProps {
        val info = runCatching { file.dict(file.trailer["Info"]) }.getOrNull()
        fun i(k: String) = runCatching { str(info?.get(k)) }.getOrDefault("")
        var fields = 0
        var sigs = 0
        runCatching {
            val seen = HashSet<Int>()
            fun walk(o: PObj?, depth: Int) {
                if (depth > 32 || fields > 100_000) return
                val n = (o as? PObj.Ref)?.num ?: -1
                if (n >= 0 && !seen.add(n)) return
                val d = file.dict(o) ?: return
                val kids = file.resolve(d["Kids"]) as? PObj.Arr
                val ft = (file.resolve(d["FT"]) as? PObj.Name)?.v
                if (kids != null && kids.items.any { file.dict(it)?.get("T") != null }) {
                    kids.items.forEach { walk(it, depth + 1) }
                } else {
                    fields++
                    if (ft == "Sig") sigs++
                }
            }
            (file.resolve(file.dict(root?.get("AcroForm"))?.get("Fields")) as? PObj.Arr)?.items?.forEach { walk(it, 0) }
        }
        val attachments = runCatching { nameTreeCount(file.dict(file.dict(root?.get("Names"))?.get("EmbeddedFiles"))) }.getOrDefault(0)
        val scripts = runCatching {
            val names = file.dict(root?.get("Names"))
            names?.get("JavaScript") != null || file.dict(root?.get("OpenAction"))?.let { (file.resolve(it["S"]) as? PObj.Name)?.v == "JavaScript" } == true ||
                file.dict(root?.get("AA")) != null
        }.getOrDefault(false)
        val ver = (runCatching { file.resolve(root?.get("Version")) }.getOrNull() as? PObj.Name)?.v?.takeIf { it > file.version } ?: file.version
        return PdfProps(
            title = i("Title"), author = i("Author"), subject = i("Subject"), keywords = i("Keywords"),
            creator = i("Creator"), producer = i("Producer"), created = i("CreationDate"), modified = i("ModDate"),
            version = ver, encrypted = file.encrypted, formFields = fields, signatures = sigs,
            attachments = attachments, hasScripts = scripts, permissions = file.permissions,
        )
    }
}

object PageLabels {
    /** A page number in a label style: D (1, 2), R/r (Roman), A/a (A..Z, AA..), none (prefix only). */
    fun format(style: String?, n: Int): String = when (style) {
        "D" -> n.toString()
        "R" -> roman(n)
        "r" -> roman(n).lowercase()
        "A" -> letters(n)
        "a" -> letters(n).lowercase()
        else -> ""
    }

    fun roman(n: Int): String {
        if (n <= 0 || n >= 4000) return n.toString()
        val v = intArrayOf(1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1)
        val s = arrayOf("M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I")
        var x = n
        val sb = StringBuilder()
        for (i in v.indices) while (x >= v[i]) { sb.append(s[i]); x -= v[i] }
        return sb.toString()
    }

    /** A, B, ... Z, AA, BB, ... as the PDF specification counts. */
    fun letters(n: Int): String {
        if (n <= 0) return ""
        val c = 'A' + (n - 1) % 26
        return c.toString().repeat((n - 1) / 26 + 1)
    }
}

/** PDF dates ("D:20240131120000+01'00'"). */
object PdfDate {
    /** Milliseconds since 1970, or null. */
    fun parse(s: String): Long? {
        val m = Regex("^(?:D:)?(\\d{4})(\\d{2})?(\\d{2})?(\\d{2})?(\\d{2})?(\\d{2})?([Zz+\\-])?(\\d{2})?'?(\\d{2})?'?").find(s.trim()) ?: return null
        val g = m.groupValues
        val year = g[1].toInt()
        val mon = g[2].toIntOrNull() ?: 1
        val day = g[3].toIntOrNull() ?: 1
        val hh = g[4].toIntOrNull() ?: 0
        val mm = g[5].toIntOrNull() ?: 0
        val ss = g[6].toIntOrNull() ?: 0
        if (mon !in 1..12 || day !in 1..31 || hh > 23 || mm > 59 || ss > 60) return null
        val sign = when (g[7]) { "+" -> 1; "-" -> -1; else -> 0 }
        val offMin = sign * ((g[8].toIntOrNull() ?: 0) * 60 + (g[9].toIntOrNull() ?: 0))
        return runCatching {
            val ldt = java.time.LocalDateTime.of(year, mon, day, hh, mm, minOf(ss, 59))
            ldt.toEpochSecond(java.time.ZoneOffset.ofTotalSeconds(offMin * 60)) * 1000
        }.getOrNull()
    }
}
