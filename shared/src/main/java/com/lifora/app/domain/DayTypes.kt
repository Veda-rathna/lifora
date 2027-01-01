package com.lifora.app.domain

import com.lifora.app.model.Anchor
import com.lifora.app.model.DayMark
import com.lifora.app.model.DayTask
import com.lifora.app.model.DayType
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus

/**
 * Kinds of days, such as "College day" and "Free day", and which date is which ([State.days]). Giving a date a type adds the type's own tasks to it and leaves the repeating tasks out
 * that do not belong there; taking the type away puts both back. What was done or changed by hand stays. Days that are over are never touched.
 */
object DayTypes {
    /** In front of [Block.taskId] for the hours a day is taken by its type. Nothing can be planned there, and it is no task. */
    const val BUSY_BLOCK = "daytype:"
    private const val MADE = "day-"

    /** The same on every device, so a date given a type on two of them does not get its tasks twice. */
    private fun madeId(date: String, d: DayTask) = "$MADE$date-${d.id}"

    fun find(st: State, id: String?): DayType? = if (id.isNullOrEmpty()) null else st.dayTypes.find { it.id == id }
    fun on(st: State, date: String): DayType? = st.days.find { it.id == date }?.let { find(st, it.type) }

    /** [date] becomes a day of the type [typeId]; null = a usual day. */
    fun set(st: State, date: String, typeId: String?, ref: String = Dates.today()): State =
        if (date < ref || on(st, date)?.id == typeId) st else put(clear(st, date), date, find(st, typeId), emptySet(), ref)

    /** Tasks of [date] the person deleted: they do not come back when the type changes. */
    private fun gone(st: State, date: String): Set<String> {
        val have = st.tasks.mapTo(HashSet()) { it.id }
        return st.days.find { it.id == date }?.made?.keys.orEmpty().filterTo(HashSet()) { it !in have }
    }

    private fun put(st: State, date: String, type: DayType?, gone: Set<String>, ref: String): State {
        if (type == null) return st
        val have = st.tasks.mapTo(HashSet()) { it.id }
        val new = type.tasks.map { d -> Task(id = madeId(date, d), title = d.title, dueDate = date, dueTime = d.time, durationMin = d.durationMin, reminders = st.settings.taskReminders, createdAt = ref) }
        val out = HashMap<String, Int>()
        val tasks = st.tasks.map { t -> if (type.leaveOut?.containsKey(t.id) == true && canLeave(t) && OneDate.can(t, date)) { out[t.id] = 1; OneDate.hide(t, date) } else t }
        val mark = DayMark(date, type.id, made = new.associate { it.id to 1 }.ifEmpty { null }, left = out.ifEmpty { null })
        // one in the bin is not made anew: the copy there would be lost
        val away = if (st.bin.isEmpty()) emptySet() else st.bin.flatMapTo(HashSet()) { Bin.ids(it) }
        return st.copy(tasks = new.filter { it.id !in have && it.id !in gone && it.id !in away } + tasks, days = (st.days.filter { it.id != date } + mark).sortedBy { it.id })
    }

    private fun clear(st: State, date: String): State {
        val mark = st.days.find { it.id == date } ?: return st
        val own = find(st, mark.type)?.tasks.orEmpty().associateBy { madeId(date, it) }
        fun untouched(t: Task): Boolean {
            val d = own[t.id]
            return t.status == TaskStatus.ACTIVE && t.dueDate == date && t.history.isEmpty() && t.recurrence == null && t.notes.isNullOrEmpty() && t.steps.isNullOrEmpty() &&
                (d == null || t.title == d.title && t.dueTime == d.time && t.durationMin == d.durationMin)
        }
        return st.copy(
            tasks = st.tasks.filter { mark.made?.containsKey(it.id) != true || !untouched(it) }.map { if (mark.left?.containsKey(it.id) == true) OneDate.show(it, date) else it },
            days = st.days.filter { it.id != date },
        )
    }

    /**
     * The repeating tasks in [ids] are back from the bin ([Bin]); [left] are the dates a type had taken out of them before, each with the task. Types were given and taken away
     * meanwhile: what a date no longer leaves out comes again, and what it does now goes.
     */
    fun back(st: State, ids: Set<String>, left: List<Pair<String, String>>): State {
        if (st.tasks.none { it.id in ids && it.recurrence != null }) return st
        val days = st.days.associateByTo(LinkedHashMap()) { it.id }
        val tasks = st.tasks.map { t ->
            if (t.id !in ids || t.recurrence == null) return@map t
            val out = left.filter { (date, id) -> id == t.id && days[date]?.left?.containsKey(id) != true }.sortedByDescending { it.first }.fold(t) { x, (date, _) -> OneDate.show(x, date) }
            days.values.toList().filter { m -> m.left?.containsKey(t.id) != true && find(st, m.type)?.leaveOut?.containsKey(t.id) == true }.fold(out) { x, m ->
                if (!canLeave(x) || !OneDate.can(x, m.id)) x else OneDate.hide(x, m.id).also { days[m.id] = m.copy(left = m.left.orEmpty() + (t.id to 1)) }
            }
        }
        return st.copy(tasks = tasks, days = days.values.toList())
    }

    private fun coming(st: State, id: String, ref: String) = st.days.filter { it.type == id && it.id >= ref }.map { it.id }

    /** Adds [type] or saves what changed in it, also on the dates still to come that have it. */
    fun save(st: State, type: DayType, ref: String = Dates.today()): State {
        if (st.dayTypes.none { it.id == type.id }) return st.copy(dayTypes = st.dayTypes + type)
        val dates = coming(st, type.id, ref)
        val gone = dates.associateWith { gone(st, it) }
        val bare = dates.fold(st) { s, d -> clear(s, d) }
        return dates.fold(bare.copy(dayTypes = bare.dayTypes.map { if (it.id == type.id) type else it })) { s, d -> put(s, d, type, gone.getValue(d), ref) }
    }

    /** Without [id]; the dates still to come that had it are usual days again. */
    fun remove(st: State, id: String, ref: String = Dates.today()): State {
        val bare = coming(st, id, ref).fold(st) { s, d -> clear(s, d) }
        return bare.copy(dayTypes = bare.dayTypes.filter { it.id != id }, days = bare.days.filter { it.type != id })
    }

    /** Whether a type can leave [t] out. What repeats after it was done has no dates of its own, only a next one. */
    fun canLeave(t: Task): Boolean = t.status == TaskStatus.ACTIVE && t.recurrence?.anchor == Anchor.SCHEDULE && !t.dueDate.isNullOrEmpty()

    /** The minutes of [date] to plan tasks in, or null for none. [start], [end] and [workDays] are the usual ones, which a type can change. */
    fun hours(st: State, date: String, start: Int, end: Int, workDays: List<Int>?): Pair<Int, Int>? {
        val type = on(st, date)
        if (type?.noPlan == true) return null
        val own = type?.planFrom != null && type.planTo != null
        if (!own && !workDays.isNullOrEmpty() && ScheduleRules.weekday(date) !in workDays) return null
        return if (own) ScheduleRules.toMin(type!!.planFrom!!) to ScheduleRules.toMin(type.planTo!!) else start to end
    }

    private fun busy(t: DayType): Pair<Int, Int>? = if (t.busyFrom.isNullOrEmpty() || t.busyTo.isNullOrEmpty()) null else (ScheduleRules.toMin(t.busyFrom) to ScheduleRules.toMin(t.busyTo)).takeIf { it.second > it.first }

    fun blocks(st: State, from: String, to: String): List<Block> = st.days.filter { it.id in from..to }.mapNotNull { m ->
        val t = find(st, m.type) ?: return@mapNotNull null
        busy(t)?.let { (a, b) -> Block(BUSY_BLOCK + t.id, t.name, m.id, a, b) }
    }

    /** A day's own tasks belong in its busy hours ("Bus 6:00"), so they are no clash with them. */
    fun belongs(a: Block, b: Block): Boolean = a.taskId.startsWith(MADE) && b.taskId.startsWith(BUSY_BLOCK) || b.taskId.startsWith(MADE) && a.taskId.startsWith(BUSY_BLOCK)

    /** "Busy 6 AM to 5 PM · 2 tasks · leaves out 1": what a type does. */
    fun summary(st: State, t: DayType): String = listOfNotNull(
        busy(t)?.let { "Busy ${ScheduleRules.niceTime(t.busyFrom!!)} to ${ScheduleRules.niceTime(t.busyTo!!)}" },
        if (t.noPlan == true) "No planning" else if (t.planFrom != null && t.planTo != null) "Plans ${ScheduleRules.niceTime(t.planFrom)} to ${ScheduleRules.niceTime(t.planTo)}" else null,
        t.tasks.size.takeIf { it > 0 }?.let { "$it task${if (it == 1) "" else "s"}" },
        st.tasks.count { t.leaveOut?.containsKey(it.id) == true && canLeave(it) }.takeIf { it > 0 }?.let { "leaves out $it" },
    ).joinToString(" \u00b7 ").ifEmpty { "Only a name" }

    /** The types between [from] and [to] as the calendar shows them, one for a day. */
    fun events(st: State, from: String, to: String): List<CalendarRules.CalEvent> = st.days.filter { it.id in from..to }.mapNotNull { m ->
        val t = find(st, m.type) ?: return@mapNotNull null
        CalendarRules.CalEvent("day:${m.id}", "day", m.id, t.name, m.id, color = t.color, status = "none", recurring = false, detail = summary(st, t))
    }
}
