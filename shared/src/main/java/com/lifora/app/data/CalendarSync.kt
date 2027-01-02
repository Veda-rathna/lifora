package com.lifora.app.data

import com.lifora.app.domain.CalendarIn
import com.lifora.app.domain.CalendarOut
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Edition
import com.lifora.app.model.GoogleCalendar
import com.lifora.app.model.State
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant

/**
 * Writes the person's plans into a calendar of their own, "Lifora", in their Google Calendar. For those Lifora is right and Google shows it.
 * What somebody else puts into that calendar is only offered ([offers]); when the person takes it over as a task, Lifora's own event takes its place.
 *
 * What keeps an accident small and easy to undo (docs/GOOGLE_CALENDAR.md):
 *  - everything goes into calendars that Lifora made; Google does not let it touch any other;
 *  - nothing is sent before the person has seen how much it is and said yes, and more than [BULK] new events at once ask again;
 *  - [remove] takes all of it away. That wish is kept with the data until Google has done it, also when there is no connection now.
 *
 * There is no list of what was sent: each run compares what should be there with what is there, so a lost answer or two devices at once do no harm.
 * Use it from the main thread only, like [StateStore].
 */
class CalendarSync(private val store: StateStore, private val api: GoogleCalendarApi, private val rings: GoogleRings? = null) {
    enum class Step { IDLE, WORKING, REMOVING, SIGN_IN, PROBLEM }

    /**
     * @property events how many events of Lifora are in Google; null until looked up
     * @property waiting new events that wait for the person's yes
     * @property refused events Google did not take
     */
    data class Status(val step: Step = Step.IDLE, val events: Int? = null, val waiting: Int = 0, val done: Int = 0, val total: Int = 0, val refused: Int = 0, val problem: String? = null, val at: String? = null)

    /** What [remove] did. [own]: events the person had put into the Lifora calendar themselves; it stays, with only those. */
    data class Removed(val events: Int, val own: Int)

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()
    private val _offers = MutableStateFlow<List<CalendarIn.Offer>>(emptyList())
    /** Events of somebody else, as Google had them last. Show only [CalendarIn.open] of them. */
    val offers: StateFlow<List<CalendarIn.Offer>> = _offers.asStateFlow()
    private val mutex = Mutex()

    /** What was written last and when: nothing is asked of Google while nothing changed. */
    private var written: Pair<Any, Long>? = null
    /** The person said yes to a large number and it is not finished yet. */
    private var allowed = false

    /** Brings Google in step with the data. Does nothing while another run is busy or edits are not saved in Drive yet: another device could know better. */
    suspend fun run() {
        if (!mutex.tryLock()) return
        try { attempt { clean(); if (store.status.value == SyncStatus.SAVED && store.pending.value == 0) write() } } finally { mutex.unlock() }
    }

    /** Makes the calendar and fills it; the person has seen what will go there. Throws [ApiError]. */
    suspend fun turnOn(days: Boolean, bills: Boolean, zone: String) = mutex.withLock {
        attempt(tell = true) {
            store.load() // another device may have done it meanwhile
            clean()
            if (active(store.state.value) == null) {
                val c = GoogleCalendar(api.create(CalendarOut.NAME, CalendarOut.ABOUT, zone), on = false, live = true, days = days, bills = bills, zone = zone)
                store.update { it.copy(googleCalendars = it.googleCalendars + c) }
            }
            set { it.keep(true).copy(days = days, bills = bills) }
            allowed = true
            store.flush()
            write()
        }
    }

    /** "Add them": yes to the events that wait. Throws [ApiError]. */
    suspend fun allow() = mutex.withLock { attempt(tell = true) { allowed = true; store.flush(); write() } }

    /** Tries again after trouble, or looks for new events now, without saying yes to anything new. Throws [ApiError]. */
    suspend fun retry() = mutex.withLock { attempt(tell = true) { written = null; store.load(); clean(); if (store.pending.value == 0) write() } }

    /** Changes the choices for the calendar in use; the next [run] carries them out. */
    fun set(f: (GoogleCalendar) -> GoogleCalendar) {
        val id = active(store.state.value)?.id ?: return
        store.update { s -> s.copy(googleCalendars = s.googleCalendars.map { if (it.id == id) f(it) else it }) }
    }

    /** The person does not want this event as a task, or takes that back. It stays in Google. */
    fun leave(event: String, yes: Boolean = true) = set { it.copy(left = it.left.orEmpty().let { l -> if (yes) l + (event to 1) else l - event }) }

    /** Takes everything Lifora put there out of Google Calendar. Nothing in Lifora changes. Throws [ApiError]; it is then tried again with every [run]. */
    suspend fun remove(): Removed {
        store.update(::removeAll) // a run that is busy sees this and stops
        return mutex.withLock {
            attempt(tell = true) {
                store.flush() // tells the other devices first
                clean()
            }
        } ?: Removed(0, 0)
    }

    /** [tell]: the person waits for the answer, so it is also thrown. */
    private suspend fun <T> attempt(tell: Boolean = false, f: suspend () -> T): T? =
        try { f() } catch (e: ApiError) {
            written = null
            _status.value = _status.value.copy(step = if (e.status == ApiError.SIGN_IN) Step.SIGN_IN else Step.PROBLEM, problem = e.message)
            if (tell) throw e
            null
        }

    private suspend fun clean(): Removed {
        // two devices that both made one: the first stays
        val use = active(store.state.value)
        if (store.state.value.googleCalendars.any { it.remove != true && it.id != use?.id })
            store.update { s -> s.copy(googleCalendars = s.googleCalendars.map { if (it.id == use?.id) it else it.keep(false).copy(remove = true) }) }
        var events = 0; var own = 0
        for (c in store.state.value.googleCalendars.filter { it.remove == true }) {
            _status.value = Status(Step.REMOVING)
            val there = try { api.list(c.id) } catch (e: ApiError) { if (e.status == GoogleCalendarApi.GONE) emptyList() else throw e }
            val (mine, theirs) = there.partition { it.key != null }
            if (theirs.isEmpty()) api.delete(c.id) else for (e in mine) api.remove(c.id, e.id)
            events += mine.size; own += theirs.size
            store.update { s -> s.copy(googleCalendars = s.googleCalendars.filter { it.id != c.id }) }
            written = null; allowed = false
            _status.value = Status()
        }
        return Removed(events, own)
    }

    private suspend fun write() {
        var c = active(store.state.value) ?: return
        if (!store.readable) return
        if (!c.running) { _status.value = _status.value.copy(step = Step.IDLE, waiting = 0, problem = null); return }
        // without hidden tasks: what is hidden in Lifora is not shown in Google either
        val want = CalendarOut.events(store.seen.value, c, Dates.today())
        // only what is safe in Drive may take the place of somebody else's event. Taken together with [want]: what is added while this runs waits for the next one
        val saved = if (store.status.value == SyncStatus.SAVED && store.pending.value == 0) store.state.value.tasks.mapTo(HashSet()) { it.id } else emptySet()
        val stamp = c to want.map { it.id to it.version }
        if (!allowed && written.let { it != null && it.first == stamp && System.currentTimeMillis() - it.second < LOOK_AGAIN_MS }) return
        try {
            val (mine, theirs) = api.list(c.id).partition { it.key != null }
            val there = mine.associateBy { it.id }
            _offers.value = theirs.mapNotNull { e -> e.body?.let { CalendarIn.read(it, c.zone) }?.let { if (e.uneven) it.copy(odd = true) else it } }.sortedWith(compareBy({ it.date }, { it.time.orEmpty() }, { it.title }))
            // this device can look after the calendar, so versions that do not know its reminders stop; with both at work they would undo each other for ever
            if (c.on || c.live == null) { set { it.keep(it.running) }; c = c.keep(true) }
            // what Google holds, exactly as it should be: only for these may Lifora stay quiet
            val right = want.filter { there[it.id]?.version == it.version }.mapTo(HashSet()) { it.id }
            fun tell() { rings?.holds(c.id, want.filter { it.time != null && it.id in right }.associate { it.key to it.version }) }
            tell()
            val ids = want.mapTo(HashSet()) { it.id }
            val old = there.keys.filter { it !in ids }
            val new = want.filter { it.id !in there }
            val hold = !allowed && new.size > BULK
            val put = want.filter { e -> there[e.id].let { if (it == null) !hold else it.version != e.version } }
            var count = there.size; var done = 0; var refused = 0
            fun show(step: Step) { _status.value = Status(step, count, if (hold) new.size else 0, done, old.size + put.size, refused, at = Instant.now().toString()) }
            /** Paused or taken away while this runs. */
            fun stopped() = active(store.state.value).let { it?.id != c.id || !it.running }
            if (old.isNotEmpty() || put.isNotEmpty()) show(Step.WORKING)
            for (id in old) { if (stopped()) return; api.remove(c.id, id); count--; done++; show(Step.WORKING) }
            for (e in put) {
                if (stopped()) return
                val known = e.id in there
                // one event Google does not like must not hold up the others
                try { api.put(c.id, e.id, e.body, known); right += e.id; if (!known) count++ } catch (x: ApiError) { if (x.status != 400) { tell(); throw x }; refused++ }
                done++; show(Step.WORKING)
            }
            // taken over as a task: the other event goes, but never before Lifora's own one is there
            tell()
            allowed = false
            for (e in theirs) {
                // the id also says what was in the event: one that was changed since is not the one that was taken over
                val task = e.body?.let(CalendarIn::taskId) ?: continue
                if (e.uneven || task !in saved || store.state.value.tasks.none { it.id == task } || CalendarOut.idOf("task:$task").let { it in ids && it !in right }) continue
                if (stopped()) return
                // one that Google keeps, or that was changed this moment, must not hold up the rest
                try { api.remove(c.id, e.id, (e.body["etag"] as? JsonPrimitive)?.content) } catch (x: ApiError) { if (x.status !in KEPT) throw x; continue }
                _offers.value = _offers.value.filter { it.id != e.id }
            }
            written = (c to stamp.second) to System.currentTimeMillis()
            show(Step.IDLE)
        } catch (e: ApiError) {
            if (e.status != GoogleCalendarApi.GONE || api.exists(c.id)) throw e
            // the person deleted the calendar in Google: that is a no, so it is not made again
            store.update { s -> s.copy(googleCalendars = s.googleCalendars.filter { it.id != c.id }) }
            allowed = false
            _status.value = Status(problem = "The Lifora calendar was deleted in Google, so Lifora stopped adding to it.")
        }
    }

    companion object {
        /** More new events than this at once wait for a yes: a plan was imported or a backup restored, perhaps by mistake. */
        const val BULK = 20
        /** How long Google is believed to be unchanged. */
        private val KEPT = setOf(400, 403, GoogleCalendarApi.CHANGED)
        private const val LOOK_AGAIN_MS = 5 * 60_000L

        /** The calendar in use; the same one on every device. */
        fun active(s: State): GoogleCalendar? = (if (Edition.googleCalendar) s.googleCalendars else emptyList()).filter { it.remove != true }.minByOrNull { it.id }

        fun removeAll(s: State): State = s.copy(googleCalendars = s.googleCalendars.map { it.keep(false).copy(remove = true) })
    }
}
