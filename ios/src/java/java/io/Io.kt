@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
@file:Suppress("unused")

package java.io

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.memcpy
import platform.posix.rename

open class IOException(message: String? = null, cause: Throwable? = null) : Exception(message, cause)

abstract class OutputStream : AutoCloseable {
    abstract fun write(b: ByteArray, from: Int, n: Int)
    fun write(b: ByteArray) = write(b, 0, b.size)
    override fun close() {}
}

class ByteArrayOutputStream : OutputStream() {
    private var buf = ByteArray(1024)
    private var size = 0
    override fun write(b: ByteArray, from: Int, n: Int) {
        if (size + n > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, size + n))
        b.copyInto(buf, size, from, from + n); size += n
    }
    fun toByteArray() = buf.copyOf(size)
}

abstract class InputStream : AutoCloseable {
    /** Up to [b]'s size; -1 at the end. */
    abstract fun read(b: ByteArray): Int
    open fun readBytes(): ByteArray = ByteArrayOutputStream().also { out -> val b = ByteArray(16 * 1024); while (true) { val n = read(b); if (n < 0) break; out.write(b, 0, n) } }.toByteArray()
    override fun close() {}
}

class ByteArrayInputStream(private val bytes: ByteArray) : InputStream() {
    private var at = 0
    override fun read(b: ByteArray): Int {
        if (at >= bytes.size) return -1
        val n = minOf(b.size, bytes.size - at)
        bytes.copyInto(b, 0, at, at + n); at += n
        return n
    }
}

class StringReader(val text: String)

fun NSData.toBytes(): ByteArray = ByteArray(length.toInt()).also { b -> if (b.isNotEmpty()) b.usePinned { memcpy(it.addressOf(0), bytes, length) } }
@OptIn(kotlinx.cinterop.BetaInteropApi::class)
fun ByteArray.data(): NSData = if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

/** A file or folder of the app. Reading and writing throw [IOException]; the rest answers false, as in Java. */
class File(path: String) {
    constructor(dir: File, name: String) : this(dir.path + "/" + name)
    constructor(dir: String, name: String) : this("$dir/$name")

    val path: String = if (path.length > 1) path.trimEnd('/') else path
    val absolutePath get() = path
    val name get() = path.substringAfterLast('/')
    val extension get() = name.substringAfterLast('.', "")
    val parentFile get() = File(path.substringBeforeLast('/'))
    private val fm get() = NSFileManager.defaultManager

    fun exists() = fm.fileExistsAtPath(path)
    fun length(): Long = NSData.dataWithContentsOfFile(path)?.length?.toLong() ?: 0
    fun delete() = exists() && fm.removeItemAtPath(path, null)
    fun deleteRecursively() = !exists() || delete()
    fun mkdirs() = !exists() && fm.createDirectoryAtPath(path, true, null, null)
    fun createNewFile(): Boolean { if (exists()) return false; fclose(fopen(path, "w") ?: throw IOException("cannot create $name")); return true }
    fun renameTo(to: File) = rename(path, to.path) == 0
    fun listFiles(): Array<File>? = fm.contentsOfDirectoryAtPath(path, null)?.map { File(this, it as String) }?.toTypedArray()
    fun listFiles(which: (File) -> Boolean): Array<File>? = listFiles()?.filter(which)?.toTypedArray()

    fun readBytes(): ByteArray = NSData.dataWithContentsOfFile(path)?.toBytes() ?: throw IOException("cannot read $name")
    fun readText() = readBytes().decodeToString()
    fun writeBytes(b: ByteArray) { if (!b.data().writeToFile(path, false)) throw IOException("cannot write $name") }
    fun writeText(s: String) = writeBytes(s.encodeToByteArray())
    fun copyTo(to: File, overwrite: Boolean = false): File { if (!overwrite && to.exists()) throw IOException("${to.name} exists"); to.parentFile.mkdirs(); to.writeBytes(readBytes()); return to }
    override fun equals(other: Any?) = other is File && other.path == path
    override fun hashCode() = path.hashCode()
    override fun toString() = path
}
