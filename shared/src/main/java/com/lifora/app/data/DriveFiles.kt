package com.lifora.app.data

import com.lifora.app.domain.APP
import com.lifora.app.platform.DEVICE
import com.lifora.app.core.LiforaJson
import com.lifora.app.domain.Ids
import com.lifora.app.model.Attachment
import com.lifora.app.model.State
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Attached files. Each one is kept on the phone (`<id>.bin` and `<id>.json` in [dir]) and, once Google Drive is connected, also in
 * the hidden Lifora folder there. On another phone a file is fetched the first time it is opened. The data itself only holds the [Attachment].
 */
class DriveFiles(private val dir: File) {
    @Serializable
    private data class Meta(val id: String, val name: String, val type: String, val inDrive: Boolean = false)

    private val mutex = Mutex()
    private val _waiting = MutableStateFlow<Set<String>>(emptySet())
    /** Ids of the files that are not in Google Drive yet. */
    val waiting: StateFlow<Set<String>> = _waiting.asStateFlow()

    init { refresh() }

    private fun bin(id: String) = File(dir, "$id.bin")
    private fun meta(id: String) = File(dir, "$id.json")
    /** Says: also delete this one in Google Drive. */
    private fun gone(id: String) = File(dir, "$id.gone")

    private fun metas(): List<Meta> = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { f -> runCatching { LiforaJson.decodeFromString(Meta.serializer(), f.readText()) }.getOrNull() }
    private fun refresh() { _waiting.value = metas().filter { !it.inDrive }.mapTo(HashSet()) { it.id } }

    private fun put(m: Meta, bytes: ByteArray) {
        dir.mkdirs()
        bin(m.id).writeBytes(bytes)
        meta(m.id).writeText(LiforaJson.encodeToString(Meta.serializer(), m))
        refresh()
    }

    /** Keeps a picked file and returns what to show on the item. */
    fun add(name: String, type: String, bytes: ByteArray, today: String): Attachment {
        val id = Ids.uid()
        put(Meta(id, name, type), bytes)
        return Attachment(id, name, type, bytes.size.toLong(), today)
    }

    /** Keeps a file that already has an id (moved over from the old Lifora account). */
    fun keep(a: Attachment, bytes: ByteArray) = put(Meta(a.id, a.name, a.type), bytes)

    fun has(id: String) = bin(id).exists() && meta(id).exists()

    fun remove(id: String) {
        dir.mkdirs()
        gone(id).createNewFile()
        bin(id).delete(); meta(id).delete()
        refresh()
    }

    /** Lifora's folder in Google Drive was emptied: every file here goes there again. */
    fun sendAgain() { for (m in metas()) meta(m.id).writeText(LiforaJson.encodeToString(Meta.serializer(), m.copy(inDrive = false))); refresh() }

    /** Forgets everything on this phone (sign-out, erase). */
    fun clear() { dir.listFiles().orEmpty().forEach { it.delete() }; refresh() }

    /** The file's bytes on this phone, fetched from Google Drive when they are not here yet. */
    suspend fun open(a: Attachment, drive: Drive?): File {
        if (has(a.id)) return bin(a.id)
        if (drive == null) throw ApiError(404, "This file is not on this $DEVICE.")
        val f = drive.list(Drive.FILE).firstOrNull { it.props[ID] == a.id } ?: throw ApiError(404, "This file is not in Google Drive yet. Open $APP on the device it was added on.")
        val bytes = drive.download(f.id)
        withContext(Dispatchers.IO) { put(Meta(a.id, a.name, a.type, inDrive = true), bytes) }
        return bin(a.id)
    }

    /**
     * Sends the files [state] uses that are not in Google Drive yet, and deletes there what was removed here. Stops quietly at the
     * first problem; the rest goes next time. Returns true when nothing is left to send.
     */
    suspend fun sync(drive: Drive, state: State): Boolean {
        val used = ids(state)
        fun toSend() = metas().filter { !it.inDrive && it.id in used }
        if (!mutex.tryLock()) return toSend().isEmpty()
        try {
            val removed = dir.listFiles { f -> f.name.endsWith(".gone") }.orEmpty().map { it.name.removeSuffix(".gone") }
            if (removed.isEmpty() && toSend().isEmpty()) return true
            val there = drive.list(Drive.FILE).groupBy { it.props[ID].orEmpty() }
            for (id in removed) {
                // a removed file that is in use again (Undo, a restored backup) is not deleted
                if (id !in used) there[id].orEmpty().forEach { drive.delete(it.id) }
                gone(id).delete()
            }
            for (m in toSend()) {
                if (m.id !in there) {
                    val bytes = withContext(Dispatchers.IO) { bin(m.id).takeIf { it.exists() }?.readBytes() }
                    // its content is gone from this phone, so there is nothing to send and nothing to wait for
                    if (bytes == null) { meta(m.id).delete(); refresh(); continue }
                    drive.create(m.name, m.type, bytes, mapOf(Drive.KIND to Drive.FILE, ID to m.id))
                }
                // removed while it was being sent: its marker deletes it next time
                if (meta(m.id).exists()) meta(m.id).writeText(LiforaJson.encodeToString(Meta.serializer(), m.copy(inDrive = true)))
                refresh()
            }
            return true
        } catch (_: ApiError) {
            return toSend().isEmpty()
        } finally { mutex.unlock() }
    }

    companion object {
        /** The label with the attachment's id on a file in Drive. */
        const val ID = "a"

        /** Also those of deleted tasks that can still be put back. */
        fun all(s: State): List<Attachment> = (s.tasks + s.bin.flatMap { it.tasks }).flatMap { it.attachments.orEmpty() } + s.renewals.flatMap { it.attachments.orEmpty() } + s.bucket.flatMap { it.attachments.orEmpty() }
        fun ids(s: State): Set<String> = all(s).mapTo(HashSet()) { it.id }
    }
}
