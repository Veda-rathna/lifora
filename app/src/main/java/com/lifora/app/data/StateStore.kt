package com.lifora.app.data

import com.lifora.app.core.JsonOverlay
import com.lifora.app.core.LiforaJson
import com.lifora.app.core.StateMerge
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.model.State
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.Instant

enum class SyncStatus { LOADING, SAVED, SAVING, OFFLINE, ERROR }

/**
 * The signed-in person's data. The server (GET/PUT /api/state) is the source of truth; a copy is kept
 * in a file so the app opens instantly and works offline. Every edit goes through [update]; it is saved
 * to the server a moment later. If another device saved first, both sides are merged (StateMerge) the
 * same way the web app does it.
 *
 * Fields this app does not know are kept: edits are laid over the JSON we read (JsonOverlay).
 */
class StateStore(
    private val api: Api,
    private val cacheFile: File,
    private val scope: CoroutineScope,
    private val normalize: (State) -> State = { it },
    private val onSignedOut: () -> Unit = {},
    private val saveDelayMs: Long = 800,
) {
    @Serializable
    private data class Cache(val local: JsonObject, val base: JsonObject, val rev: Int, val dirty: Boolean, val pending: Int = 0, val lastSynced: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private val _status = MutableStateFlow(SyncStatus.LOADING)
    val status: StateFlow<SyncStatus> = _status.asStateFlow()
    private val _ready = MutableStateFlow(false)
    /** true once there is data to show (from this device's copy or the server) */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()
    private val _pending = MutableStateFlow(0)
    /** edits not yet saved to the server */
    val pending: StateFlow<Int> = _pending.asStateFlow()
    private val _lastSynced = MutableStateFlow<String?>(null)
    val lastSynced: StateFlow<String?> = _lastSynced.asStateFlow()
    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    /** the full JSON of this device's copy, including fields this app does not know */
    private var local = JsonObject(emptyMap())
    /** the last copy both this device and the server agreed on */
    private var base = JsonObject(emptyMap())
    private var rev = -1
    private var dirty = false
    private val mutex = Mutex()
    /** the wait before saving; null once the save itself has started (an edit then must not cancel it) */
    private var saveJob: Job? = null
    /**
     * True while the data could not be read by this version of the app (a value it does not expect, e.g. a null the web
     * wrote for NaN). The screen then shows empty data; an edit, even an automatic one, would be laid over the real data
     * and save that emptiness to the account, so edits are refused until a readable copy arrives.
     */
    private var unreadable = false

    init {
        readCache()?.let { c ->
            local = c.local; base = c.base; rev = c.rev; dirty = c.dirty
            _pending.value = if (c.dirty) maxOf(1, c.pending) else 0
            _lastSynced.value = c.lastSynced
            _state.value = decode(local)
            _ready.value = true
        }
    }

    /** Changes the data. [fn] gets the current State and returns the new one. */
    fun update(fn: (State) -> State) {
        if (unreadable) return
        val next = fn(_state.value)
        if (next == _state.value) return
        _state.value = next
        local = JsonOverlay.overlay(local, next.toJson(), State.serializer().descriptor) as JsonObject
        dirty = true
        _pending.value += 1
        writeCache()
        scheduleSave()
    }

    /** Replaces everything (restore from backup, sample data). */
    fun replace(next: State) { unreadable = false; update { next } }

    /** This device's whole copy as JSON, fields this app does not know included (the backup file, like the web's JSON.stringify(state)). */
    fun rawJson(): JsonObject = local

    /**
     * Replaces everything with [raw] as it is, like the web's `replace(file)`: fields in [raw] that this app does not know are kept,
     * and nothing of the current copy is mixed in (an [update] would keep the current copy's unknown fields).
     */
    fun replaceRaw(raw: JsonObject) {
        val next = decode(raw)
        _state.value = next
        local = JsonOverlay.overlay(raw, next.toJson(), State.serializer().descriptor) as JsonObject
        dirty = true
        _pending.value += 1
        writeCache()
        scheduleSave()
    }

    /** Loads the latest copy from the server (start, pull to refresh, coming back to the app). */
    fun refresh() = scope.launch { load() }

    /** Saves now if anything is waiting (leaving the app, back online). Returns true when nothing is left unsaved. */
    suspend fun flush(): Boolean { saveJob?.cancel(); save(); return !dirty }

    suspend fun load() {
        mutex.withLock {
            try {
                val (data, serverRev) = api.getState()
                applyServer(data, serverRev)
                _loadError.value = null
            } catch (e: ApiError) {
                failed(e, loading = true)
            }
        }
        if (dirty) save()
    }

    private fun applyServer(data: JsonObject?, serverRev: Int) {
        if (data == null) {
            // a brand-new account: start it with this device's copy (or the defaults) and save it
            if (local.isEmpty()) { local = normalize(State()).toJson(); _state.value = decode(local) }
            base = JsonObject(emptyMap()); rev = 0; dirty = true
        } else if (dirty && rev >= 0) {
            val merged = StateMerge.merge(base, local, data)
            base = data; rev = serverRev; local = merged
            _state.value = decode(merged)
        } else {
            base = data; local = data; rev = serverRev; dirty = false
            _state.value = decode(data)
            _pending.value = 0
        }
        synced()
        _status.value = if (unreadable) SyncStatus.ERROR else if (dirty) SyncStatus.SAVING else SyncStatus.SAVED
        _ready.value = true
        writeCache()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(saveDelayMs)
            // from here on the save runs to the end: cancelling a PUT the server already took would leave a stale rev,
            // and the 409 merge that follows can bring back what was deleted meanwhile
            saveJob = null
            save()
        }
    }

    private suspend fun save() {
        mutex.withLock {
            var tries = 0
            while (dirty && tries++ < 4) {
                _status.value = SyncStatus.SAVING
                val sending = local
                try {
                    // the answer is always applied, even if the caller was cancelled meanwhile (see scheduleSave)
                    val newRev = withContext(NonCancellable) { api.putState(sending, rev) }
                    rev = newRev; base = sending
                    if (local == sending) { dirty = false; _pending.value = 0 }
                    synced()
                    _status.value = if (dirty) SyncStatus.SAVING else SyncStatus.SAVED
                } catch (e: ApiError) {
                    if (e.status == 409 && e.body != null) {
                        val server = e.body["data"] as? JsonObject
                        val serverRev = e.body["rev"]?.jsonPrimitive?.int ?: rev
                        if (server != null) {
                            local = StateMerge.merge(base, local, server)
                            base = server; rev = serverRev
                            _state.value = decode(local)
                        } else { rev = serverRev; base = JsonObject(emptyMap()) }
                        continue
                    }
                    failed(e, loading = false)
                    break
                } finally { writeCache() }
            }
        }
    }

    private fun failed(e: ApiError, loading: Boolean) {
        when (e.status) {
            401 -> { onSignedOut(); return }
            0 -> _status.value = SyncStatus.OFFLINE
            else -> _status.value = SyncStatus.ERROR
        }
        // web store.ts pull(): the first load on a new device needs the internet
        if (loading && !_ready.value) _loadError.value = if (e.status == 0) "No internet connection. Your data needs the internet the first time on a new device." else e.message
    }

    private fun synced() { _lastSynced.value = Instant.now().toString() }


    private fun decode(o: JsonObject): State {
        val s = runCatching { o.toState() }.getOrNull()
        unreadable = s == null
        return normalize(s ?: State())
    }

    private fun readCache(): Cache? = runCatching {
        if (!cacheFile.exists()) null else LiforaJson.decodeFromString(Cache.serializer(), cacheFile.readText())
    }.getOrNull()

    private fun writeCache() {
        runCatching {
            val tmp = File(cacheFile.path + ".tmp")
            tmp.writeText(LiforaJson.encodeToString(Cache.serializer(), Cache(local, base, rev, dirty, _pending.value, _lastSynced.value)))
            tmp.renameTo(cacheFile)
        }
    }

    fun clearCache() { cacheFile.delete() }
}
