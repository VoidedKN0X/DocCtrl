package com.vknxworks.docctrl.data.doc

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.Inflater

/**
 * PDF objects and a small, forgiving reader for them. Android's PdfRenderer draws the pages, finds text
 * and fills in forms; this reads what it doesn't offer (the outline, page labels, properties, notes and
 * what links do) straight from the file. It never runs anything and never follows anything outside the file.
 */
sealed class PObj {
    data object Null : PObj()
    data class Bool(val v: Boolean) : PObj()
    data class Num(val v: Double) : PObj() {
        val int get() = v.toInt()
    }
    class Str(val bytes: ByteArray) : PObj() {
        override fun equals(other: Any?) = other is Str && other.bytes.contentEquals(bytes)
        override fun hashCode() = bytes.contentHashCode()
        override fun toString() = "Str(${PdfText.decode(bytes)})"
    }
    data class Name(val v: String) : PObj()
    data class Arr(val items: List<PObj>) : PObj()
    data class Dict(val map: Map<String, PObj>) : PObj() {
        operator fun get(k: String): PObj? = map[k]
    }
    data class Ref(val num: Int, val gen: Int) : PObj()
    /** A stream: its dictionary and where its data is in the file (or the data, for decoded ones). */
    class Stream(val dict: Dict, val pos: Long, val length: Long, val data: ByteArray? = null) : PObj()
}

/** Text strings: UTF-16 with a byte order mark, UTF-8 with one, else PDFDocEncoding. */
object PdfText {
    private val DOC_80 = charArrayOf(
        '•', '†', '‡', '…', '—', '–', 'ƒ', '⁄', '‹', '›', '−', '‰', '„', '“', '”', '‘',
        '’', '‚', '™', 'ﬁ', 'ﬂ', 'Ł', 'Œ', 'Š', 'Ÿ', 'Ž', 'ı', 'ł', 'œ', 'š', 'ž', '�',
    )

    fun decode(b: ByteArray): String {
        if (b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16BE).clean()
        if (b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16LE).clean()
        if (b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte()) return String(b, 3, b.size - 3, Charsets.UTF_8).clean()
        val sb = StringBuilder(b.size)
        for (x in b) {
            val c = x.toInt() and 0xFF
            sb.append(if (c in 0x80..0x9F) DOC_80[c - 0x80] else c.toChar())
        }
        return sb.toString().clean()
    }

    /** Language escape codes and control characters don't belong in a title. */
    private fun String.clean(): String = replace(Regex("\u001B[^\u001B]*\u001B"), "").filter { it >= ' ' || it == '\n' || it == '\t' }.trim()
}

/** Reads PDF syntax from a [RandomSource], through a small window that moves along. */
internal class PdfLexer(private val src: RandomSource, var pos: Long) {
    private var winStart = -1L
    private var win = ByteArray(0)
    private var winLen = 0

    fun peek(): Int {
        if (pos < winStart || pos >= winStart + winLen) {
            if (pos >= src.size || pos < 0) return -1
            winStart = pos
            if (win.isEmpty()) win = ByteArray(8192)
            winLen = maxOf(src.read(pos, win, 0, win.size), 0)
            if (winLen == 0) return -1
        }
        return win[(pos - winStart).toInt()].toInt() and 0xFF
    }

    fun next(): Int = peek().also { if (it >= 0) pos++ }

    fun atEnd() = peek() < 0

    fun skipSpace() {
        while (true) {
            val c = peek()
            when {
                c < 0 -> return
                isWhite(c) -> pos++
                c == '%'.code -> while (true) { val d = peek(); if (d < 0 || d == '\n'.code || d == '\r'.code) break; pos++ }
                else -> return
            }
        }
    }

    /** A bare word (keyword or number) at the current position, without moving. */
    fun word(): String {
        val save = pos
        val sb = StringBuilder()
        while (true) {
            val c = peek()
            if (c < 0 || isWhite(c) || isDelim(c) || sb.length > 64) break
            sb.append(c.toChar())
            pos++
        }
        pos = save
        return sb.toString()
    }

    fun skipWord(w: String) { pos += w.length }

    /** The next object; streams are returned with their data's position. [depth] guards against nesting bombs. */
    fun obj(depth: Int = 0): PObj {
        if (depth > 64) throw IOException("too deep")
        skipSpace()
        val c = peek()
        when {
            c < 0 -> throw IOException("end of data")
            c == '/'.code -> return name()
            c == '('.code -> return literal()
            c == '<'.code -> {
                pos++
                if (peek() == '<'.code) {
                    pos++
                    return dict(depth)
                }
                return hex()
            }
            c == '['.code -> {
                pos++
                val items = ArrayList<PObj>()
                while (true) {
                    skipSpace()
                    val d = peek()
                    if (d < 0) throw IOException("unterminated array")
                    if (d == ']'.code) { pos++; break }
                    items += obj(depth + 1)
                    if (items.size > 1_000_000) throw IOException("array too long")
                }
                return PObj.Arr(items)
            }
            else -> {
                val w = word()
                if (w.isEmpty()) { pos++; return PObj.Null }
                skipWord(w)
                when (w) {
                    "true" -> return PObj.Bool(true)
                    "false" -> return PObj.Bool(false)
                    "null" -> return PObj.Null
                }
                val n = w.toDoubleOrNull() ?: return PObj.Null
                // "12 0 R": a reference.
                if (w.all { it.isDigit() }) {
                    val save = pos
                    skipSpace()
                    val g = word()
                    if (g.isNotEmpty() && g.all { it.isDigit() }) {
                        skipWord(g)
                        skipSpace()
                        if (peek() == 'R'.code) {
                            pos++
                            return PObj.Ref(w.toIntOrNull() ?: -1, g.toIntOrNull() ?: 0)
                        }
                    }
                    pos = save
                }
                return PObj.Num(n)
            }
        }
    }

    private fun dict(depth: Int): PObj {
        val m = LinkedHashMap<String, PObj>()
        while (true) {
            skipSpace()
            val c = peek()
            if (c < 0) throw IOException("unterminated dictionary")
            if (c == '>'.code) {
                pos++
                if (peek() == '>'.code) pos++
                break
            }
            val k = obj(depth + 1)
            if (k !is PObj.Name) continue
            skipSpace()
            if (peek() == '>'.code) break
            m[k.v] = obj(depth + 1)
            if (m.size > 100_000) throw IOException("dictionary too big")
        }
        val d = PObj.Dict(m)
        // A stream follows its dictionary.
        val save = pos
        skipSpace()
        if (word() == "stream") {
            skipWord("stream")
            if (peek() == '\r'.code) pos++
            if (peek() == '\n'.code) pos++
            return PObj.Stream(d, pos, -1)
        }
        pos = save
        return d
    }

    private fun name(): PObj {
        pos++
        val out = ByteArrayOutputStream()
        while (true) {
            val c = peek()
            if (c < 0 || isWhite(c) || isDelim(c)) break
            pos++
            if (c == '#'.code) {
                val h = Character.digit(peek(), 16)
                val l = if (h >= 0) Character.digit(peekAt(pos + 1), 16) else -1
                if (h >= 0 && l >= 0) {
                    pos += 2
                    out.write(h * 16 + l)
                    continue
                }
            }
            out.write(c)
            if (out.size() > 256) break
        }
        return PObj.Name(String(out.toByteArray(), Charsets.UTF_8))
    }

    private fun peekAt(p: Long): Int {
        val save = pos
        pos = p
        val c = peek()
        pos = save
        return c
    }

    private fun literal(): PObj {
        pos++
        val out = ByteArrayOutputStream()
        var depth = 1
        while (true) {
            val c = next()
            if (c < 0) break
            when (c) {
                '('.code -> { depth++; out.write(c) }
                ')'.code -> { depth--; if (depth == 0) break; out.write(c) }
                '\\'.code -> {
                    val e = next()
                    when (e) {
                        'n'.code -> out.write('\n'.code)
                        'r'.code -> out.write('\r'.code)
                        't'.code -> out.write('\t'.code)
                        'b'.code -> out.write(8)
                        'f'.code -> out.write(12)
                        '\r'.code -> if (peek() == '\n'.code) pos++
                        '\n'.code -> {}
                        in '0'.code..'7'.code -> {
                            var v = e - '0'.code
                            for (k in 0 until 2) {
                                val d = peek()
                                if (d in '0'.code..'7'.code) { v = v * 8 + (d - '0'.code); pos++ } else break
                            }
                            out.write(v and 0xFF)
                        }
                        -1 -> {}
                        else -> out.write(e)
                    }
                }
                else -> out.write(c)
            }
            if (out.size() > 16 * 1024 * 1024) throw IOException("string too long")
        }
        return PObj.Str(out.toByteArray())
    }

    private fun hex(): PObj {
        val out = ByteArrayOutputStream()
        var hi = -1
        while (true) {
            val c = next()
            if (c < 0 || c == '>'.code) break
            val d = Character.digit(c, 16)
            if (d < 0) continue
            if (hi < 0) hi = d else { out.write(hi * 16 + d); hi = -1 }
        }
        if (hi >= 0) out.write(hi * 16)
        return PObj.Str(out.toByteArray())
    }

    companion object {
        fun isWhite(c: Int) = c == 0 || c == 9 || c == 10 || c == 12 || c == 13 || c == 32
        fun isDelim(c: Int) = c == '('.code || c == ')'.code || c == '<'.code || c == '>'.code || c == '['.code ||
            c == ']'.code || c == '{'.code || c == '}'.code || c == '/'.code || c == '%'.code
    }
}

/** Stream filters needed for cross-reference and object streams: Flate with PNG/TIFF predictors. */
internal object PdfFilters {
    fun decode(dict: PObj.Dict, raw: ByteArray, resolve: (PObj?) -> PObj?): ByteArray {
        val f = resolve(dict["Filter"])
        val filters = when (f) {
            is PObj.Name -> listOf(f.v)
            is PObj.Arr -> f.items.mapNotNull { (resolve(it) as? PObj.Name)?.v }
            else -> emptyList()
        }
        val parms = when (val p = resolve(dict["DecodeParms"])) {
            is PObj.Dict -> listOf(p)
            is PObj.Arr -> p.items.map { resolve(it) as? PObj.Dict }
            else -> emptyList()
        }
        var data = raw
        filters.forEachIndexed { i, name ->
            data = when (name) {
                "FlateDecode", "Fl" -> predict(inflate(data), parms.getOrNull(i), resolve)
                else -> throw IOException("unsupported filter $name")
            }
        }
        return data
    }

    fun inflate(data: ByteArray): ByteArray {
        val inf = Inflater()
        try {
            inf.setInput(data)
            val out = ByteArrayOutputStream(data.size * 3)
            val buf = ByteArray(16384)
            while (!inf.finished()) {
                val n = try { inf.inflate(buf) } catch (_: java.util.zip.DataFormatException) { break }
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
                out.write(buf, 0, n)
                if (out.size() > 256 * 1024 * 1024) throw IOException("stream too big")
            }
            return out.toByteArray()
        } finally {
            inf.end()
        }
    }

    private fun predict(data: ByteArray, p: PObj.Dict?, resolve: (PObj?) -> PObj?): ByteArray {
        if (p == null) return data
        val predictor = (resolve(p["Predictor"]) as? PObj.Num)?.int ?: 1
        if (predictor < 10) return data
        val colors = (resolve(p["Colors"]) as? PObj.Num)?.int ?: 1
        val bpc = (resolve(p["BitsPerComponent"]) as? PObj.Num)?.int ?: 8
        val columns = (resolve(p["Columns"]) as? PObj.Num)?.int ?: 1
        val bpp = maxOf(1, colors * bpc / 8)
        val rowLen = (colors * bpc * columns + 7) / 8
        if (rowLen <= 0) return data
        val out = ByteArrayOutputStream(data.size)
        var prev = ByteArray(rowLen)
        var i = 0
        while (i + 1 + rowLen <= data.size) {
            val type = data[i].toInt() and 0xFF
            val row = data.copyOfRange(i + 1, i + 1 + rowLen)
            for (x in 0 until rowLen) {
                val a = if (x >= bpp) row[x - bpp].toInt() and 0xFF else 0
                val b = prev[x].toInt() and 0xFF
                val c = if (x >= bpp) prev[x - bpp].toInt() and 0xFF else 0
                val v = row[x].toInt() and 0xFF
                row[x] = when (type) {
                    1 -> v + a
                    2 -> v + b
                    3 -> v + (a + b) / 2
                    4 -> {
                        val pp = a + b - c
                        val pa = kotlin.math.abs(pp - a)
                        val pb = kotlin.math.abs(pp - b)
                        val pc = kotlin.math.abs(pp - c)
                        v + if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c
                    }
                    else -> v
                }.toByte()
            }
            out.write(row)
            prev = row
            i += 1 + rowLen
        }
        return out.toByteArray()
    }
}
