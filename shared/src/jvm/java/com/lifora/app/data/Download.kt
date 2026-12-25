package com.lifora.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

/** Fetches the file of a new version for the apps that can install one (Android and computer). */
object Download {
    /**
     * [f] in [dir], checked against its fingerprint. A download that broke off goes on where it stopped. Other files in [dir] are deleted, so it never
     * holds more than one version. Throws [UpdateStopped].
     */
    suspend fun get(f: ReleaseFile, dir: File, client: OkHttpClient = GoogleCalls.HTTP, onPercent: (Int) -> Unit = {}): File = withContext(Dispatchers.IO) {
        // the name comes from the internet: only its last part counts
        val to = File(dir, File(f.name).name); val part = File(dir, to.name + ".part")
        dir.mkdirs()
        dir.listFiles()?.forEach { if (it != to && it != part) it.deleteRecursively() }
        if (to.exists()) { if (sha256(to) == f.sha256) return@withContext to; to.delete() }
        if (part.length() >= f.size) part.delete()
        if (dir.usableSpace in 1 until (f.size - part.length()) * 3) throw UpdateStopped("There is not enough free space for the update.")
        try {
            val had = part.length()
            val ask = Request.Builder().url(f.url).apply { if (had > 0) header("Range", "bytes=$had-") }.build()
            client.newCall(ask).execute().use { r ->
                if (!r.isSuccessful) throw UpdateStopped("The update could not be downloaded. Try again later.")
                val goesOn = r.code == 206
                var got = if (goesOn) had else 0L
                var said = -1
                FileOutputStream(part, goesOn).use { out ->
                    val b = ByteArray(64 * 1024)
                    val from = r.body?.byteStream() ?: throw IOException("empty")
                    while (true) {
                        ensureActive()
                        val n = from.read(b); if (n < 0) break
                        got += n
                        if (got > f.size) break
                        out.write(b, 0, n)
                        val p = (got * 100 / f.size).toInt(); if (p != said) { said = p; onPercent(p) }
                    }
                    out.fd.sync()
                }
                if (got < f.size) throw IOException("broke off")
            }
        } catch (_: IOException) { throw UpdateStopped("The download stopped. Press Update to go on with it.") }
        if (part.length() != f.size || sha256(part) != f.sha256) { part.delete(); throw UpdateStopped("The download was damaged, so it was not installed. Try again.") }
        if (!part.renameTo(to)) throw UpdateStopped("The update could not be saved on this device.")
        to
    }

    fun sha256(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(64 * 1024); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }
        return d.digest().joinToString("") { "%02x".format(it) }
    }
}
