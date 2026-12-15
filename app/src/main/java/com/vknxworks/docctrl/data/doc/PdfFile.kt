package com.vknxworks.docctrl.data.doc

import java.io.IOException
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The password is missing or wrong. */
class PdfPasswordException : IOException("password")

/**
 * A PDF file's objects: the cross-reference tables and streams (with their earlier versions), object
 * streams, and the standard security handler (RC4 40/128, AES-128 and AES-256), so encrypted documents
 * can be read too once their password is known. A file whose cross-references are broken is read by
 * scanning it for objects instead.
 */
class PdfFile(private val src: RandomSource, password: String? = null) {
    private sealed class Loc {
        data class At(val pos: Long) : Loc()
        data class InStream(val stream: Int, val index: Int) : Loc()
    }

    private val xref = HashMap<Int, Loc>()
    val trailer: PObj.Dict
    val version: String
    private val cache = HashMap<Int, PObj>()
    private val objStms = HashMap<Int, List<Pair<Int, PObj>>>()
    private var crypt: Crypt? = null

    /** True when the document is encrypted (it may still open without a password). */
    val encrypted: Boolean
    /** The permission flags of an encrypted document (-1: everything allowed). */
    val permissions: Int

    init {
        val head = String(src.readFully(0, minOf(src.size, 1024L).toInt()), Charsets.ISO_8859_1)
        val h = head.indexOf("%PDF-")
        if (h < 0) throw IOException("not a PDF")
        version = Regex("%PDF-(\\d\\.\\d)").find(head)?.groupValues?.get(1) ?: ""
        var t: PObj.Dict? = runCatching { readXrefChain() }.getOrNull()
        if (t == null || t["Root"] == null) t = scan()
        trailer = t
        val enc = resolve(trailer["Encrypt"]) as? PObj.Dict
        encrypted = enc != null
        permissions = (enc?.let { resolve(it["P"]) } as? PObj.Num)?.v?.toLong()?.toInt() ?: -1
        if (enc != null) {
            // The Encrypt dictionary itself is never encrypted: read it before the key is set.
            crypt = Crypt.open(enc, trailer, password, ::resolve) ?: throw PdfPasswordException()
            cache.clear()
            objStms.clear()
        }
    }

    // ---------- Cross-references ----------

    private fun startxref(): Long {
        val tail = minOf(src.size, 2048L).toInt()
        val t = String(src.readFully(src.size - tail, tail), Charsets.ISO_8859_1)
        val i = t.lastIndexOf("startxref")
        if (i < 0) throw IOException("no startxref")
        return Regex("\\d+").find(t, i + 9)?.value?.toLongOrNull() ?: throw IOException("bad startxref")
    }

    private fun readXrefChain(): PObj.Dict {
        var at = startxref()
        var first: PObj.Dict? = null
        val seen = HashSet<Long>()
        while (at >= 0 && seen.add(at) && seen.size < 1000) {
            val (trailerDict, prev) = readXrefAt(at)
            if (first == null) first = trailerDict
            // A hybrid file's extra cross-reference stream for the same section.
            (trailerDict["XRefStm"] as? PObj.Num)?.let { runCatching { readXrefAt(it.v.toLong()) } }
            at = prev
        }
        return first ?: throw IOException("no trailer")
    }

    /** Reads one section (table or stream); entries already known (from a later update) win. */
    private fun readXrefAt(at: Long): Pair<PObj.Dict, Long> {
        val lx = PdfLexer(src, at)
        lx.skipSpace()
        if (lx.word() == "xref") {
            lx.skipWord("xref")
            while (true) {
                lx.skipSpace()
                val w = lx.word()
                if (w == "trailer") {
                    lx.skipWord(w)
                    val d = lx.obj() as? PObj.Dict ?: throw IOException("bad trailer")
                    return d to ((d["Prev"] as? PObj.Num)?.v?.toLong() ?: -1L)
                }
                val start = w.toIntOrNull() ?: throw IOException("bad xref")
                lx.skipWord(w)
                lx.skipSpace()
                val cw = lx.word()
                val count = cw.toIntOrNull() ?: throw IOException("bad xref")
                lx.skipWord(cw)
                for (k in 0 until count) {
                    lx.skipSpace()
                    val off = lx.word().also { lx.skipWord(it) }
                    lx.skipSpace()
                    lx.word().also { lx.skipWord(it) }
                    lx.skipSpace()
                    val type = lx.word().also { lx.skipWord(it) }
                    val num = start + k
                    if (type == "n" && num !in xref) off.toLongOrNull()?.let { xref[num] = Loc.At(it) }
                    else if (type == "f" && num !in xref) xref[num] = Loc.At(-1)
                }
            }
        }
        // A cross-reference stream: "N 0 obj << /Type /XRef ... >> stream".
        lx.word().also { lx.skipWord(it) }
        lx.skipSpace()
        lx.word().also { lx.skipWord(it) }
        lx.skipSpace()
        if (lx.word() != "obj") throw IOException("bad xref stream")
        lx.skipWord("obj")
        val s = lx.obj() as? PObj.Stream ?: throw IOException("bad xref stream")
        val data = streamData(s, null)
        val d = s.dict
        val w = (d["W"] as? PObj.Arr)?.items?.map { (it as? PObj.Num)?.int ?: 0 } ?: throw IOException("no W")
        if (w.size < 3 || w.any { it < 0 || it > 8 }) throw IOException("bad W")
        val size = (d["Size"] as? PObj.Num)?.int ?: 0
        val index = (d["Index"] as? PObj.Arr)?.items?.map { (it as? PObj.Num)?.int ?: 0 } ?: listOf(0, size)
        val rec = w.sum()
        var p = 0
        var i = 0
        while (i + 1 < index.size) {
            val start = index[i]
            val count = index[i + 1]
            for (k in 0 until count) {
                if (p + rec > data.size) break
                fun field(n: Int, def: Long): Long {
                    if (w[n] == 0) return def
                    var off = p
                    for (m in 0 until n) off += w[m]
                    var v = 0L
                    for (b in 0 until w[n]) v = (v shl 8) or (data[off + b].toLong() and 0xFF)
                    return v
                }
                val type = field(0, 1)
                val f2 = field(1, 0)
                val f3 = field(2, 0)
                val num = start + k
                if (num !in xref) {
                    when (type) {
                        0L -> xref[num] = Loc.At(-1)
                        1L -> xref[num] = Loc.At(f2)
                        2L -> xref[num] = Loc.InStream(f2.toInt(), f3.toInt())
                    }
                }
                p += rec
            }
            i += 2
        }
        return d to ((d["Prev"] as? PObj.Num)?.v?.toLong() ?: -1L)
    }

    /** No usable cross-references: finds "N G obj" all through the file. */
    private fun scan(): PObj.Dict {
        if (src.size > 512L * 1024 * 1024) throw IOException("damaged and too big to scan")
        xref.clear()
        val re = Regex("(\\d{1,10})\\s+(\\d{1,5})\\s+obj\\b")
        var trailerAt = -1L
        val chunk = 1 shl 20
        var at = 0L
        while (at < src.size) {
            val len = minOf(chunk + 64L, src.size - at).toInt()
            val s = String(src.readFully(at, len), Charsets.ISO_8859_1)
            for (m in re.findAll(s)) {
                if (m.range.first >= chunk) break
                val before = if (m.range.first > 0) s[m.range.first - 1] else ' '
                if (before.isDigit()) continue
                xref[m.groupValues[1].toInt()] = Loc.At(at + m.range.first)
            }
            var k = s.indexOf("trailer")
            while (k in 0 until chunk) { trailerAt = at + k; k = s.indexOf("trailer", k + 1) }
            at += chunk
        }
        var t: PObj.Dict? = null
        if (trailerAt >= 0) {
            val lx = PdfLexer(src, trailerAt + 7)
            t = runCatching { lx.obj() as? PObj.Dict }.getOrNull()
        }
        // Objects inside object streams.
        for (num in xref.keys.toList()) {
            val s = runCatching { obj(num) }.getOrNull() as? PObj.Stream ?: continue
            if ((s.dict["Type"] as? PObj.Name)?.v != "ObjStm") continue
            runCatching { objStm(num) }.getOrNull()?.forEachIndexed { i, (n, _) -> if (n !in xref) xref[n] = Loc.InStream(num, i) }
        }
        if (t?.get("Root") == null) {
            val root = xref.keys.sorted().firstOrNull { n -> ((runCatching { obj(n) }.getOrNull() as? PObj.Dict)?.get("Type") as? PObj.Name)?.v == "Catalog" }
                ?: throw IOException("no catalog")
            t = PObj.Dict((t?.map ?: emptyMap()) + ("Root" to PObj.Ref(root, 0)))
        }
        return t
    }

    // ---------- Objects ----------

    /** Follows a reference (and nothing else). */
    fun resolve(o: PObj?): PObj? {
        var x = o
        var hops = 0
        while (x is PObj.Ref && hops++ < 32) x = obj(x.num)
        return x
    }

    fun dict(o: PObj?): PObj.Dict? = when (val r = resolve(o)) {
        is PObj.Dict -> r
        is PObj.Stream -> r.dict
        else -> null
    }

    fun obj(num: Int): PObj? {
        cache[num]?.let { return it }
        val loc = xref[num] ?: return null
        val o: PObj? = when (loc) {
            is Loc.At -> if (loc.pos < 0) null else runCatching { readAt(num, loc.pos) }.getOrNull()
            is Loc.InStream -> runCatching { objStm(loc.stream) }.getOrNull()?.getOrNull(loc.index)?.second
        }
        if (o != null && cache.size < 50_000) cache[num] = o
        return o
    }

    private fun readAt(num: Int, pos: Long): PObj {
        val lx = PdfLexer(src, pos)
        lx.skipSpace()
        val n = lx.word().also { lx.skipWord(it) }
        lx.skipSpace()
        val g = lx.word().also { lx.skipWord(it) }
        lx.skipSpace()
        if (lx.word() != "obj") throw IOException("no obj")
        lx.skipWord("obj")
        val o = lx.obj()
        val gen = g.toIntOrNull() ?: 0
        return decryptObj(o, n.toIntOrNull() ?: num, gen)
    }

    /** The objects in an object stream, in order. Their strings are already decrypted with the stream. */
    private fun objStm(num: Int): List<Pair<Int, PObj>> {
        objStms[num]?.let { return it }
        val s = obj(num) as? PObj.Stream ?: throw IOException("not a stream")
        val data = streamData(s, num to 0)
        val n = (resolve(s.dict["N"]) as? PObj.Num)?.int ?: 0
        val first = (resolve(s.dict["First"]) as? PObj.Num)?.int ?: 0
        val lx = PdfLexer(ByteSource(data), 0)
        val heads = ArrayList<Pair<Int, Int>>()
        for (i in 0 until minOf(n, 100_000)) {
            val a = (lx.obj() as? PObj.Num)?.int ?: break
            val b = (lx.obj() as? PObj.Num)?.int ?: break
            heads += a to b
        }
        val list = heads.map { (objNum, off) ->
            lx.pos = (first + off).toLong()
            objNum to runCatching { lx.obj() }.getOrDefault(PObj.Null)
        }
        objStms[num] = list
        return list
    }

    /** A stream's decoded data. [id] is its object number and generation, for decryption. */
    fun streamData(s: PObj.Stream, id: Pair<Int, Int>?): ByteArray {
        s.data?.let { return it }
        var len = (resolve(s.dict["Length"]) as? PObj.Num)?.v?.toLong() ?: -1L
        if (len < 0 || s.pos + len > src.size) {
            // A wrong length: up to "endstream".
            val max = minOf(src.size - s.pos, 64L * 1024 * 1024).toInt()
            val b = src.readFully(s.pos, max)
            val e = String(b, Charsets.ISO_8859_1).indexOf("endstream")
            len = if (e < 0) max.toLong() else e.toLong()
        }
        if (len > 256L * 1024 * 1024) throw IOException("stream too big")
        var raw = src.readFully(s.pos, len.toInt())
        val type = (s.dict["Type"] as? PObj.Name)?.v
        if (type != "XRef" && id != null) crypt?.let { raw = it.decrypt(raw, id.first, id.second, stream = true) }
        return PdfFilters.decode(s.dict, raw, ::resolve)
    }

    private fun decryptObj(o: PObj, num: Int, gen: Int): PObj {
        val c = crypt ?: return o
        fun walk(x: PObj): PObj = when (x) {
            is PObj.Str -> PObj.Str(c.decrypt(x.bytes, num, gen, stream = false))
            is PObj.Arr -> PObj.Arr(x.items.map(::walk))
            is PObj.Dict -> PObj.Dict(x.map.mapValues { walk(it.value) })
            is PObj.Stream -> PObj.Stream(walk(x.dict) as PObj.Dict, x.pos, x.length)
            else -> x
        }
        return walk(o)
    }

    // ---------- The standard security handler ----------

    private class Crypt(private val key: ByteArray, private val r: Int, private val aes: Boolean, private val aes256: Boolean, private val strings: Boolean) {
        fun decrypt(data: ByteArray, num: Int, gen: Int, stream: Boolean): ByteArray {
            if (!stream && !strings) return data
            val k = if (aes256) key else objectKey(num, gen)
            return try {
                if (aes || aes256) aesDecrypt(k, data) else rc4(k, data)
            } catch (_: Exception) {
                data
            }
        }

        private fun objectKey(num: Int, gen: Int): ByteArray {
            val md = MessageDigest.getInstance("MD5")
            md.update(key)
            md.update(byteArrayOf(num.toByte(), (num shr 8).toByte(), (num shr 16).toByte(), gen.toByte(), (gen shr 8).toByte()))
            if (aes) md.update("sAlT".toByteArray())
            return md.digest().copyOf(minOf(key.size + 5, 16))
        }

        companion object {
            private val PAD = byteArrayOf(
                0x28, 0xBF.toByte(), 0x4E, 0x5E, 0x4E, 0x75, 0x8A.toByte(), 0x41, 0x64, 0x00, 0x4E, 0x56, 0xFF.toByte(), 0xFA.toByte(), 0x01, 0x08,
                0x2E, 0x2E, 0x00, 0xB6.toByte(), 0xD0.toByte(), 0x68, 0x3E, 0x80.toByte(), 0x2F, 0x0C, 0xA9.toByte(), 0xFE.toByte(), 0x64, 0x53, 0x69, 0x7A,
            )

            fun rc4(key: ByteArray, data: ByteArray): ByteArray {
                val s = IntArray(256) { it }
                var j = 0
                for (i in 0 until 256) {
                    j = (j + s[i] + (key[i % key.size].toInt() and 0xFF)) and 0xFF
                    val t = s[i]; s[i] = s[j]; s[j] = t
                }
                val out = ByteArray(data.size)
                var i = 0
                j = 0
                for (n in data.indices) {
                    i = (i + 1) and 0xFF
                    j = (j + s[i]) and 0xFF
                    val t = s[i]; s[i] = s[j]; s[j] = t
                    out[n] = (data[n].toInt() xor s[(s[i] + s[j]) and 0xFF]).toByte()
                }
                return out
            }

            fun aesDecrypt(key: ByteArray, data: ByteArray): ByteArray {
                if (data.size < 32 || data.size % 16 != 0) return data
                val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
                c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(data, 0, 16))
                return c.doFinal(data, 16, data.size - 16)
            }

            private fun bytes(o: PObj?): ByteArray = (o as? PObj.Str)?.bytes ?: ByteArray(0)

            fun open(enc: PObj.Dict, trailer: PObj.Dict, password: String?, resolve: (PObj?) -> PObj?): Crypt? {
                if ((resolve(enc["Filter"]) as? PObj.Name)?.v != "Standard") return null
                val v = (resolve(enc["V"]) as? PObj.Num)?.int ?: 0
                val r = (resolve(enc["R"]) as? PObj.Num)?.int ?: 2
                val o = bytes(resolve(enc["O"]))
                val u = bytes(resolve(enc["U"]))
                val p = (resolve(enc["P"]) as? PObj.Num)?.v?.toLong()?.toInt() ?: -1
                val encMeta = (resolve(enc["EncryptMetadata"]) as? PObj.Bool)?.v ?: true
                val id0 = ((resolve(trailer["ID"]) as? PObj.Arr)?.items?.firstOrNull()?.let(resolve) as? PObj.Str)?.bytes ?: ByteArray(0)
                // Crypt filters (V4 and V5): AESV2, AESV3 or RC4 (V2), and Identity for strings.
                var aes = false
                var strings = true
                if (v >= 4) {
                    val cf = resolve(enc["CF"]) as? PObj.Dict
                    val stmf = (resolve(enc["StmF"]) as? PObj.Name)?.v ?: "Identity"
                    val strf = (resolve(enc["StrF"]) as? PObj.Name)?.v ?: "Identity"
                    strings = strf != "Identity"
                    val method = ((cf?.get(stmf)?.let(resolve) as? PObj.Dict)?.get("CFM")?.let(resolve) as? PObj.Name)?.v
                    aes = method == "AESV2" || method == "AESV3"
                }
                val pw = (password ?: "").toByteArray(Charsets.UTF_8)
                if (r >= 5) {
                    val ue = bytes(resolve(enc["UE"]))
                    val oe = bytes(resolve(enc["OE"]))
                    if (u.size < 48 || o.size < 48) return null
                    val pw127 = pw.copyOf(minOf(pw.size, 127))
                    // The user password, then the owner password.
                    if (hash6(r, pw127, u.copyOfRange(32, 40), ByteArray(0)).contentEquals(u.copyOf(32))) {
                        val ik = hash6(r, pw127, u.copyOfRange(40, 48), ByteArray(0))
                        return Crypt(aes256Unwrap(ik, ue), r, false, true, strings)
                    }
                    if (hash6(r, pw127, o.copyOfRange(32, 40), u.copyOf(48)).contentEquals(o.copyOf(32))) {
                        val ik = hash6(r, pw127, o.copyOfRange(40, 48), u.copyOf(48))
                        return Crypt(aes256Unwrap(ik, oe), r, false, true, strings)
                    }
                    return null
                }
                val n = if (r == 2) 5 else ((resolve(enc["Length"]) as? PObj.Num)?.int ?: 40) / 8
                val len = n.coerceIn(5, 16)
                fun keyFor(user: ByteArray): ByteArray {
                    val md = MessageDigest.getInstance("MD5")
                    md.update(padded(user))
                    md.update(o.copyOf(32))
                    md.update(byteArrayOf(p.toByte(), (p shr 8).toByte(), (p shr 16).toByte(), (p shr 24).toByte()))
                    md.update(id0)
                    if (r >= 4 && !encMeta) md.update(byteArrayOf(-1, -1, -1, -1))
                    var k = md.digest().copyOf(len)
                    if (r >= 3) repeat(50) { k = MessageDigest.getInstance("MD5").digest(k).copyOf(len) }
                    return k
                }
                fun userOk(k: ByteArray): Boolean {
                    if (r == 2) return rc4(k, PAD).contentEquals(u.copyOf(32))
                    val md = MessageDigest.getInstance("MD5")
                    md.update(PAD)
                    md.update(id0)
                    var x = rc4(k, md.digest())
                    for (i in 1..19) x = rc4(ByteArray(k.size) { (k[it].toInt() xor i).toByte() }, x)
                    return u.size >= 16 && x.contentEquals(u.copyOf(16))
                }
                val k = keyFor(pw)
                if (userOk(k)) return Crypt(k, r, aes, false, strings)
                // The owner password gives the user password.
                var ok = MessageDigest.getInstance("MD5").digest(padded(pw))
                if (r >= 3) repeat(50) { ok = MessageDigest.getInstance("MD5").digest(ok) }
                ok = ok.copyOf(len)
                var userPw = o.copyOf(32)
                if (r == 2) userPw = rc4(ok, userPw) else for (i in 19 downTo 0) userPw = rc4(ByteArray(ok.size) { (ok[it].toInt() xor i).toByte() }, userPw)
                val k2 = keyFor(userPw)
                if (userOk(k2)) return Crypt(k2, r, aes, false, strings)
                return null
            }

            private fun padded(pw: ByteArray): ByteArray = (pw.copyOf(minOf(pw.size, 32)) + PAD).copyOf(32)

            private fun aes256Unwrap(k: ByteArray, wrapped: ByteArray): ByteArray {
                val c = Cipher.getInstance("AES/CBC/NoPadding")
                c.init(Cipher.DECRYPT_MODE, SecretKeySpec(k, "AES"), IvParameterSpec(ByteArray(16)))
                return c.doFinal(wrapped.copyOf(32))
            }

            /** Algorithm 2.B (revision 6), or plain SHA-256 (revision 5). */
            private fun hash6(r: Int, pw: ByteArray, salt: ByteArray, udata: ByteArray): ByteArray {
                var k = MessageDigest.getInstance("SHA-256").digest(pw + salt + udata)
                if (r == 5) return k
                var round = 0
                while (true) {
                    val k1one = pw + k + udata
                    val k1 = ByteArray(k1one.size * 64)
                    for (i in 0 until 64) System.arraycopy(k1one, 0, k1, i * k1one.size, k1one.size)
                    val c = Cipher.getInstance("AES/CBC/NoPadding")
                    c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(k.copyOf(16), "AES"), IvParameterSpec(k.copyOfRange(16, 32)))
                    val e = c.doFinal(k1)
                    var sum = 0
                    for (i in 0 until 16) sum += e[i].toInt() and 0xFF
                    k = MessageDigest.getInstance(
                        when (sum % 3) {
                            0 -> "SHA-256"
                            1 -> "SHA-384"
                            else -> "SHA-512"
                        },
                    ).digest(e)
                    round++
                    if (round >= 64 && (e[e.size - 1].toInt() and 0xFF) <= round - 32) break
                }
                return k.copyOf(32)
            }
        }
    }
}
