package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.atomic.AtomicBoolean

/** GET /api/google/status (GoogleStatus in src/lib/sync.ts). */
@Serializable
data class GoogleStatus(
    val configured: Boolean = false,
    val connected: Boolean = false,
    val email: String = "",
    val lastSync: String? = null,
    val lastError: String? = null,
    /** review: waiting for the person to check the first sync; on: syncing; paused */
    val mode: String? = null,
    val needsReconnect: Boolean? = null,
    val calendar: String? = null,
    val hasCalendar: Boolean? = null,
    val last: Last? = null,
) {
    @Serializable data class Last(val id: kotlinx.serialization.json.JsonElement? = null, val at: String = "", val summary: Summary = Summary(), val undone: Boolean = false)
    val effectiveMode: String get() = mode ?: "on"
    /** Automatic sync only runs once the person has checked and started it. */
    val syncing: Boolean get() = connected && effectiveMode == "on"
}

@Serializable data class Summary(val pulled: Int = 0, val pushed: Int = 0, val removed: Int = 0)

/** POST /api/google/preview. */
@Serializable
data class GooglePreview(val toGoogle: ToGoogle = ToGoogle(), val fromGoogle: FromGoogle = FromGoogle(), val calendar: String = "Lifora", val needsReconnect: Boolean = false) {
    @Serializable data class ToGoogle(val create: Int = 0, val update: Int = 0, val remove: Int = 0, val move: Int = 0, val titles: List<String> = emptyList())
    @Serializable data class FromGoogle(val add: Int = 0, val update: Int = 0, val titles: List<String> = emptyList())
}

/** The answer of sync / start: what changed (and a sentence when the server paused instead of syncing). */
@Serializable data class GoogleRun(val pulled: Int = 0, val pushed: Int = 0, val removed: Int = 0, val changed: Boolean = false, val paused: String? = null)
@Serializable data class GoogleUndone(val google: Int = 0, val local: Int = 0)
@Serializable data class GoogleRemoved(val removed: Int = 0, val tasks: Int = 0)

private inline fun <reified T> JsonObject.decode(ser: kotlinx.serialization.KSerializer<T>): T = LiforaJson.decodeFromJsonElement(ser, this)

suspend fun Api.googleStatusTyped(): GoogleStatus = googleStatus().decode(GoogleStatus.serializer())
suspend fun Api.googleSyncTyped(): GoogleRun = googleSync().decode(GoogleRun.serializer())
suspend fun Api.googlePreviewTyped(): GooglePreview = googlePreview().decode(GooglePreview.serializer())
suspend fun Api.googleStartTyped(allow: Int): GoogleRun = googleStart(allow).decode(GoogleRun.serializer())
suspend fun Api.googleUndoTyped(): GoogleUndone = googleUndo().decode(GoogleUndone.serializer())
suspend fun Api.googleRemoveTyped(tasks: Boolean): GoogleRemoved = googleRemove(tasks).decode(GoogleRemoved.serializer())

/**
 * Google Calendar state for the signed-in person and the automatic sync the web app runs from App.tsx.
 * [status] is null until the first answer. [syncOnce] is what the timers call; it never throws.
 */
class GoogleController(private val api: Api, private val scope: CoroutineScope, private val isOnline: () -> Boolean = { true }, private val refreshData: () -> Unit = {}, private val now: () -> String = { java.time.Instant.now().toString() }) {
    private val _status = MutableStateFlow<GoogleStatus?>(null)
    val status: StateFlow<GoogleStatus?> = _status.asStateFlow()
    private val running = AtomicBoolean(false)

    /** Asks the server. A failure keeps what was known (offline), except that a first failure leaves it unknown. */
    suspend fun reload(): GoogleStatus? {
        try { _status.value = api.googleStatusTyped() } catch (_: ApiError) { /* keep the last known status */ }
        return _status.value
    }

    fun reloadLater() { scope.launch { reload() } }

    /** Test and preview hook. */
    fun setStatus(s: GoogleStatus?) { _status.value = s }

    /** One automatic sync (App.tsx googleSync): skipped while offline or while another runs; offline errors are ignored. */
    suspend fun syncOnce() {
        if (!isOnline() || !running.compareAndSet(false, true)) return
        try {
            val r = api.googleSyncTyped()
            if (r.changed) refreshData()
            if (r.paused != null) reload()
            else _status.value = _status.value?.copy(lastSync = now(), lastError = null)
        } catch (e: ApiError) {
            when (e.status) {
                0 -> {}
                423 -> reload() // paused or waiting for review on the server: pick up the real state
                else -> _status.value = _status.value?.copy(lastError = e.message)
            }
        } finally { running.set(false) }
    }
}
