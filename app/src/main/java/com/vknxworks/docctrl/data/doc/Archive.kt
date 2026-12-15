package com.vknxworks.docctrl.data.doc

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.zip.CRC32
import java.util.zip.Inflater

/** Bytes that can be read at any position: an open file, or memory in tests. */
interface RandomSource {
    val size: Long
    /** Reads up to [len] bytes at [pos] into [buf]; fewer only at the end. */
    fun read(pos: Long, buf: ByteArray, off: Int = 0, len: Int = buf.size - off): Int

    fun readFully(pos: Long, len: Int): ByteArray {
        val b = ByteArray(len)
        var done = 0
        while (done < len) {
            val n = read(pos + done, b, done, len - done)
            if (n <= 0) throw IOException("unexpected end")
            done += n
        }
        return b
    }
}

class ByteSource(private val bytes: ByteArray) : RandomSource {
    override val size: Long get() = bytes.size.toLong()
    override fun read(pos: Long, buf: ByteArray, off: Int, len: Int): Int {
        if (pos >= bytes.size) return -1
        val n = minOf(len.toLong(), bytes.size - pos).toInt()
        System.arraycopy(bytes, pos.toInt(), buf, off, n)
        return n
    }
}

/** A file through its channel (from a ParcelFileDescriptor); positional reads, safe from any thread. */
class ChannelSource(private val ch: FileChannel) : RandomSource {
    override val size: Long = ch.size()
    override fun read(pos: Long, buf: ByteArray, off: Int, len: Int): Int = ch.read(ByteBuffer.wrap(buf, off, len), pos)
}

/** The archive is cut off or damaged part-way (a download that stopped). */
class DamagedArchiveException(msg: String) : IOException(msg)

/** A file inside an archive. */
data class ArchiveEntry(val name: String, val size: Long, internal val offset: Long, internal val method: Int, internal val compressed: Long, internal val crc: Long)

interface Archive {
    /** Regular files, in stored order. */
    val entries: List<ArchiveEntry>
    /** One file, at most [max] bytes; throws [DamagedArchiveException] if it can't be read whole. */
    fun read(e: ArchiveEntry, max: Long = MAX_ENTRY): ByteArray

    fun find(name: String): ArchiveEntry? = entries.firstOrNull { it.name == name }

    /** The first [n] bytes of a file (fewer if it's smaller), without reading all of it. */
    fun readHead(e: ArchiveEntry, n: Int): ByteArray

    companion object {
        const val MAX_ENTRY = 64L * 1024 * 1024

        /** A zip or tar archive. */
        fun open(src: RandomSource): Archive {
            val head = src.readFully(0, minOf(src.size, 512L).toInt())
            if (head.size >= 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()) return ZipArchive(src)
            if (head.size >= 262 && String(head, 257, 5, Charsets.ISO_8859_1) == "ustar") return TarArchive(src)
            // Old tar files have no "ustar" mark: a tar header's checksum still says so.
            if (head.size == 512 && TarArchive.checksumOk(head)) return TarArchive(src)
            throw IOException("not an archive")
        }
    }
}

/** A zip archive read through its central directory (stored and deflated files, zip64). */
class ZipArchive(private val src: RandomSource) : Archive {
    override val entries: List<ArchiveEntry>

    init {
        val tail = minOf(src.size, 65_557L).toInt()
        val t = src.readFully(src.size - tail, tail)
        var eocd = -1
        for (i in t.size - 22 downTo 0) {
            if (u32(t, i) == 0x06054b50L) { eocd = i; break }
        }
        if (eocd < 0) {
            // A zip with local file headers but no directory at the end: cut off.
            if (src.size >= 4 && u32(src.readFully(0, 4), 0) == 0x04034b50L) throw DamagedArchiveException("no central directory")
            throw IOException("not a zip archive")
        }
        var count = u16(t, eocd + 10).toLong()
        var cdSize = u32(t, eocd + 12)
        var cdOffset = u32(t, eocd + 16)
        // Zip64: the end record's locator sits right before it.
        val loc = eocd - 20
        if (loc >= 0 && u32(t, loc) == 0x07064b50L) {
            val z64 = u64(t, loc + 8)
            if (z64 >= 0 && z64 + 56 <= src.size) {
                val z = src.readFully(z64, 56)
                if (u32(z, 0) == 0x06064b50L) {
                    count = u64(z, 32)
                    cdSize = u64(z, 40)
                    cdOffset = u64(z, 48)
                }
            }
        }
        if (cdOffset < 0 || cdSize < 0 || cdOffset + cdSize > src.size || count > 200_000 || cdSize > 64L * 1024 * 1024) {
            throw DamagedArchiveException("bad central directory")
        }
        val cd = src.readFully(cdOffset, cdSize.toInt())
        val list = ArrayList<ArchiveEntry>()
        var p = 0
        while (p + 46 <= cd.size && u32(cd, p) == 0x02014b50L) {
            val flags = u16(cd, p + 8)
            val method = u16(cd, p + 10)
            val crc = u32(cd, p + 16)
            var comp = u32(cd, p + 20)
            var size = u32(cd, p + 24)
            val nl = u16(cd, p + 28)
            val xl = u16(cd, p + 30)
            val cl = u16(cd, p + 32)
            var off = u32(cd, p + 42)
            if (p + 46 + nl + xl > cd.size) throw DamagedArchiveException("bad entry")
            val nameBytes = cd.copyOfRange(p + 46, p + 46 + nl)
            val name = if (flags and 0x800 != 0) String(nameBytes, Charsets.UTF_8) else decodeName(nameBytes)
            // Zip64 extra field: the real sizes and offset when the 32-bit ones are full.
            var x = p + 46 + nl
            val xe = x + xl
            while (x + 4 <= xe) {
                val id = u16(cd, x)
                val len = u16(cd, x + 2)
                if (id == 1) {
                    var q = x + 4
                    if (size == 0xFFFFFFFFL && q + 8 <= x + 4 + len) { size = u64(cd, q); q += 8 }
                    if (comp == 0xFFFFFFFFL && q + 8 <= x + 4 + len) { comp = u64(cd, q); q += 8 }
                    if (off == 0xFFFFFFFFL && q + 8 <= x + 4 + len) { off = u64(cd, q) }
                }
                x += 4 + len
            }
            if (!name.endsWith("/")) list += ArchiveEntry(name, size, off, method, comp, crc)
            p += 46 + nl + xl + cl
        }
        if (list.size.toLong() < count && list.isEmpty()) throw DamagedArchiveException("empty directory")
        entries = list
    }

    override fun read(e: ArchiveEntry, max: Long): ByteArray {
        if (e.size > max || e.compressed > max * 2) throw IOException("too big")
        if (e.offset < 0 || e.offset + 30 > src.size) throw DamagedArchiveException("bad offset")
        val lh = src.readFully(e.offset, 30)
        if (u32(lh, 0) != 0x04034b50L) throw DamagedArchiveException("bad local header")
        val start = e.offset + 30 + u16(lh, 26) + u16(lh, 28)
        if (start + e.compressed > src.size) throw DamagedArchiveException("cut off")
        val data = src.readFully(start, e.compressed.toInt())
        val out = when (e.method) {
            0 -> data
            8 -> inflate(data, e.size.toInt())
            else -> throw IOException("unsupported compression")
        }
        val crc = CRC32().apply { update(out) }.value
        if (out.size.toLong() != e.size || crc != e.crc) throw DamagedArchiveException("checksum")
        return out
    }

    override fun readHead(e: ArchiveEntry, n: Int): ByteArray {
        if (e.offset < 0 || e.offset + 30 > src.size) throw DamagedArchiveException("bad offset")
        val lh = src.readFully(e.offset, 30)
        if (u32(lh, 0) != 0x04034b50L) throw DamagedArchiveException("bad local header")
        val start = e.offset + 30 + u16(lh, 26) + u16(lh, 28)
        val avail = minOf(e.compressed, src.size - start).coerceAtLeast(0)
        return when (e.method) {
            0 -> src.readFully(start, minOf(avail, n.toLong()).toInt())
            8 -> {
                val data = src.readFully(start, minOf(avail, n.toLong() * 2 + 1024).toInt())
                val inf = Inflater(true)
                try {
                    inf.setInput(data)
                    val out = ByteArray(minOf(n.toLong(), e.size).toInt())
                    var k = 0
                    while (k < out.size) {
                        val r = try { inf.inflate(out, k, out.size - k) } catch (_: java.util.zip.DataFormatException) { 0 }
                        if (r == 0) break
                        k += r
                    }
                    out.copyOf(k)
                } finally {
                    inf.end()
                }
            }
            else -> throw IOException("unsupported compression")
        }
    }

    private fun inflate(data: ByteArray, size: Int): ByteArray {
        val inf = Inflater(true)
        try {
            inf.setInput(data)
            val out = ByteArray(size)
            var n = 0
            while (n < size) {
                val r = inf.inflate(out, n, size - n)
                if (r == 0) {
                    if (inf.finished() || inf.needsInput() || inf.needsDictionary()) break
                }
                n += r
            }
            if (n != size) throw DamagedArchiveException("short")
            return out
        } catch (e: java.util.zip.DataFormatException) {
            throw DamagedArchiveException("inflate")
        } finally {
            inf.end()
        }
    }

    private companion object {
        fun u16(b: ByteArray, i: Int) = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)
        fun u32(b: ByteArray, i: Int) = (u16(b, i).toLong()) or (u16(b, i + 2).toLong() shl 16)
        fun u64(b: ByteArray, i: Int) = u32(b, i) or (u32(b, i + 4) shl 32)

        /** Names without the UTF-8 flag: UTF-8 when they are valid UTF-8 (most tools), else code page 437's ASCII. */
        fun decodeName(b: ByteArray): String {
            val dec = Charsets.UTF_8.newDecoder()
            return try {
                dec.decode(ByteBuffer.wrap(b)).toString()
            } catch (_: java.nio.charset.CharacterCodingException) {
                String(b, Charsets.ISO_8859_1)
            }
        }
    }
}

/** A tar archive (CBT comics): 512-byte headers, ustar long names. */
class TarArchive(private val src: RandomSource) : Archive {
    override val entries: List<ArchiveEntry>

    init {
        val list = ArrayList<ArchiveEntry>()
        var pos = 0L
        var longName: String? = null
        while (pos + 512 <= src.size) {
            val h = src.readFully(pos, 512)
            if (h.all { it == 0.toByte() }) break
            if (!checksumOk(h)) throw DamagedArchiveException("bad header")
            val size = octal(h, 124, 12)
            if (size < 0) throw DamagedArchiveException("bad size")
            val type = h[156].toInt().toChar()
            var name = longName ?: run {
                val n = cstr(h, 0, 100)
                val prefix = if (String(h, 257, 5, Charsets.ISO_8859_1) == "ustar") cstr(h, 345, 155) else ""
                if (prefix.isNotEmpty()) "$prefix/$n" else n
            }
            longName = null
            val data = pos + 512
            if (data + size > src.size) throw DamagedArchiveException("cut off")
            when (type) {
                'L' -> longName = String(src.readFully(data, minOf(size, 4096L).toInt()), Charsets.UTF_8).trimEnd('\u0000')
                '0', '\u0000', '7' -> {
                    name = name.removePrefix("./")
                    if (!name.endsWith("/")) list += ArchiveEntry(name, size, data, -1, size, 0)
                }
            }
            pos = data + (size + 511) / 512 * 512
            if (list.size > 200_000) break
        }
        entries = list
    }

    override fun read(e: ArchiveEntry, max: Long): ByteArray {
        if (e.size > max) throw IOException("too big")
        return src.readFully(e.offset, e.size.toInt())
    }

    override fun readHead(e: ArchiveEntry, n: Int): ByteArray = src.readFully(e.offset, minOf(e.size, n.toLong()).toInt())

    companion object {
        private fun cstr(h: ByteArray, at: Int, len: Int): String {
            var end = at
            while (end < at + len && h[end] != 0.toByte()) end++
            return String(h, at, end - at, Charsets.UTF_8)
        }

        private fun octal(h: ByteArray, at: Int, len: Int): Long {
            // GNU base-256 for big files.
            if (h[at].toInt() and 0x80 != 0) {
                var v = 0L
                for (i in at + 1 until at + len) v = (v shl 8) or (h[i].toLong() and 0xFF)
                return v
            }
            val s = cstr(h, at, len).trim()
            if (s.isEmpty()) return 0
            return s.toLongOrNull(8) ?: -1
        }

        fun checksumOk(h: ByteArray): Boolean {
            if (h.size < 512) return false
            val want = octal(h, 148, 8)
            var sum = 0L
            for (i in 0 until 512) sum += if (i in 148 until 156) 32 else (h[i].toLong() and 0xFF)
            return want == sum
        }
    }
}
