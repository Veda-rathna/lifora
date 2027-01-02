package com.lifora.app.data

import com.lifora.app.domain.APP
import com.lifora.app.core.LiforaJson
import com.lifora.app.core.StateMerge
import com.lifora.app.core.over
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.model.State
import com.lifora.app.platform.moveOver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.time.Instant

/** PHONE: the data is only on this phone. SIGN_IN: Google wants the person to sign in again before anything can be saved there. */
enum class SyncStatus { LOADING, PHONE, SAVED, SAVING, OFFLINE, SIGN_IN, ERROR }

/**
 * The person's data. It lives in a file on this phone, so the app opens at once and works without a connection or an account.
 * Every edit goes through [update]. Once [connect] gave it a [Remote] (Google Drive), each edit is also saved there a moment later;
 * if another phone saved first, both sides are merged (StateMerge).
 *
 * Fields this app does not know are kept: edits are laid over the JSON we read (JsonOverlay).
 * Use it from the main thread only. The file is written beside it, a moment after each edit ([finishWriting] waits for it).
 */
class StateStore(
    private val cacheFile: File,
    private val scope: CoroutineScope,
    private var remote: Remote? = null,
    private val normalize: (State) -> State = { it },
    /** Lifora's folder in Google Drive turned out to be empty although this phone had saved there. */
    private val onWiped: () -> Unit = {},
    private val saveDelayMs: Long = 2500,
    /** What somebody new starts with. */
    private val fresh: () -> State = { State() },
) {
    /**
     * @property base the last copy this phone and Google Drive agreed on (before Drive is connected: the last copy of the old account)
     * @property origin see [Copy.Doc.origin]
     * @property oldBase the last copy of the old account, kept when Drive was connected before that account could be read once more
     * @property forget "Erase all data" was used: the older copies in Drive must go too
     */
    @Serializable
    private data class Cache(
        val local: JsonObject, val base: JsonObject, val rev: String? = null, val dirty: Boolean, val pending: Int = 0, val lastSynced: String? = null,
        val origin: String? = null, val forget: Boolean = false,
        val oldBase: JsonObject? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private val _all = MutableStateFlow(State())
    /** [state] without money, which has an app of its own (domain/LifeOnly.kt): what the pages behind the lock show. Never save it. */
    val all: StateFlow<State> = _all.asStateFlow()
    private val _seen = MutableStateFlow(State())
    /** [all] without the hidden tasks and habits: what pages, reminders and widgets show. Never save it. */
    val seen: StateFlow<State> = _seen.asStateFlow()
    private val _status = MutableStateFlow(if (remote == null) SyncStatus.PHONE else SyncStatus.LOADING)
    val status: StateFlow<SyncStatus> = _status.asStateFlow()
    private val _ready = MutableStateFlow(false)
    /** true once there is data to show */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()
    private val _pending = MutableStateFlow(0)
    /** edits not yet saved to Google Drive (0 while the data is only on this phone) */
    val pending: StateFlow<Int> = _pending.asStateFlow()
    private val _lastSynced = MutableStateFlow<String?>(null)
    val lastSynced: StateFlow<String?> = _lastSynced.asStateFlow()
    private val _problem = MutableStateFlow<String?>(null)
    /** Why the last save or load did not work, in the person's words; null when it did. */
    val problem: StateFlow<String?> = _problem.asStateFlow()

    /**
     * The full JSON of this phone's copy, including fields this app does not know: [state] laid over the JSON it came from. Made when it is first needed,
     * which after an edit is beside the main thread ([writeNow]).
     */
    private class Doc(private val over: JsonObject, private val state: State? = null) {
        private val made = lazy { if (state == null) over else state.over(over) }
        val json: JsonObject by made
        /** Not waiting for one that is being made: an older one below has the same unknown fields. */
        fun edited(next: State) = Doc(if (made.isInitialized()) made.value else over, next)
    }
    private var doc = Doc(JsonObject(emptyMap()))
    private var local: JsonObject
        get() = doc.json
        set(v) { doc = Doc(v) }
    private var base = JsonObject(emptyMap())
    private var rev: String? = null
    private var dirty = false
    private var origin: String? = null
    private var forget = false
    private var oldBase: JsonObject? = null
    private val mutex = Mutex()
    /** the wait before saving; null once the save itself has started (an edit then must not cancel it) */
    private var saveJob: Job? = null
    /**
     * True while the data could not be read by this version of the app (a value it does not expect). The screen then shows empty
     * data; an edit, even an automatic one, would be laid over the real data and save that emptiness, so edits are refused until
     * a readable copy arrives.
     */
    private var unreadable = false
    val readable: Boolean get() = !unreadable

    init {
        readCache()?.let { c ->
            local = c.local; base = c.base; rev = c.rev; dirty = c.dirty; origin = c.origin; forget = c.forget; oldBase = c.oldBase
            _pending.value = if (c.dirty && remote != null) maxOf(1, c.pending) else 0
            _lastSynced.value = c.lastSynced
            show()
        }
    }

    /** The running number of the newest copy in Drive this device knows ([DriveCopy]); 0 without one. */
    val number: Long get() = rev?.substringBefore(':')?.toLongOrNull() ?: 0

    /** Starts with empty data when there is none on this phone yet. */
    fun startEmpty() {
        if (_ready.value) return
        local = normalize(fresh()).toJson(); dirty = true
        show(); writeCache()
    }

    /** Takes over the data the old, server-based Lifora (up to 2.7) kept on this phone. */
    fun startFrom(data: JsonObject, lastShared: JsonObject, origin: String) {
        local = data; base = lastShared; this.origin = origin; dirty = true
        show(); writeCache()
    }

    /** What the old account had last, fetched once after the update. Edits made on this phone since are kept. */
    fun addFromOldAccount(data: JsonObject) {
        if (unreadable) return
        if (rev != null) {
            // Drive was connected while the old account could not be reached
            val was = oldBase ?: return
            oldBase = null
            val next = StateMerge.copies(was, local, data)
            if (!StateMerge.differ(next, local)) { writeCache(); return }
            local = next; dirty = true; _pending.value += 1
            show(); writeCache(); scheduleSave()
            return
        }
        local = StateMerge.copies(base, local, data); base = data
        show(); writeCache()
    }

    private fun show() { set(decode(local)); _ready.value = true }

    private fun set(st: State) { _state.value = st; _all.value = com.lifora.app.domain.LifeOnly.without(st); _seen.value = com.lifora.app.domain.Hidden.without(_all.value) }

    /** Changes the data. [fn] gets the current State and returns the new one. */
    fun update(fn: (State) -> State) {
        if (unreadable) return
        val next = com.lifora.app.domain.LifeOnly.keep(_state.value, fn(_state.value))
        if (next == _state.value) return
        put(doc.edited(next), next)
    }

    /** Replaces everything (sample data). */
    fun replace(next: State) { unreadable = false; update { next } }

    /** This phone's whole copy as JSON, fields this app does not know included (the backup file). */
    fun rawJson(): JsonObject = local

    /**
     * Replaces everything with [raw] as it is (restore from a backup): fields in [raw] that this app does not know are kept,
     * and nothing of the current copy is mixed in (an [update] would keep the current copy's unknown fields).
     */
    fun replaceRaw(raw: JsonObject) {
        val made = _state.value.googleCalendars
        val was = _state.value
        decode(raw).let { put(Doc(raw, it), it) }
        // the connection with Social Link belongs to this device's data as it is now, not to an old copy (domain/Together.kt)
        update { it.copy(together = was.together, togetherAsks = was.togetherAsks, togetherDone = was.togetherDone) }
        // whatever comes instead, the calendars Lifora made in Google must stay known, or nobody could take them away again; the one in use now stays the one in use
        if (made.isNotEmpty()) update { s -> s.copy(googleCalendars = made + s.googleCalendars.filter { c -> made.none { it.id == c.id } }.map { it.copy(on = false, remove = true) }) }
    }

    /** "Erase all data": empty here, and at the next save the older copies in Google Drive are deleted as well. */
    fun erase(empty: State) { forget = true; replaceRaw(empty.toJson()) }

    private fun put(edited: Doc, next: State) {
        set(next)
        doc = edited
        dirty = true
        if (remote != null) _pending.value += 1
        writeCache()
        if (remote != null) scheduleSave()
    }

    /**
     * Joins this phone's data with the copy in Google Drive and keeps them in step from now on. Throws [ApiError] when Drive cannot
     * be read; then nothing has changed. A phone without data simply takes what is there. [oldAccountWaits]: [addFromOldAccount] is still to come.
     */
    suspend fun connect(to: Remote, oldAccountWaits: Boolean = false) {
        mutex.withLock {
            val copy = to.read(null)
            if (oldAccountWaits) oldBase = base
            remote = to; rev = null
            apply(copy)
        }
        if (dirty) save()
    }

    /** Loads the latest copy (start, coming back to the app) and saves what is waiting. */
    suspend fun load() {
        val r = remote ?: return
        mutex.withLock {
            try { apply(r.read(rev)) } catch (e: ApiError) { failed(e); return }
        }
        if (dirty) save()
    }

    /** Saves now if anything is waiting (leaving the app, back online). Returns true when nothing is left unsaved. */
    suspend fun flush(): Boolean {
        if (remote == null) return true
        saveJob?.cancel(); save()
        return !dirty
    }

    private fun apply(copy: Copy) {
        when (copy) {
            Copy.Same -> {}
            Copy.Empty -> {
                // a new Drive, or the person deleted Lifora's data there: this phone's copy goes (back) up
                if (rev != null) onWiped()
                rev = null; dirty = true
                if (local.isEmpty()) local = normalize(fresh()).toJson()
            }
            is Copy.Doc -> {
                val first = rev == null
                when {
                    copy.own -> {} // our own save whose answer was lost: what is here is newer
                    first && _ready.value && (origin == null || origin != copy.origin) -> {
                        // two separate sets of data meet: keep everything from both; where they have the same thing, Drive's is taken
                        local = StateMerge.copies(JsonObject(emptyMap()), copy.data, local)
                        dirty = StateMerge.differ(local, copy.data)
                    }
                    first && _ready.value || dirty -> { local = StateMerge.copies(base, local, copy.data); dirty = StateMerge.differ(local, copy.data) }
                    else -> local = copy.data
                }
                base = copy.data; rev = copy.rev
            }
        }
        if (!dirty) _pending.value = 0 else if (_pending.value == 0) _pending.value = 1
        if (copy != Copy.Same) show()
        _problem.value = null
        if (!dirty) synced()
        _status.value = if (unreadable) SyncStatus.ERROR else if (dirty) SyncStatus.SAVING else SyncStatus.SAVED
        writeCache()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(saveDelayMs)
            // from here on the save runs to the end: cancelling one that Drive already took would leave a stale rev,
            // and the merge that follows can bring back what was deleted meanwhile
            saveJob = null
            save()
        }
    }

    private suspend fun save() {
        val r = remote ?: return
        mutex.withLock {
            var tries = 0
            try {
                while (dirty && !unreadable) {
                    if (tries++ == 5) throw ApiError(409, "Another device is saving at the same time. $APP will try again.")
                    _status.value = SyncStatus.SAVING
                    val sending = local
                    // the answer is always applied, even if the caller was cancelled meanwhile (see scheduleSave)
                    withContext(NonCancellable) {
                        val saved = r.write(sending, rev, origin)
                        if (saved == null) apply(r.read(rev))
                        else {
                            rev = saved; base = sending
                            if (local == sending) { dirty = false; _pending.value = 0 }
                            _problem.value = null; synced()
                            _status.value = if (dirty) SyncStatus.SAVING else SyncStatus.SAVED
                            writeCache()
                        }
                    }
                }
                val now = rev
                if (forget && !dirty && now != null) { r.forgetOld(now, DriveFiles.ids(_state.value)); forget = false }
            } catch (e: ApiError) { failed(e) } finally { writeCache() }
        }
    }

    private fun failed(e: ApiError) {
        _problem.value = e.message
        _status.value = when (e.status) { 0 -> SyncStatus.OFFLINE; ApiError.SIGN_IN -> SyncStatus.SIGN_IN; else -> SyncStatus.ERROR }
    }

    private fun synced() { _lastSynced.value = Instant.now().toString() }

    private fun decode(o: JsonObject): State {
        val s = runCatching { o.toState() }.getOrNull()
        unreadable = s == null
        return normalize(s ?: State())
    }

    /** The copy of the last start, for the case that the file itself is damaged. */
    private val lastGood get() = File(cacheFile.path + ".last")

    /**
     * What is being written, before it takes the place of [cacheFile]. When it is there at a start, that last step did not happen, and it is the newest there is.
     * On Windows the computer app up to 1.7.0 never got past it: everything since the very first save is only in here.
     */
    private val waiting get() = File(cacheFile.path + ".tmp")

    private fun readCache(): Cache? {
        fun read(f: File) = runCatching { if (f.exists()) LiforaJson.decodeFromString(Cache.serializer(), f.readText()) else null }.getOrNull()
        read(waiting)?.let { c -> moveOver(waiting, cacheFile); return c }
        read(cacheFile)?.let { c -> runCatching { cacheFile.copyTo(lastGood, overwrite = true) }; return c }
        return read(lastGood)
    }

    /** The newest copy that is not in the file yet; one that comes before it was written takes its place. */
    private class Unwritten(val copy: () -> Cache)
    private val unwritten = MutableStateFlow<Unwritten?>(null)
    private val writing = Mutex()

    /** Puts the data as it is now in the file, at once but beside the main thread: with years of data it takes longer than the screen may wait. */
    private fun writeCache() {
        if (closed) return
        val d = doc; val b = base; val r = rev; val di = dirty; val p = _pending.value; val at = _lastSynced.value; val o = origin; val f = forget; val old = oldBase
        unwritten.value = Unwritten { Cache(d.json, b, r, di, p, at, o, f, old) }
        if (scope.isActive) scope.launch(Dispatchers.IO) { writeNow() } else finishWriting()
    }

    private suspend fun writeNow() = writing.withLock {
        val c = unwritten.getAndUpdate { null }?.copy?.invoke() ?: return@withLock
        runCatching {
            val tmp = waiting
            tmp.writeText(LiforaJson.encodeToString(Cache.serializer(), c))
            moveOver(tmp, cacheFile)
        }
    }

    /** Comes back when everything is in the file: before the app is left, and before anything is noted down that relies on the file. */
    fun finishWriting() = runBlocking { writeNow() }

    /** Removes the data from this phone. A save or a write that is still running must not make the file again. */
    fun clearCache() {
        closed = true; saveJob?.cancel(); remote = null; unwritten.value = null
        runBlocking { writing.withLock { for (f in listOf(cacheFile, lastGood, waiting)) f.delete() } }
    }
    private var closed = false
}
