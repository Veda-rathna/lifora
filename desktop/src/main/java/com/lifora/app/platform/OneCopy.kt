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

        /** Asks the running copy to save and end, and waits for it. The Windows setup does this before an update (desktop/installer). */
        fun quit(dir: File) {
            if (!File(dir, "running.lock").exists()) return
            tell(dir, " quit")
            repeat(80) {
                val free = runCatching { RandomAccessFile(File(dir, "running.lock"), "rw").use { f -> f.channel.tryLock()?.release() != null } }.getOrDefault(false)
                if (free) return
                Thread.sleep(100)
            }
        }

        private fun tell(dir: File, more: String = "") { runCatching { val (port, word) = File(dir, "running").readText().split(' '); Socket(HERE, port.toInt()).use { it.getOutputStream().write((word + more + "\n").toByteArray()) } } }

        /** Null when another copy is running; it has been asked to show itself ([onShow] there). [onQuit]: it is asked to end. */
        fun claim(dir: File, onQuit: () -> Unit = {}, onShow: () -> Unit): OneCopy? {
            dir.mkdirs()
            val note = File(dir, "running")
            val f = RandomAccessFile(File(dir, "running.lock"), "rw")
            val lock = runCatching { f.channel.tryLock() }.getOrNull()
            if (lock == null) {
                f.close()
                tell(dir)
                return null
            }
            val door = ServerSocket(0, 5, HERE)
            val word = UUID.randomUUID().toString()
            note.writeText("${door.localPort} $word")
            Thread({
                while (!door.isClosed) runCatching { door.accept().use { s -> s.soTimeout = 2000; when (s.getInputStream().bufferedReader().readLine()) { word -> onShow(); "$word quit" -> onQuit() } } }
            }, "one-copy").apply { isDaemon = true }.start()
            return OneCopy(f, lock, door)
        }
    }
}
