@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package java.util.zip

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.zlib.Z_BUF_ERROR
import platform.zlib.Z_DEFAULT_COMPRESSION
import platform.zlib.Z_DEFAULT_STRATEGY
import platform.zlib.Z_DEFLATED
import platform.zlib.Z_FINISH
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.deflate
import platform.zlib.deflateEnd
import platform.zlib.deflateInit2
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2
import platform.zlib.z_stream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

private const val GZIP = 31
private const val RAW = -15

/** Packs or unpacks all of [b] with the iPhone's own zlib. */
private fun zlib(b: ByteArray, bits: Int, pack: Boolean, most: Long = Long.MAX_VALUE): ByteArray = memScoped {
    val z = alloc<z_stream>()
    // zeroed memory is what zlib asks for before the start
    val started = if (pack) deflateInit2(z.ptr, Z_DEFAULT_COMPRESSION, Z_DEFLATED, bits, 8, Z_DEFAULT_STRATEGY) else inflateInit2(z.ptr, bits)
    if (started != Z_OK) throw IOException("zlib: $started")
    val out = ByteArrayOutputStream()
    var total = 0L
    try {
        val buf = ByteArray(64 * 1024)
        (if (b.isEmpty()) ByteArray(1) else b).usePinned { src ->
            buf.usePinned { dst ->
                z.next_in = src.addressOf(0).reinterpret(); z.avail_in = b.size.convert()
                while (true) {
                    z.next_out = dst.addressOf(0).reinterpret(); z.avail_out = buf.size.convert()
                    val r = if (pack) deflate(z.ptr, Z_FINISH) else inflate(z.ptr, Z_NO_FLUSH)
                    val n = buf.size - z.avail_out.toInt()
                    out.write(buf, 0, n); total += n
                    if (r == Z_STREAM_END) break
                    if (total > most) throw IOException("too large")
                    if (r != Z_OK && !(pack && r == Z_BUF_ERROR) || n == 0 && z.avail_in == 0u) throw IOException("damaged data")
                }
            }
        }
    } finally { if (pack) deflateEnd(z.ptr) else inflateEnd(z.ptr) }
    out.toByteArray()
}

class GZIPOutputStream(private val to: OutputStream) : OutputStream() {
    private val all = ByteArrayOutputStream()
    override fun write(b: ByteArray, from: Int, n: Int) = all.write(b, from, n)
    override fun close() = to.write(zlib(all.toByteArray(), GZIP, pack = true))
}

class GZIPInputStream(from: InputStream) : InputStream() {
    private val all = java.io.ByteArrayInputStream(zlib(from.readBytes(), GZIP, pack = false))
    override fun read(b: ByteArray) = all.read(b)
}

class ZipEntry(val name: String) {
    val isDirectory get() = name.endsWith("/")
    internal var method = 8
    internal var start = 0
    internal var packed = 0
    internal var size = 0L
    internal var crc = 0u
}

private fun crcOf(b: ByteArray): UInt = if (b.isEmpty()) 0u else b.usePinned { platform.zlib.crc32(0u, it.addressOf(0).reinterpret(), b.size.convert()).toUInt() }

class ZipOutputStream(private val to: OutputStream) : OutputStream() {
    private class Done(val e: ZipEntry, val at: Int)
    private val done = mutableListOf<Done>()
    private var entry: ZipEntry? = null
    private var data = ByteArrayOutputStream()
    private var at = 0

    private fun put(vararg parts: Pair<Long, Int>) { for ((v, n) in parts) out(ByteArray(n) { (v shr (8 * it)).toByte() }) }
    private fun out(b: ByteArray) { to.write(b); at += b.size }

    fun putNextEntry(e: ZipEntry) { if (entry != null) closeEntry(); entry = e; data = ByteArrayOutputStream() }
    override fun write(b: ByteArray, from: Int, n: Int) = data.write(b, from, n)
    fun closeEntry() {
        val e = entry ?: return
        val raw = data.toByteArray(); val packed = zlib(raw, RAW, pack = true); val name = e.name.encodeToByteArray()
        e.crc = crcOf(raw); e.size = raw.size.toLong(); e.packed = packed.size
        done += Done(e, at)
        put(0x04034b50L to 4, 20L to 2, UTF8 to 2, 8L to 2, 0L to 2, DATE to 2, e.crc.toLong() to 4, e.packed.toLong() to 4, e.size to 4, name.size.toLong() to 2, 0L to 2)
        out(name); out(packed)
        entry = null
    }
    override fun close() {
        closeEntry()
        val from = at
        for (d in done) {
            val name = d.e.name.encodeToByteArray()
            put(0x02014b50L to 4, 20L to 2, 20L to 2, UTF8 to 2, 8L to 2, 0L to 2, DATE to 2, d.e.crc.toLong() to 4, d.e.packed.toLong() to 4, d.e.size to 4, name.size.toLong() to 2, 0L to 2, 0L to 2, 0L to 2, 0L to 2, 0L to 4, d.at.toLong() to 4)
            out(name)
        }
        val size = at - from
        put(0x06054b50L to 4, 0L to 2, 0L to 2, done.size.toLong() to 2, done.size.toLong() to 2, size.toLong() to 4, from.toLong() to 4, 0L to 2)
        to.close()
    }
    private companion object {
        const val UTF8 = 0x0800L
        /** 1 January 1980, the first day a zip file knows. */
        const val DATE = 0x21L
    }
}

/** Reads a zip file by the list at its end. A file that is not a zip has no entries. */
class ZipInputStream(from: InputStream) : InputStream() {
    private val b = from.readBytes()
    private val entries = list().iterator()
    private var open: InputStream? = null

    private fun n(at: Int, bytes: Int): Long { if (at < 0 || at + bytes > b.size) throw IOException("damaged zip file"); var v = 0L; for (i in 0 until bytes) v = v or ((b[at + i].toLong() and 0xff) shl (8 * i)); return v }

    private fun list(): List<ZipEntry> {
        val end = (b.size - 22 downTo maxOf(0, b.size - 22 - 65_535)).firstOrNull { n(it, 4) == 0x06054b50L } ?: return emptyList()
        var at = n(end + 16, 4).toInt()
        return List(n(end + 10, 2).toInt()) {
            if (n(at, 4) != 0x02014b50L) throw IOException("damaged zip file")
            val name = n(at + 28, 2).toInt()
            val e = ZipEntry(b.copyOfRange(at + 46, minOf(b.size, at + 46 + name)).decodeToString())
            e.method = n(at + 10, 2).toInt(); e.crc = n(at + 16, 4).toUInt(); e.packed = n(at + 20, 4).toInt(); e.size = n(at + 24, 4)
            val head = n(at + 42, 4).toInt()
            e.start = head + 30 + n(head + 26, 2).toInt() + n(head + 28, 2).toInt()
            at += 46 + name + n(at + 30, 2).toInt() + n(at + 32, 2).toInt()
            e
        }
    }

    val nextEntry: ZipEntry? get() { open = null; return if (entries.hasNext()) entries.next().also { now = it } else null }
    private var now: ZipEntry? = null

    override fun read(b: ByteArray): Int {
        val s = open ?: java.io.ByteArrayInputStream(content(now ?: return -1)).also { open = it }
        return s.read(b)
    }
    private fun content(e: ZipEntry): ByteArray {
        if (e.start < 0 || e.packed < 0 || e.start.toLong() + e.packed > b.size) throw IOException("damaged zip file")
        val raw = b.copyOfRange(e.start, e.start + e.packed)
        // never more than the file says it holds: a small file could otherwise unpack to fill the memory
        val out = when (e.method) { 0 -> raw; 8 -> if (e.size > MOST) throw IOException("too large") else zlib(raw, RAW, pack = false, most = e.size); else -> throw IOException("packed in an unknown way") }
        if (crcOf(out) != e.crc) throw IOException("damaged zip file")
        return out
    }
    private companion object { const val MOST = 256L * 1024 * 1024 }
}
