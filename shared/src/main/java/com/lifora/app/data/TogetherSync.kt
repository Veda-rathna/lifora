package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import com.lifora.app.domain.Ids
import com.lifora.app.domain.SocialLink
import com.lifora.app.domain.Together
import com.lifora.app.model.State
import com.lifora.app.model.TogetherLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.time.Instant

/**
 * Keeps Lifora's shared file in step with the data, and brings in what Social Link's file says. The rules are in domain/Together.kt, the whole picture in docs/TOGETHER.md.
 *
 * What came from Social Link stays apart from Lifora's data: [file], kept in [dir] on this device only, so it is never in the backup file or in Google Calendar.
 * Use it from the main thread only, like [StateStore].
 */
class TogetherSync(private val store: StateStore, private val dir: File, private val drive: () -> SharedFiles?) {
    /** LOST: a file was deleted in Drive. UPDATE: Social Link is newer than this Lifora understands. */
    enum class Step { IDLE, WORKING, SIGN_IN, PROBLEM, LOST, UPDATE }
    /** [at]: when the two files were last looked at with success. */
    data class Status(val step: Step = Step.IDLE, val problem: String? = null, val at: String? = null)

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()
    private val _file = MutableStateFlow<SocialLink?>(null)
    /** What Social Link said last; null before it said anything. */
    val file: StateFlow<SocialLink?> = _file.asStateFlow()
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    /** Short messages the person has not seen yet; [told] once they have. */
    val lines: StateFlow<List<String>> = _lines.asStateFlow()
    fun told() { _lines.value = emptyList() }

    /** [mark], [myMark]: the files as they were last. [text]: the last good one of Social Link. [said]: what Lifora's file says. [mine]: its id, for [lost]. */
    @Serializable private data class Kept(val pair: String, val mine: String = "", val mark: String = "", val text: String? = null, val myMark: String = "", val said: String = "")
    private var kept = Kept("")
    private val keptFile = File(dir, "kept.json")
    private val pretend = PretendDrive(File(dir, "pretend"))
    private val mutex = Mutex()
    private var opened = false
    private var missed = false

    private fun filesOf(l: TogetherLink): SharedFiles? = if (PretendDrive.owns(l.mine)) pretend else drive()
    /** Only what is saved in Drive may be told to another app: an old device would otherwise put old data there. */
    private fun settled(pretending: Boolean) = store.readable && (pretending || store.status.value == SyncStatus.SAVED && store.pending.value == 0)
    private fun link(): TogetherLink? = Together.link(store.state.value)

    /** Shows what this device had last time. */
    suspend fun open() = mutex.withLock { load() }
    private suspend fun load() {
        if (opened) return
        opened = true
        val k = withContext(Dispatchers.IO) { runCatching { LiforaJson.decodeFromString(Kept.serializer(), keptFile.readText()) }.getOrNull() } ?: return
        kept = k
        if (k.pair != link()?.id) return
        _file.value = withContext(Dispatchers.IO) { k.text?.let { Together.read(it.encodeToByteArray(), k.pair) as? Together.Read.Ok }?.file }
    }
    private suspend fun keep(k: Kept) {
        if (k == kept) return
        kept = k
        withContext(Dispatchers.IO) { runCatching { dir.mkdirs(); keptFile.writeText(LiforaJson.encodeToString(Kept.serializer(), k)) } }
    }
    private suspend fun drop() { keep(Kept("")); _file.value = null; _status.value = Status() }

    /** Nothing of Social Link stays on this device (signed out, erased). */
    fun clear() { kept = Kept(""); _file.value = null; _status.value = Status(); _lines.value = emptyList(); keptFile.delete() }
    /** The pretend files too. */
    fun clearAll() { clear(); dir.deleteRecursively() }

    /** Reads, carries out and writes. Does nothing while another run is busy or edits are not saved in Drive yet. */
    suspend fun run() {
        if (!Together.on || store.state.value.together.isEmpty() && opened && kept.pair.isEmpty()) return
        missed = true
        // what changes while a run is busy is looked at right after it: a task may just have been hidden
        while (missed && mutex.tryLock()) try { missed = false; attempt { load(); step() } } finally { mutex.unlock() }
    }

    /** As [run], for a person who waits: throws [ApiError]. */
    suspend fun retry() = mutex.withLock {
        attempt(tell = true) {
            load()
            val real = store.state.value.together.any { !PretendDrive.owns(it.mine) }
            if (real) { store.load(); store.flush() }
            step()
            // both wait quietly for a better moment in a normal run, but the person was promised an answer
            if (real && !settled(false)) throw ApiError(0, store.problem.value ?: "Your data is not in Google Drive yet. Please try again in a moment.")
            if (store.state.value.together.any { it.ending == true }) throw ApiError(0, "The shared file could not be emptied yet. Please try again in a moment.")
        }
    }

    private suspend fun <T> attempt(tell: Boolean = false, f: suspend () -> T): T? =
        try { f() } catch (e: ApiError) {
            _status.value = _status.value.copy(step = when (e.status) { ApiError.SIGN_IN -> Step.SIGN_IN; 404 -> Step.LOST; else -> Step.PROBLEM }, problem = e.message)
            if (tell) throw e
            null
        }

    private suspend fun step() {
        if (kept.mine.isNotEmpty() && store.state.value.together.none { it.id == kept.pair } && !lost(kept)) return
        val use = link()
        if (store.state.value.together.any { it.ending != true && it.id != use?.id })
            store.update { s -> s.copy(together = s.together.map { if (it.id == use?.id) it else it.copy(ending = true) }) } // two devices that both connected: the first stays
        // an old connection whose file cannot be emptied now must not hold up the one in use; it is tried again every time
        var late: ApiError? = null
        for (l in store.state.value.together.filter { it.ending == true }) try { sayOff(l) } catch (e: ApiError) { late = e }
        val l = link() ?: run { drop(); late?.let { throw it }; return }
        if (kept.pair != l.id || kept.mine != l.mine) { drop(); keep(Kept(l.id, l.mine)) }
        exchange(l)
        // the pretend Social Link is as quick as its files: what it answers is there at once
        if (PretendDrive.owns(l.mine) && PretendSocialLink(pretend, l.mine, l.theirs).turn()) link()?.let { exchange(it) }
    }

    /**
     * The connection is gone from the data and nobody said that it ended: a Lifora older than it erased everything or brought back a backup. Nothing else knows the file any more,
     * so this device empties it. False: not now, it stays [kept] and is tried again.
     */
    private suspend fun lost(k: Kept): Boolean {
        _file.value = null
        val own = PretendDrive.owns(k.mine)
        val d = (if (own) pretend else drive()) ?: return false
        if (!settled(own)) { store.flush(); if (!settled(own)) return false }
        try {
            val there = runCatching { LiforaJson.parseToJsonElement(d.read(k.mine).decodeToString()) as? JsonObject }.getOrElse { if (it is ApiError) throw it else null }
            if (there?.text("state") != "off") d.write(k.mine, Together.bytes(Together.envelope(k.pair, Together.MINE, "off", store.number)))
        } catch (e: ApiError) { if (e.status != 404 && e.status != 403) throw e } // no longer there, or no longer ours to write
        drop()
        return true
    }
    private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull

    private suspend fun sayOff(l: TogetherLink) {
        val own = PretendDrive.owns(l.mine)
        val d = filesOf(l) ?: return
        if (!settled(own)) { store.flush(); if (!settled(own)) return }
        try { d.write(l.mine, Together.bytes(Together.envelope(l.id, Together.MINE, "off", store.number))) } catch (e: ApiError) { if (e.status != 404) throw e }
        store.update { s -> s.copy(together = s.together.filter { it.id != l.id }, togetherAsks = s.togetherAsks.filter { it.pair != l.id }, togetherDone = s.togetherDone.filter { it.pair != l.id }) }
        store.flush()
    }

    private suspend fun exchange(link: TogetherLink, again: Boolean = true) {
        val own = PretendDrive.owns(link.mine)
        val d = filesOf(link) ?: return
        if (!settled(own)) return
        var step = Step.IDLE; var problem: String? = null

        // without Social Link's file Lifora's own is still kept right: something in it may just have been hidden or switched off
        val there = try { d.look(link.theirs).takeIf { !it.trashed } } catch (e: ApiError) { if (e.status != 404) throw e; null }
        // only a file that was read now, or is still the one that was read, may change anything here: an older one knows less than another device has used already
        var sound = there != null && there.mark == kept.mark && there.mark.isNotEmpty()
        if (there != null && !sound) {
            val bytes = if (there.size > Together.MAX_BYTES) null else d.read(link.theirs)
            when (val r = if (bytes == null) Together.Read.Bad("too large") else withContext(Dispatchers.IO) { Together.read(bytes, link.id) }) {
                is Together.Read.Ok -> when (r.file.state) {
                    "off" -> {
                        _lines.value += "Social Link ended the connection, so Lifora stopped sharing too."
                        store.update { s -> s.copy(together = s.together.map { if (it.id == link.id) it.copy(ending = true) else it }) }
                        store.flush(); drop(); sayOff(link)
                        return
                    }
                    "on" -> { sound = true; _file.value = r.file; keep(kept.copy(mark = there.mark, text = bytes!!.decodeToString())) }
                    else -> {} // it has not said anything yet
                }
                // never taken for an empty file: what was there stays
                Together.Read.Newer -> { step = Step.UPDATE; problem = "Social Link is newer than this Lifora. Update Lifora to see what is new there." }
                else -> { step = Step.PROBLEM; problem = "The file from Social Link could not be read, so Lifora shows what was there before." }
            }
        }

        if (sound) _file.value?.let { f ->
            var lines = emptyList<String>()
            store.update { s -> Together.take(s, f).also { lines = it.lines }.state }
            if (lines.isNotEmpty()) _lines.value += lines
            if (!own) store.flush()
        }
        if (!settled(own)) return // what was carried out must be safe before it is answered

        val now = link() ?: return
        val mine = d.look(now.mine)
        if (mine.trashed) throw LOST()
        if (!settled(own)) return // edited meanwhile: that is saved first, and then this runs again
        val want = Together.build(store.state.value, now, _file.value?.requests.orEmpty(), store.number)
        val say = DriveCopy.hash((want - "basis" - "written").toString())
        if (say != kept.said || mine.mark != kept.myMark || mine.mark.isEmpty()) {
            val is_ = if (mine.size > Together.MAX_BYTES) null else runCatching { LiforaJson.parseToJsonElement(d.read(now.mine).decodeToString()) as? JsonObject }.getOrElse { if (it is ApiError) throw it else null }
            if ((is_?.text("version")?.toLongOrNull() ?: 0) > Together.VERSION) { _status.value = _status.value.copy(step = Step.UPDATE, problem = "A newer Lifora shares this already. Update Lifora on this device too."); return }
            val basis = is_?.text("basis")?.toLongOrNull() ?: 0
            if (!own && again && basis > store.number) {
                // another device knows more than this one
                store.load()
                link()?.let { if (it.id == now.id) exchange(it, again = false) }
                return
            }
            // without Social Link's file of now this device does not know what was asked: the answers of another one stay
            val full = if (!sound && is_?.get("answers") is JsonArray) JsonObject(want + ("answers" to is_.getValue("answers"))) else want
            val bytes = Together.bytes(full)
            if (bytes.size > Together.MAX_BYTES || Together.tooMuch(want)) throw ApiError(413, "There is too much to share for one file. Switch something off below.")
            val mark = if (is_ != null && Together.same(is_, full)) mine.mark else { _status.value = _status.value.copy(step = Step.WORKING); d.write(now.mine, bytes) }
            keep(kept.copy(myMark = mark, said = say))
        }
        if (there == null) throw LOST()
        _status.value = Status(step, problem, Instant.now().toString())
    }

    /** What the person lets Lifora share. */
    data class Share(val people: Boolean = true, val tasks: Boolean = true, val money: Boolean = true)
    private fun made(pair: String, f: SharedFiles.Made, s: Share) = TogetherLink(pair, f.mine, f.theirs, s.people, s.tasks, s.money, Instant.now().toString())

    /** The person starts here: makes the folder and both files. Throws [ApiError]. */
    suspend fun start(share: Share, pretending: Boolean = false) = mutex.withLock {
        val d = ready(pretending) ?: return@withLock
        val pair = Ids.uid()
        val files = d.make(Together.bytes(Together.envelope(pair, Together.MINE, "new", 0)), Together.bytes(Together.envelope(pair, Together.THEIRS, "new", 0)))
        connect(made(pair, files, share))
    }

    /** The person started in Social Link and picked its two files ([ids], in any order) on Google's page. Throws [ApiError]; then nothing has changed. */
    suspend fun join(ids: List<String>, share: Share) = mutex.withLock {
        val d = ready(false) ?: return@withLock
        val read = ids.distinct().take(MOST_PICKED).map { id -> id to d.look(id).let { l -> if (!l.own) throw ApiError(403, "These files belong to somebody else. Social Link makes its files in your own Google Drive.") else if (l.size > Together.MAX_BYTES) Together.Read.Bad("too large") else d.read(id).let { b -> withContext(Dispatchers.IO) { Together.read(b, null) } } } }
        if (read.any { it.second == Together.Read.Newer }) throw ApiError(400, "Social Link is newer than this Lifora. Update Lifora first.")
        val theirs = read.firstOrNull { it.second is Together.Read.Ok }
        val mine = read.firstOrNull { it.second is Together.Read.Own }
        if (theirs == null && mine == null) throw ApiError(400, "These are not the two files of Social Link. Pick ${Together.THEIR_FILE} and ${Together.MY_FILE}.")
        if (theirs == null) throw ApiError(400, "${Together.THEIR_FILE} is missing. Pick both files.")
        if (mine == null) throw ApiError(400, "${Together.MY_FILE} is missing. Pick both files.")
        val f = (theirs.second as Together.Read.Ok).file; val o = mine.second as Together.Read.Own
        if (f.pair != o.pair) throw ApiError(400, "These two files do not belong together. Pick both from the same folder.")
        if (f.state == "off" || o.state == "off" || store.state.value.together.any { it.id == f.pair }) throw ApiError(400, "This connection has ended. Start a new one.")
        connect(made(f.pair, SharedFiles.Made(mine.first, theirs.first), share))
    }

    /** Null when there is a connection already. */
    private suspend fun ready(pretending: Boolean): SharedFiles? {
        if (!Together.on) return null
        val d = if (pretending) pretend else drive() ?: throw ApiError.signIn()
        if (!pretending) { store.load(); if (!store.flush() || store.status.value != SyncStatus.SAVED) throw ApiError(0, store.problem.value ?: "Your data is not in Google Drive yet. Please try again in a moment.") }
        return if (link() != null) null else d
    }

    private suspend fun connect(l: TogetherLink) {
        store.update { it.copy(together = it.together + l) }
        if (!PretendDrive.owns(l.mine)) store.flush()
        attempt { opened = true; step() }
    }

    /** Ends the connection; [forget] also unties its people from Lifora's own entries. False: Lifora's file could not be emptied yet; every later run tries again. The permission at Google stays: taking it back would sign Lifora out everywhere. */
    suspend fun disconnect(forget: Boolean): Boolean {
        store.update { Together.end(it).let { s -> if (forget) Together.forget(s) else s } }
        mutex.withLock { attempt { if (store.state.value.together.any { !PretendDrive.owns(it.mine) }) store.flush(); step() } }
        return store.state.value.together.none { it.ending == true }
    }

    /** Plays Social Link, for a pretend connection only. */
    suspend fun play(what: suspend PretendSocialLink.() -> Boolean): Boolean = mutex.withLock {
        val l = link()?.takeIf { PretendDrive.owns(it.mine) } ?: return@withLock false
        PretendSocialLink(pretend, l.mine, l.theirs).what().also { attempt { step() } }
    }

    companion object {
        private const val MOST_PICKED = 10
        private fun LOST() = ApiError(404, "A shared file is no longer in Google Drive.")
        fun pretending(s: State) = Together.link(s)?.let { PretendDrive.owns(it.mine) } == true
    }
}
