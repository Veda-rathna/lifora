package com.lifora.app.data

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
import java.time.Instant

/**
 * Files attached while offline wait here and are uploaded when the connection returns (src/lib/outbox.ts).
 * The file's bytes are copied into the app's own storage ([Outbox] dir); this is only the small description of it.
 */
@Serializable
data class OutboxEntry(
    val id: String,
    val userId: String,
    val name: String,
    val type: String,
    val size: Long,
    val addedAt: String,
    val targetKind: String = "task",
    val targetId: String = "",
)

object OutboxRules {
    /** Attachment shown on the item right away, until the file is uploaded. */
    fun pendingAttachment(e: OutboxEntry) = Attachment(id = e.id, name = e.name, type = e.type, size = e.size, addedAt = e.addedAt, pending = true)

    /** Approximate size in bytes of a base64 string. */
    fun base64Size(b64: String): Long = Math.floorDiv(b64.length * 3L, 4L) - (if (b64.endsWith("==")) 2 else if (b64.endsWith("=")) 1 else 0)

    fun hasAttachment(s: State, id: String): Boolean =
        s.tasks.any { t -> t.attachments?.any { it.id == id } == true } || s.renewals.any { r -> r.attachments?.any { it.id == id } == true }

    /** New state where the waiting attachment with this outbox id is replaced by the one the server returned. */
    fun applyUploaded(s: State, outboxId: String, uploaded: Attachment): State {
        fun map(list: List<Attachment>?) = list?.map { if (it.id == outboxId) uploaded.copy(pending = null) else it }
        return s.copy(
            tasks = s.tasks.map { t -> if (t.attachments?.any { it.id == outboxId } == true) t.copy(attachments = map(t.attachments)) else t },
            renewals = s.renewals.map { r -> if (r.attachments?.any { it.id == outboxId } == true) r.copy(attachments = map(r.attachments)) else r },
        )
    }

    /** New state without the waiting attachment (the file could not be uploaded, or was removed). */
    fun dropAttachment(s: State, outboxId: String): State {
        fun rest(list: List<Attachment>?) = list?.filter { it.id != outboxId }?.ifEmpty { null }
        return s.copy(
            tasks = s.tasks.map { t -> if (t.attachments?.any { it.id == outboxId } == true) t.copy(attachments = rest(t.attachments)) else t },
            renewals = s.renewals.map { r -> if (r.attachments?.any { it.id == outboxId } == true) r.copy(attachments = rest(r.attachments)) else r },
        )
    }

    enum class Want { YES, NO, LATER }
    data class Result(val uploaded: Int, val left: Int)

    /**
     * Uploads queued files in order. Stops at the first lost connection (or sign-out, or server trouble);
     * files that can never upload (a 4xx answer) are dropped. A file no item refers to is removed, unless it is
     * very new ([Want.LATER]: the form it was picked in may still be open).
     */
    suspend fun drain(
        entries: List<OutboxEntry>,
        wanted: (OutboxEntry) -> Want,
        upload: suspend (OutboxEntry) -> Attachment,
        uploaded: (String, Attachment) -> Unit,
        dropped: (OutboxEntry, String) -> Unit,
        remove: (String) -> Unit,
    ): Result {
        var done = 0
        var later = 0
        for ((i, e) in entries.withIndex()) {
            when (wanted(e)) {
                Want.NO -> { remove(e.id); continue }
                Want.LATER -> { later++; continue }
                Want.YES -> {}
            }
            try {
                val a = upload(e)
                uploaded(e.id, a)
                remove(e.id)
                done++
            } catch (err: kotlin.coroutines.cancellation.CancellationException) {
                throw err
            } catch (err: Exception) {
                val status = (err as? ApiError)?.status
                if (status == null || status == 0 || status == 401 || status >= 500) return Result(done, entries.size - i)
                dropped(e, err.message ?: "Error $status")
                remove(e.id)
            }
        }
        return Result(done, later)
    }
}

/**
 * The queue on disk: one `<id>.json` (the [OutboxEntry]) and one `<id>.bin` (the file) per waiting file, under [dir].
 * [drainTo] uploads them through [api] and fixes the data in [StateStore].
 */
class Outbox(private val dir: File, private val api: Api, private val now: () -> Instant = { Instant.now() }) {
    private val mutex = Mutex()
    private val _waiting = MutableStateFlow(0)
    /** how many files are waiting */
    val waiting: StateFlow<Int> = _waiting.asStateFlow()

    private fun meta(id: String) = File(dir, "$id.json")
    private fun bytes(id: String) = File(dir, "$id.bin")

    /** Copies a file into the queue and returns what to show on the item meanwhile. */
    fun queue(userId: String, name: String, type: String, data: ByteArray, targetKind: String = "task", targetId: String = ""): Attachment {
        dir.mkdirs()
        val e = OutboxEntry(Ids.uid(), userId, name, type, data.size.toLong(), now().toString(), targetKind, targetId)
        bytes(e.id).writeBytes(data)
        meta(e.id).writeText(LiforaJson.encodeToString(OutboxEntry.serializer(), e))
        refreshCount(userId)
        return OutboxRules.pendingAttachment(e)
    }

    fun list(userId: String): List<OutboxEntry> =
        (dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty()).mapNotNull { f ->
            runCatching { LiforaJson.decodeFromString(OutboxEntry.serializer(), f.readText()) }.getOrNull()
        }.filter { it.userId == userId }.sortedBy { it.addedAt }

    fun remove(id: String) { meta(id).delete(); bytes(id).delete() }

    fun refreshCount(userId: String) { _waiting.value = list(userId).size }

    /** Forgets everything queued for [userId] (sign-out). */
    fun clear(userId: String) { for (e in list(userId)) remove(e.id); refreshCount(userId) }

    /** Uploads what is waiting. Safe to call often: one run at a time. */
    suspend fun drainTo(userId: String, store: StateStore, onDropped: (OutboxEntry, String) -> Unit = { _, _ -> }, graceMs: Long = 15 * 60_000): OutboxRules.Result {
        if (!mutex.tryLock()) return OutboxRules.Result(0, 0)
        try {
            val entries = list(userId)
            if (entries.isEmpty()) return OutboxRules.Result(0, 0)
            return OutboxRules.drain(
                entries,
                wanted = { e ->
                    when {
                        OutboxRules.hasAttachment(store.state.value, e.id) -> OutboxRules.Want.YES
                        runCatching { now().toEpochMilli() - Instant.parse(e.addedAt).toEpochMilli() < graceMs }.getOrDefault(false) -> OutboxRules.Want.LATER
                        else -> OutboxRules.Want.NO
                    }
                },
                upload = { e ->
                    val b64 = withContext(Dispatchers.IO) {
                        val f = bytes(e.id)
                        if (!f.exists()) throw ApiError(400, "The file is no longer on this phone.")
                        java.util.Base64.getEncoder().encodeToString(f.readBytes())
                    }
                    LiforaJson.decodeFromJsonElement(Attachment.serializer(), api.uploadFile(e.name, e.type, b64))
                },
                uploaded = { id, a -> store.update { OutboxRules.applyUploaded(it, id, a) } },
                dropped = { e, why -> store.update { OutboxRules.dropAttachment(it, e.id) }; onDropped(e, why) },
                remove = { remove(it) },
            ).also { refreshCount(userId) }
        } finally { mutex.unlock() }
    }
}
