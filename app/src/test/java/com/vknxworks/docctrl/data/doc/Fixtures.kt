package com.vknxworks.docctrl.data.doc

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Synthetic test files: the documents in src/test/resources/docs (made by DocCtrl-Linux's make-test-docs.py) and zips built here. */
object Fixtures {
    fun bytes(name: String): ByteArray = Fixtures::class.java.getResourceAsStream("/docs/$name")!!.use { it.readBytes() }

    /** A zip with [files], [stored] ones uncompressed. */
    fun zip(files: List<Pair<String, ByteArray>>, stored: Set<String> = emptySet()): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, data) in files) {
                val e = ZipEntry(name)
                if (name in stored) {
                    e.method = ZipEntry.STORED
                    e.size = data.size.toLong()
                    e.compressedSize = data.size.toLong()
                    e.crc = CRC32().apply { update(data) }.value
                }
                z.putNextEntry(e)
                z.write(data)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** A tar archive (ustar) with [files]. */
    fun tar(files: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        for ((name, data) in files) {
            val h = ByteArray(512)
            name.toByteArray().copyInto(h, 0)
            "0000644".toByteArray().copyInto(h, 100)
            "%011o".format(data.size).toByteArray().copyInto(h, 124)
            "%011o".format(0).toByteArray().copyInto(h, 136)
            h[156] = '0'.code.toByte()
            "ustar".toByteArray().copyInto(h, 257)
            "00".toByteArray().copyInto(h, 263)
            for (i in 148 until 156) h[i] = ' '.code.toByte()
            val sum = h.sumOf { it.toInt() and 0xFF }
            "%06o".format(sum).toByteArray().copyInto(h, 148)
            h[154] = 0
            out.write(h)
            out.write(data)
            out.write(ByteArray((512 - data.size % 512) % 512))
        }
        out.write(ByteArray(1024))
        return out.toByteArray()
    }

    /** A 2x3 PNG's first bytes, enough for its size. */
    val pngHead: ByteArray = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 0, 0, 0, 13, 'I'.code.toByte(), 'H'.code.toByte(), 'D'.code.toByte(), 'R'.code.toByte(), 0, 0, 0, 2, 0, 0, 0, 3, 8, 6, 0, 0, 0)
}
