package com.lifora.app.assist

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.lifora.app.core.LiforaJson
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.domain.Bin
import com.lifora.app.domain.Ids
import com.lifora.app.model.State
import com.lifora.app.notify.SystemNotes
import com.lifora.app.platform.moveOver
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.Ask
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.util.concurrent.Semaphore

/** The assistants that can be connected. [key] is kept on this computer: never rename it. [app] is what the person has to have, [site] where they get it. */
enum class Assistant(val key: String, val label: String, val app: String, val about: String, val site: String) {
    CLAUDE("claude", "Claude", "Claude", "The Claude app for computers", "https://claude.ai/download"),
    CHATGPT("chatgpt", "ChatGPT", "ChatGPT", "The ChatGPT app for computers", "https://chatgpt.com/download"),
    GEMINI("gemini", "Gemini", "Google Antigravity", "Through Google Antigravity, Google's app for computers", "https://antigravity.google/download"),
    GROK("grok", "Grok", "Grok Bot", "The Grok Bot app for computers, with a paid plan", "https://grok.com/product/download"),
}

/** One thing in the data that an assistant changed: what it was ([before], null when it was added) and what it became. [list] is its name in the data. */
@Serializable
data class Part(val list: String, val id: String, val before: JsonObject? = null, val after: JsonObject? = null)

/**
 * One line of "What they did". [undone] says how taking it back ended. What was deleted is not in [parts] but in the bin, as the entry [bin]; [gone] counts it, [ids] says which, and
 * [asked] says that the person agreed to it first.
 */
@Serializable
data class Did(val id: String, val at: Long, val who: String, val what: String, val names: List<String> = emptyList(), val times: Int = 1, val parts: List<Part> = emptyList(), val undone: String? = null,
               val bin: String? = null, val gone: Int = 0, val asked: Boolean = false, val ids: Set<String> = emptySet()) {
    val app get() = Assistant.entries.find { it.key == who }
}

/**
 * AI assistants that use Lifora on this computer (docs/ASSISTANTS.md): who may, what they may, the open [Door], and the list of what they did. Off until the
 * person turns it on. Everything here is kept for this computer only. Use it from the main thread, except [answer].
 */
object Assistants {
    var on by mutableStateOf(false)
        private set
    var allowed by mutableStateOf(Allowed())
        private set
    /** [met]: the assistant has started its side of the connection once, so it works. */
    class Link(val hash: String, val since: Long, val used: Long?, val met: Boolean = false)
    val links = mutableStateMapOf<Assistant, Link>()
    /** Newest first. */
    val log = mutableStateListOf<Did>()

    private var app: AppController? = null
    private var door: ServerSocket? = null
    private var dir: File? = null

    /** More changes than this in a minute wait for the person. */
    const val FREELY = 10
    /** More deletes than this in an hour wait for the person, each time. */
    const val FEW = 3
    const val WAIT_MS = 45_000L
    private const val MINUTE = 60_000L
    private const val KEEP_DAYS = 30
    private const val KEEP_MOST = 500
    /** For tests. */
    internal var clock: () -> Long = System::currentTimeMillis
    internal var wait = WAIT_MS
    /** The other apps' settings; a test gives it a home of its own. */
    internal var apps: (File) -> AssistApps = { AssistApps(it) }

    private const val ON = "assist.on"
    private const val TASKS = "assist.tasks"
    private const val ADD = "assist.addMoney"
    private const val SEE = "assist.seeMoney"
    private const val DELETE = "assist.delete"
    private fun link(a: Assistant) = "assist.link.${a.key}"

    /* ---------- on and off ---------- */

    /** The person's data is open. */
    fun attach(app: AppController, dir: File) {
        this.app = app; this.dir = dir
        val p = app.prefs
        on = p.get(ON) == "1"
        allowed = Allowed(tasks = p.get(TASKS) != "0", addMoney = p.get(ADD) == "1", seeMoney = p.get(SEE) == "1", delete = p.get(DELETE) == "1")
        links.clear()
        for (a in Assistant.entries) p.get(link(a))?.split(' ')?.takeIf { it.size >= 2 }?.let { links[a] = Link(it[0], it[1].toLongOrNull() ?: 0, it.getOrNull(2)?.toLongOrNull()?.takeIf { n -> n > 0 }, it.size > 2) }
        runCatching { apps(dir).tidy() }
        recent.clear(); asked.clear(); okUntil.clear(); noUntil.clear(); wishes.clear(); refused.clear()
        log.clear(); log.addAll(read()); prune()
        app.session.onGone = { out -> if (out) forget() else clearLog() }
        door()
    }

    fun detach(app: AppController) { if (this.app === app) { shut(); this.app = null } }

    fun turn(on: Boolean) { this.on = on; app?.prefs?.set(ON, if (on) "1" else null); door() }
    fun allow(a: Allowed) {
        allowed = a
        app?.prefs?.run { set(TASKS, if (a.tasks) null else "0"); set(ADD, if (a.addMoney) "1" else null); set(SEE, if (a.seeMoney) "1" else null); set(DELETE, if (a.delete) "1" else null) }
    }

    /** A new key for [a]; the one before stops working. Only its fingerprint is kept here, so the key itself stands nowhere but in the assistant's own settings. */
    fun newKey(a: Assistant): String {
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }.let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        keep(a, Link(hash(key), clock(), null))
        if (!on) turn(true) else door()
        return key
    }
    fun drop(a: Assistant) { links.remove(a); okUntil.remove(a); noUntil.remove(a); wishes.remove(a); app?.prefs?.set(link(a), null); door() }
    private fun keep(a: Assistant, l: Link) { links[a] = l; app?.prefs?.set(link(a), listOfNotNull(l.hash, l.since, (l.used ?: 0L).takeIf { l.met }).joinToString(" ")) }
    private fun hash(key: String) = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Signed out: the next person starts with nothing connected. */
    private fun forget() {
        for (a in Assistant.entries) { runCatching { dir?.let { apps(it).remove(a) } }; drop(a) }
        allow(Allowed()); turn(false); clearLog()
    }

    /* ---------- the door ---------- */

    private fun door() {
        val dir = dir
        if (!on || links.isEmpty() || dir == null) return shut()
        if (door != null) return
        val d = runCatching { ServerSocket(0, 8, Door.HERE) }.getOrNull() ?: return
        val word = UUID.randomUUID().toString()
        dir.mkdirs(); Door.note(dir).writeText("${d.localPort} $word")
        door = d
        val room = Semaphore(12)
        Thread({
            while (!d.isClosed) runCatching {
                val s = d.accept()
                if (!room.tryAcquire()) s.close()
                else Thread({ try { runCatching { s.use { serve(it, word) } } } finally { room.release() } }, "assistant").apply { isDaemon = true }.start()
            }
        }, "assistant door").apply { isDaemon = true }.start()
    }
    private fun shut() { door?.let { d -> runCatching { d.close() }; dir?.let { Door.note(it).delete() } }; door = null }

    private fun serve(s: Socket, word: String) {
        s.soTimeout = 5_000
        val o = s.getOutputStream()
        o.write("$word\n".toByteArray()); o.flush()
        val line = StringBuilder()
        val r = s.getInputStream().bufferedReader()
        while (true) { val c = r.read(); if (c < 0) return; if (c == '\n'.code) break; if (line.length >= Door.LONGEST) return; line.append(c.toChar()) }
        val m = Json.parseToJsonElement(line.toString()) as JsonObject
        fun text(k: String) = (m[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val (text, bad) = answer(text("key"), text("tool"), m["args"] as? JsonObject ?: JsonObject(emptyMap()))
        o.write((buildJsonObject { put("text", text); put("error", bad) }.toString() + "\n").toByteArray()); o.flush()
    }

    /** Does one action for the assistant with this [key]; from any thread but the main one. */
    fun answer(key: String, tool: String, args: JsonObject): Pair<String, Boolean> = runBlocking {
        withContext(Dispatchers.Main) {
            if (tool == HELLO) meet(key).let { "" to false }
            else try { act(key, tool, args) to false } catch (e: AssistError) { e.message.orEmpty() to true } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { "Lifora could not do this. Nothing was changed." to true }
        }
    }

    /** An assistant started its side: the page can say that it is connected. It is told nothing, so this may also happen while Lifora is locked. */
    private fun meet(key: String) { val (a, l) = linkOf(key) ?: return; if (!l.met) keep(a, Link(l.hash, l.since, l.used, true)) }
    const val HELLO = "hello"

    private fun linkOf(key: String): Map.Entry<Assistant, Link>? { val h = hash(key).toByteArray(); return links.entries.find { MessageDigest.isEqual(it.value.hash.toByteArray(), h) } }

    /* ---------- one action ---------- */

    /** Changes of the last minute, by when. */
    private val recent = ArrayDeque<Pair<Long, Int>>()
    private val asked = HashMap<Assistant, Deferred<Boolean>>()
    private val okUntil = HashMap<Assistant, Long>()
    private val noUntil = HashMap<Assistant, Long>()

    /** Who is calling and whether it may do this now. */
    private fun check(key: String, tool: AssistTool): Pair<Assistant, AppController> {
        val who = linkOf(key)?.key ?: throw AssistError("This connection was removed in Lifora. The person can connect again in Lifora: Settings, AI assistants.")
        if (AppLock.locked) throw AssistError("Lifora is locked. Ask the person to unlock it.")
        if (!on) throw AssistError("AI assistants are off in Lifora. The person can turn them on in Settings, AI assistants.")
        val app = app?.takeIf { it.store.ready.value && it.store.readable } ?: throw AssistError("Lifora is not ready yet. Try again in a moment.")
        if (!tool.need.ok(allowed)) throw AssistError(tool.need.off)
        return who to app
    }

    private suspend fun act(key: String, name: String, args: JsonObject): String {
        val tool = AssistTools.find(name) ?: throw AssistError("Lifora does not know \"$name\".")
        var (who, app) = check(key, tool)
        var out = tool.run(AssistTools.Call(app.state, args, allowed))
        val yes = out.gone.isNotEmpty() && mayDelete(who, app, out)
        if (yes) {
            val (_, again) = check(key, tool)
            val agreed = out.gone
            app = again; out = tool.run(AssistTools.Call(app.state, args, allowed))
            // a plan can have got more tasks since
            if (!agreed.containsAll(out.gone)) throw AssistError("Things changed while the person was asked. Nothing was deleted. Look again, then send it again.")
        } else if (out.gone.isEmpty() && out.count > 0 && !mayNow(who, app, out)) {
            // the person took a moment: things may be different now
            val (_, again) = check(key, tool)
            app = again; out = tool.run(AssistTools.Call(app.state, args, allowed))
        }
        val now = clock()
        keep(who, Link(links.getValue(who).hash, links.getValue(who).since, now, true))
        val before = app.state
        if (out.gone.isNotEmpty()) {
            val entry = Ids.uid()
            app.update { Bin.delete(it, out.gone, entry, java.time.Instant.ofEpochMilli(now).toString(), who.label) }
            recent.addLast(now to out.count)
            val did = Did(Ids.uid(), now, who.key, out.did, out.names.take(20), bin = entry, gone = out.gone.size, asked = yes, ids = out.gone)
            note(did)
            app.toast("${who.label}: ${did.what.replaceFirstChar { it.lowercase() }}") { undo(did.id) }
            return out.text
        }
        if (out.state !== before) {
            app.update { out.state }
            recent.addLast(now to out.count)
        }
        val did = Did(Ids.uid(), now, who.key, out.did, out.names.take(20), parts = if (out.state === before) emptyList() else changed(before.toJson(), app.state.toJson()))
        note(did)
        if (did.parts.isNotEmpty()) app.toast("${who.label}: ${did.what.replaceFirstChar { it.lowercase() }}") { undo(did.id) }
        return out.text
    }

    /** True when the changes may be made at once; false when the person was asked and said yes. Throws when they did not. */
    private suspend fun mayNow(who: Assistant, app: AppController, out: Outcome): Boolean {
        val now = clock()
        while (recent.isNotEmpty() && now - recent.first().first >= MINUTE) recent.removeFirst()
        if (recent.sumOf { it.second } + out.count <= FREELY || now < (okUntil[who] ?: 0)) return true
        if (now < (noUntil[who] ?: 0)) throw AssistError(NO)
        val answer = asked[who]?.takeIf { it.isActive } ?: app.scope.async {
            // one question at a time
            snapshotFlow { app.asking }.first { it == null }
            val names = out.names.take(5).joinToString(", ") { if (it.length > 60) it.take(60) + "\u2026" else it } + if (out.names.size > 5) " and ${out.names.size - 5} more" else ""
            val yes = app.ask(Ask("Let ${who.label} make many changes?", "${if (out.count == 1) "One more waits" else "${out.count} are waiting"}: $names. Allow counts for ten minutes. You can undo every change in Settings, AI assistants.", "Allow", "Do not allow", false))
            if (yes) okUntil[who] = clock() + 10 * MINUTE else noUntil[who] = clock() + MINUTE
            yes
        }.also { asked[who] = it; SystemNotes.show("${who.label} wants to make many changes", "Open Lifora to allow it") }
        val yes = withTimeoutOrNull(wait) { answer.await() } ?: throw AssistError("Lifora is asking the person whether this many changes are all right. Nothing was changed yet. Tell them to press Allow in Lifora, then send the same again.")
        if (!yes) throw AssistError(NO)
        return false
    }

    /** A delete the person is asked about: exactly these things, and a yes is good for one time. */
    private class Wish(val ids: Set<String>, val answer: Deferred<Boolean>, var until: Long = Long.MAX_VALUE)
    private val wishes = HashMap<Assistant, Wish>()
    /** What the person said no to, and when: for an hour none of it goes without a question. */
    private val refused = HashMap<String, Long>()

    /** False when so few may go without a question, true when the person was asked and said yes. Throws when they did not. "Allow" for many changes does not count here. */
    private suspend fun mayDelete(who: Assistant, app: AppController, out: Outcome): Boolean {
        val now = clock()
        while (recent.isNotEmpty() && now - recent.first().first >= MINUTE) recent.removeFirst()
        // before anything may go freely: a no, or a question still open, also holds for a few of the same
        if (now < (noUntil[who] ?: 0)) throw AssistError(NOT_DELETED)
        wishes[who]?.let { if (now >= it.until || it.answer.isCancelled) wishes.remove(who) }
        val open = wishes[who]
        if (open != null && open.ids != out.gone && open.answer.isActive) throw AssistError("Lifora is still asking the person about another delete. Nothing was deleted. Wait for their answer.")
        // what the person agreed to does not count
        val lately = log.filter { it.at > now - 60 * MINUTE && !it.asked }.sumOf { it.gone }
        refused.values.removeAll { it <= now - 60 * MINUTE }
        if (out.gone.none { it in refused } && lately + out.gone.size <= FEW && recent.sumOf { it.second } + out.count <= FREELY) return false
        val wish = open?.takeIf { it.ids == out.gone } ?: Wish(out.gone, app.scope.async {
            snapshotFlow { app.asking }.first { it == null }
            // all of them: a yes is for what the person could read
            val names = out.names.joinToString(", ") { if (it.length > 60) it.take(60) + "\u2026" else it }
            val st = app.state
            val kinds = listOf("plan" to st.plans.count { it.id in out.gone }, "goal" to st.goals.count { it.id in out.gone }, "habit" to st.habits.count { it.id in out.gone }, "task" to st.tasks.count { it.id in out.gone })
                .filter { it.second > 0 }.joinToString(", ") { (k, c) -> "$c $k${if (c == 1) "" else "s"}" }
            val n = if (out.gone.size == 1) "1 item" else "${out.gone.size} items"
            app.ask(Ask("Let ${who.label} delete $n?", "$kinds: $names.\n\nYou can put them back later in Settings, AI assistants.", "Delete $n", "Keep them", true)).also { yes ->
                if (yes) wishes[who]?.until = clock() + 10 * MINUTE else { noUntil[who] = clock() + MINUTE; out.gone.forEach { refused[it] = clock() }; wishes.remove(who) }
            }
        }).also { wishes[who] = it; SystemNotes.show("${who.label} wants to delete ${out.gone.size} items", "Open Lifora to answer") }
        val yes = withTimeoutOrNull(wait) { wish.answer.await() } ?: throw AssistError("Lifora is asking the person whether these may be deleted. Nothing was deleted yet. Tell them to answer in Lifora, then send exactly the same again.")
        if (!yes) throw AssistError(NOT_DELETED)
        if (wishes[who] === wish) wishes.remove(who)
        return true
    }
    private const val NOT_DELETED = "The person did not allow this delete. Nothing was deleted. Ask them what they want before you try again."
    private const val NO = "The person did not allow this many changes. Nothing was changed. Ask them what they want before you try again."

    /* ---------- what they did, and taking it back ---------- */

    private fun items(o: JsonObject, list: String): List<JsonObject> = (o[list] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
    private val JsonObject.id: String? get() = (this["id"] as? JsonPrimitive)?.contentOrNull

    /** Everything with an id that is new, different or gone in [after]. The bin has its own way back ([Bin.restore]). */
    internal fun changed(before: JsonObject, after: JsonObject): List<Part> = (before.keys + after.keys).filter { it != "bin" && (before[it] is JsonArray || after[it] is JsonArray) && after[it] != before[it] }.flatMap { list ->
        val was = items(before, list).associateBy { it.id }; val now = items(after, list).mapTo(HashSet()) { it.id }
        items(after, list).mapNotNull { x -> x.id?.takeIf { was[it] != x }?.let { Part(list, it, was[it], x) } } + was.values.mapNotNull { x -> x.id?.takeIf { it !in now }?.let { Part(list, it, x) } }
    }

    /** [st] without what [parts] did. What the person changed since then stays as they made it; [Pair.second] counts those. */
    internal fun without(st: State, parts: List<Part>): Pair<State, Int> {
        var now = st.toJson(); var kept = 0
        val away = st.bin.flatMapTo(HashSet()) { Bin.ids(it) }
        // a plan or goal goes after what names it, a savings goal after its goal, and tasks after the day they were made for
        for (p in parts.sortedBy { when (it.list) { "days" -> 0; "tasks", "habits", "bucket" -> 1; "savingsGoals" -> 3; else -> 2 } }) {
            val all = items(now, p.list); val x = all.find { it.id == p.id }
            if (p.after == null) {
                // it was taken away; one that is there again is newer
                if (x != null || p.before == null || p.id in away) kept++ else now = JsonObject(now + (p.list to JsonArray(all + p.before)))
                continue
            }
            if (x == null) { if (p.before != null) kept++; continue }
            val next = if (p.before == null) {
                val rest = JsonObject(now + (p.list to JsonArray(all.filter { it.id != p.id })))
                // the id of a day is its date, which stands in many places and names nothing
                if (x != p.after || p.list != "days" && "\"${p.id}\"" in JsonObject(rest - "bin").toString()) { kept++; continue }
                rest
            } else {
                val fields = (p.before.keys + p.after.keys).filter { p.before[it] != p.after[it] }
                val mine = fields.filter { x[it] == p.after[it] }
                if (mine.size < fields.size) kept++
                val back = LinkedHashMap(x).also { m -> for (k in mine) p.before[k].let { v -> if (v == null) m.remove(k) else m[k] = v } }
                JsonObject(now + (p.list to JsonArray(all.map { if (it.id == p.id) JsonObject(back) else it })))
            }
            now = next
        }
        return now.toState() to kept
    }

    /** The ids of the lines that can be taken back. What was deleted can come back as long as it is in the bin of [st]. */
    fun undoable(st: State): Set<String> {
        val bin = Bin.shown(st).map { it.id }.toSet()
        return log.filter { d -> d.undone == null && (d.parts.isNotEmpty() || d.bin in bin) }.map { it.id }.toSet()
    }

    fun undo(id: String): Boolean {
        val app = app ?: return false
        val d = log.find { it.id == id } ?: return false
        val away = Bin.shown(app.state).flatMap { Bin.ids(it) }.toSet()
        if (d.parts.any { it.before != null && it.id in away }) { app.toast("This was deleted later. Put it back first."); return false }
        return undoAll(listOf(id))
    }
    fun undoToday() { val day = day(clock()); undoAll(log.filter { day(it.at) == day }.map { it.id }) }

    /** What [rewind] to just before [d] takes back, the newest first. */
    fun since(d: Did, st: State): List<Did> = log.take(log.indexOfFirst { it.id == d.id } + 1).let { l -> val can = undoable(st); l.filter { it.id in can } }
    /** Takes back [id] and everything assistants did after it. What the person changed stays. */
    fun rewind(id: String): Boolean { val app = app ?: return false; val d = log.find { it.id == id } ?: return false; return undoAll(since(d, app.state).map { it.id }) }
    fun day(at: Long): java.time.LocalDate = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()

    private fun undoAll(ids: List<String>): Boolean {
        val app = app?.takeIf { it.store.readable } ?: return false
        var kept = 0; var n = 0
        for (d in log.filter { it.id in ids }) { // newest first, as they were made one on another
            if (d.id !in undoable(app.state)) continue
            val (st, k) = if (d.bin != null) Bin.restore(app.state, d.bin) to 0 else without(app.state, d.parts)
            app.update { st }
            kept += k; n++
            log[log.indexOfFirst { it.id == d.id }] = d.copy(undone = if (k > 0) "Undone, but what you changed yourself was kept" else "Undone")
        }
        if (n == 0) return false
        write()
        app.toast(if (kept > 0) "Undone. What you changed yourself was kept." else if (n == 1) "Undone" else "$n changes undone")
        return true
    }

    /** What [d] is called in the list: never by the name of something the person hid since. */
    fun words(d: Did, all: State): String {
        val hidden = all.tasks.filter { it.hidden == true }.map { it.id } + all.habits.filter { it.hidden == true }.map { it.id } +
            all.bin.flatMap { b -> b.tasks.filter { it.hidden == true }.map { it.id } + b.habits.filter { it.hidden == true }.map { it.id } }
        return if (d.parts.any { it.id in hidden } || d.ids.any { it in hidden }) Bin.HIDDEN else d.names.take(4).joinToString(", ") + if (d.names.size > 4) " and ${d.names.size - 4} more" else ""
    }

    private fun note(d: Did) {
        val last = log.firstOrNull()
        // looking at the same thing again and again is one line
        if (d.parts.isEmpty() && d.bin == null && last != null && last.parts.isEmpty() && last.bin == null && last.who == d.who && last.what == d.what && day(last.at) == day(d.at)) log[0] = last.copy(at = d.at, times = last.times + 1)
        else log.add(0, d)
        prune(); write()
    }
    private fun prune() { val from = clock() - KEEP_DAYS * 24 * 60 * MINUTE; log.removeAll { it.at < from }; 
        // what was only read goes first: a list full of it must not take the way back along, nor the count of deletes ([FEW])
        while (log.size > KEEP_MOST) log.removeAt(log.indexOfLast { it.parts.isEmpty() && it.bin == null }.takeIf { it >= 0 } ?: log.indexOfLast { it.bin == null }.takeIf { it >= 0 } ?: log.lastIndex)
    }
    private fun clearLog() { log.clear(); file()?.delete() }
    private fun file() = dir?.let { File(it, "assistants.json") }
    private fun read(): List<Did> = file()?.takeIf { it.exists() }?.let { f -> runCatching { LiforaJson.decodeFromString<List<Did>>(f.readText()) }.getOrNull() }.orEmpty()
    private fun write() { val f = file() ?: return; runCatching { val t = File(f.parentFile, "assistants.new"); t.writeText(LiforaJson.encodeToString(log.toList())); moveOver(t, f) } }
}
