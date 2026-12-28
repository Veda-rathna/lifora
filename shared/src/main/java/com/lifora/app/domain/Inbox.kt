package com.lifora.app.domain

import com.lifora.app.model.Recurrence
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.Waiting

/** The headings of the page To do. [list] is the list of [Inbox] its rows behave like; the ones that start [closed] are looked at now and then. */
enum class Todo(val title: String, val list: String, val closed: Boolean = false) {
    SORT("To sort", Inbox.TAB_INBOX), OVERDUE("Overdue", Inbox.TAB_ACTIVE), TODAY("Today", Inbox.TAB_ACTIVE), WEEK("Next 7 days", Inbox.TAB_ACTIVE), LATER("Later", Inbox.TAB_ACTIVE),
    NO_DATE("No date", Inbox.TAB_ACTIVE), WAITING("Waiting", Inbox.TAB_WAITING, closed = true), SOMEDAY("Someday", Inbox.TAB_SOMEDAY, closed = true),
}

/** The inbox and the task list tabs, ported from src/lib/inbox.ts. Tabs are plain strings as on the web. */
object Inbox {
    const val TAB_INBOX = "inbox"; const val TAB_ACTIVE = "active"; const val TAB_WAITING = "waiting"; const val TAB_SOMEDAY = "someday"
    const val TAB_DONE = "done"; const val TAB_ARCHIVED = "archived"; const val TAB_PLANS = "plans"
    val TASK_TABS = listOf(TAB_INBOX, TAB_ACTIVE, TAB_WAITING, TAB_SOMEDAY, TAB_DONE, TAB_ARCHIVED, TAB_PLANS)

    private fun live(t: Task) = t.status == TaskStatus.ACTIVE

    /** Tasks shown on a tab. The Active tab leaves out anything in the inbox, waiting or someday. */
    fun listFor(tab: String, tasks: List<Task>): List<Task> = when (tab) {
        TAB_INBOX -> tasks.filter { live(it) && it.inbox == true }
        TAB_WAITING -> tasks.filter { live(it) && it.waiting != null }
        TAB_SOMEDAY -> tasks.filter { live(it) && it.someday == true }
        TAB_ACTIVE -> tasks.filter { live(it) && it.inbox != true && it.waiting == null && it.someday != true }
        TAB_DONE -> tasks.filter { it.status == TaskStatus.DONE }
        TAB_ARCHIVED -> tasks.filter { it.status == TaskStatus.ARCHIVED }
        else -> emptyList()
    }

    /**
     * To do by its headings, in their order; a heading without tasks is left out and every task stands once. What was put off until a day stands on that day.
     * [tasks] keep the order they come in.
     */
    fun todo(tasks: List<Task>, ref: String = Dates.today()): List<Pair<Todo, List<Task>>> {
        val week = Dates.addDays(ref, 7)
        fun heading(t: Task): Todo? {
            if (!live(t)) return null
            if (t.inbox == true) return Todo.SORT
            if (t.waiting != null) return Todo.WAITING
            if (t.someday == true) return Todo.SOMEDAY
            val off = t.snoozedUntil?.takeIf { it > ref }
            if (off == null && Engine.taskStatus(t, ref) == "overdue") return Todo.OVERDUE
            val day = off ?: t.dueDate?.ifEmpty { null } ?: return Todo.NO_DATE
            return if (day <= ref) Todo.TODAY else if (day <= week) Todo.WEEK else Todo.LATER
        }
        val by = tasks.groupBy(::heading)
        return Todo.entries.mapNotNull { h -> by[h]?.let { h to it } }
    }

    fun inboxCount(tasks: List<Task>): Int = listFor(TAB_INBOX, tasks).size
    fun waitingCount(tasks: List<Task>): Int = listFor(TAB_WAITING, tasks).size

    /** A date was chosen: the task leaves the inbox. */
    fun sortToDate(t: Task, date: String): Task = t.copy(inbox = null, dueDate = date)
    /** Setting an area keeps the task in the inbox. */
    fun setArea(t: Task, areaId: String?): Task = t.copy(areaId = areaId)
    /** Move to Someday and out of the inbox. */
    fun sortToSomeday(t: Task): Task = t.copy(inbox = null, someday = true)
    /** "Done sorting": leave the inbox as it is (no date added). */
    fun doneSorting(t: Task): Task = t.copy(inbox = null)
    /** Undated tasks go back to the Inbox so they get a date; dated ones go back to Active. */
    fun bringBack(t: Task): Task {
        val rest = t.copy(someday = null)
        return if (rest.dueDate.isNullOrEmpty() && rest.recurrence == null) rest.copy(inbox = true) else rest
    }
    /** A task captured with no date at all (and not repeating) lands in the inbox. */
    fun isUndatedCapture(dueDate: String? = null, recurrence: Recurrence? = null): Boolean = dueDate.isNullOrEmpty() && recurrence == null

    /** "Waiting for Ravi since 3 Dec, follow up 10 Dec". `fmt` formats a date. */
    fun waitingLine(w: Waiting, fmt: (String) -> String): String =
        "Waiting for ${w.who.ifEmpty { "someone" }} since ${fmt(w.since)}${if (!w.followUp.isNullOrEmpty()) ", follow up ${fmt(w.followUp)}" else ""}"
}
