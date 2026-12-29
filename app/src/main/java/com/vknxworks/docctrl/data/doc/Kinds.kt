package com.vknxworks.docctrl.data.doc

/** What a file is: a PDF, an EPUB book, a comic book archive or a single picture. */
enum class Kind(val key: String) {
    PDF("pdf"),
    EPUB("epub"),
    COMIC("comic"),
    IMAGE("image"),
    ;

    companion object {
        fun fromKey(k: String?): Kind = entries.firstOrNull { it.key == k } ?: PDF
    }
}

/** A rectangle on a page, in points from the page's top left corner (before DocCtrl's own rotation). */
data class PageRect(val x1: Float, val y1: Float, val x2: Float, val y2: Float) {
    val left get() = minOf(x1, x2)
    val right get() = maxOf(x1, x2)
    val top get() = minOf(y1, y2)
    val bottom get() = maxOf(y1, y2)

    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom

    /** The distance from a point to the rectangle (0 inside). */
    fun distance(x: Float, y: Float): Float {
        val dx = maxOf(left - x, 0f, x - right)
        val dy = maxOf(top - y, 0f, y - bottom)
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    fun grow(by: Float) = PageRect(left - by, top - by, right + by, bottom + by)
}

object Kinds {
    val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic", "heif", "avif")
    /** Comic book archives DocCtrl can read: zip (CBZ) and tar (CBT). */
    val COMIC_EXTS = setOf("cbz", "cbt")
    /** Comic book archives that exist but need a RAR or 7-Zip reader, which DocCtrl doesn't have. */
    val UNSUPPORTED_COMIC_EXTS = setOf("cbr", "cb7")

    /** MIME types the system file picker offers. */
    val PICK_TYPES = arrayOf(
        "application/pdf",
        "application/epub+zip",
        "application/vnd.comicbook+zip",
        "application/x-cbz",
        "application/x-cbt",
        "application/vnd.comicbook-tar",
        "application/zip",
        "application/x-tar",
        // Android has no type of its own for .cbt and gives it this one: without it the file is grey there. Anything else is named after it was picked.
        "application/octet-stream",
        "image/*",
    )

    fun ext(name: String): String = name.substringAfterLast('.', "").lowercase()

    /** What a file is, from its name, else its MIME type, else its first bytes. */
    fun kindFor(name: String, mime: String? = null, head: ByteArray? = null): Kind? {
        when (val e = ext(name)) {
            "pdf" -> return Kind.PDF
            "epub" -> return Kind.EPUB
            in COMIC_EXTS -> return Kind.COMIC
            in IMAGE_EXTS -> return Kind.IMAGE
            else -> if (e in UNSUPPORTED_COMIC_EXTS) return null
        }
        when {
            mime == "application/pdf" -> return Kind.PDF
            mime == "application/epub+zip" -> return Kind.EPUB
            mime != null && (mime.contains("comicbook") || mime == "application/x-cbz" || mime == "application/x-cbt") -> return Kind.COMIC
        }
        val h = head ?: return if (mime?.startsWith("image/") == true) Kind.IMAGE else null
        if (indexOf(h, "%PDF-".toByteArray(), 1024) >= 0) return Kind.PDF
        if (h.size >= 4 && h[0] == 'P'.code.toByte() && h[1] == 'K'.code.toByte() && h[2] == 3.toByte() && h[3] == 4.toByte()) {
            return if (indexOf(h, "application/epub+zip".toByteArray(), h.size) >= 0) Kind.EPUB else Kind.COMIC
        }
        if (h.size >= 263 && String(h, 257, 5, Charsets.ISO_8859_1) == "ustar") return Kind.COMIC
        if (ImageSize.of(h) != null) return Kind.IMAGE
        if (mime?.startsWith("image/") == true) return Kind.IMAGE
        return null
    }

    /** Files the library lists. */
    fun listed(name: String): Kind? = when (ext(name)) {
        "pdf" -> Kind.PDF
        "epub" -> Kind.EPUB
        in COMIC_EXTS -> Kind.COMIC
        else -> null
    }

    private fun indexOf(h: ByteArray, needle: ByteArray, limit: Int): Int {
        val end = minOf(h.size, limit) - needle.size
        outer@ for (i in 0..end) {
            for (j in needle.indices) if (h[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }

    /** Sorts names the way people count: "page 2" before "page 10". */
    val naturalOrder: Comparator<String> = Comparator { a, b -> naturalCompare(a, b) }

    fun naturalCompare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (true) {
            if (i >= a.length && j >= b.length) return 0
            if (i >= a.length) return -1
            if (j >= b.length) return 1
            val c = a[i]
            val d = b[j]
            if (c in '0'..'9' && d in '0'..'9') {
                val si = i
                while (i < a.length && a[i] in '0'..'9') i++
                val sj = j
                while (j < b.length && b[j] in '0'..'9') j++
                val na = a.substring(si, i).trimStart('0')
                val nb = b.substring(sj, j).trimStart('0')
                val o = if (na.length != nb.length) na.length.compareTo(nb.length) else na.compareTo(nb)
                if (o != 0) return o
            } else {
                val o = c.lowercaseChar().compareTo(d.lowercaseChar())
                if (o != 0) return o
                i++
                j++
            }
        }
    }
}

/** A picture's size from its first bytes: PNG, JPEG, GIF, WebP and BMP. */
object ImageSize {
    private fun be16(b: ByteArray, i: Int) = if (i + 1 < b.size) ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF) else -1
    private fun le16(b: ByteArray, i: Int) = if (i + 1 < b.size) (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8) else -1
    private fun le24(b: ByteArray, i: Int) = if (i + 2 < b.size) le16(b, i) or ((b[i + 2].toInt() and 0xFF) shl 16) else -1
    private fun be32(b: ByteArray, i: Int) = if (i + 3 < b.size) (be16(b, i) shl 16) or be16(b, i + 2) else -1
    private fun le32(b: ByteArray, i: Int) = if (i + 3 < b.size) le16(b, i) or (le16(b, i + 2) shl 16) else -1
    private fun starts(b: ByteArray, s: String, at: Int = 0) = b.size >= at + s.length && s.indices.all { b[at + it] == s[it].code.toByte() }

    fun of(b: ByteArray): Pair<Int, Int>? {
        val r: Pair<Int, Int>? = when {
            b.size >= 24 && (b[0].toInt() and 0xFF) == 0x89 && starts(b, "PNG", 1) -> be32(b, 16) to be32(b, 20)
            starts(b, "GIF8") -> le16(b, 6) to le16(b, 8)
            starts(b, "BM") && b.size >= 26 -> le32(b, 18) to kotlin.math.abs(le32(b, 22))
            starts(b, "RIFF") && starts(b, "WEBP", 8) -> when {
                starts(b, "VP8 ", 12) -> (le16(b, 26) and 0x3FFF) to (le16(b, 28) and 0x3FFF)
                starts(b, "VP8L", 12) && b.size >= 25 -> {
                    val v = le32(b, 21)
                    ((v and 0x3FFF) + 1) to (((v shr 14) and 0x3FFF) + 1)
                }
                starts(b, "VP8X", 12) -> (le24(b, 24) + 1) to (le24(b, 27) + 1)
                else -> null
            }
            b.size >= 4 && (b[0].toInt() and 0xFF) == 0xFF && (b[1].toInt() and 0xFF) == 0xD8 -> jpeg(b)
            else -> null
        }
        return r?.takeIf { it.first > 0 && it.second > 0 }
    }

    private fun jpeg(b: ByteArray): Pair<Int, Int>? {
        var i = 2
        while (i + 9 < b.size) {
            if ((b[i].toInt() and 0xFF) != 0xFF) return null
            val m = b[i + 1].toInt() and 0xFF
            if (m == 0xD8 || m == 0x01 || m in 0xD0..0xD7) { i += 2; continue }
            if (m == 0xFF) { i++; continue }
            val len = be16(b, i + 2)
            if (len < 2) return null
            if (m in 0xC0..0xCF && m != 0xC4 && m != 0xC8 && m != 0xCC) return be16(b, i + 7) to be16(b, i + 5)
            i += 2 + len
        }
        return null
    }
}
