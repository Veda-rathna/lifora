package com.lifora.app.platform

import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileLock
import java.util.UUID

/** Only one Lifora may run for one data folder. A second one tells the first to show its window, then ends. */
class OneCopy private constructor(private val file: RandomAccessFile, private val lock: FileLock, private val door: ServerSocket) : AutoCloseable {
    override fun close() { runCatching { door.close() }; runCatching { lock.release() }; runCatching { file.close() } }

    companion object {
        private val HERE get() = InetAddress.getByName("127.0.0.1")

        /** Null when another copy is running; it has been asked to show itself ([onShow] there). */
        fun claim(dir: File, onShow: () -> Unit): OneCopy? {
            dir.mkdirs()
            val note = File(dir, "running")
            val f = RandomAccessFile(File(dir, "running.lock"), "rw")
            val lock = runCatching { f.channel.tryLock() }.getOrNull()
            if (lock == null) {
                f.close()
                runCatching { val (port, word) = note.readText().split(' '); Socket(HERE, port.toInt()).use { it.getOutputStream().write((word + "\n").toByteArray()) } }
                return null
            }
            val door = ServerSocket(0, 5, HERE)
            val word = UUID.randomUUID().toString()
            note.writeText("${door.localPort} $word")
            Thread({
                while (!door.isClosed) runCatching { door.accept().use { s -> s.soTimeout = 2000; if (s.getInputStream().bufferedReader().readLine() == word) onShow() } }
            }, "one-copy").apply { isDaemon = true }.start()
            return OneCopy(f, lock, door)
        }
    }
}
