package com.lifora.app.ui.shell

import com.lifora.app.domain.Bills
import com.lifora.app.domain.Blocking
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Goals
import com.lifora.app.domain.Habits
import com.lifora.app.domain.Steps
import com.lifora.app.domain.OneDate
import com.lifora.app.domain.TaskFlow
import com.lifora.app.domain.Wishes
import com.lifora.app.model.Completion
import com.lifora.app.model.Habit
import com.lifora.app.model.SubStatus
import com.lifora.app.model.Subscription
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.Wish
import kotlinx.coroutines.launch

/*
 * Everything that can be ticked goes through here, so it always looks the same: the tick fills and a line runs through the
 * name (rows show this while their key is in [AppController.finishing]), then the change is saved and a message offers Undo.
 * Undo puts the thing back exactly as it was.
 */

private fun AppController.putTask(t: Task) = update { st -> st.copy(tasks = st.tasks.map { if (it.id == t.id) t else it }) }

/** What a message about [id] may name: hidden tasks only when it is hidden itself. */
private fun AppController.around(id: String) = if (state.tasks.any { it.id == id && it.hidden == true }) state.tasks else seen.tasks

private fun nextOn(date: String?) = if (date.isNullOrEmpty()) "" else ". Next on ${Dates.nice(date)}"

/** Finishes a task. [key] is what its row looks for in finishing. [now] skips the wait where no row shows it (a pop-up that closed). */
internal fun AppController.finishTask(id: String, date: String = Dates.today(), key: String = id, now: Boolean = false, extra: (Completion) -> Completion = { it }) {
    val save = save@{
        val before = state.tasks
        val old = before.find { it.id == id } ?: return@save
        val new = Engine.completeTask(old, date, extra)
        putTask(new)
        told(before, old, new, "Marked done")
    }
    if (now) save() else finish(key, save)
}

/** The message after [old] became [new], and which tasks that sets free. */
private fun AppController.told(before: List<Task>, old: Task, new: Task, msg: String) {
    val undo = { putTask(old) }
    toast(if (new.status == TaskStatus.ACTIVE) "Done${nextOn(new.dueDate)}" else msg, undo)
    val named = around(old.id).mapTo(HashSet()) { it.id }
    Blocking.notifyDone(before.filter { it.id in named || it.id == old.id }, old.id, { m, u -> toast(m, u) }, undo)
}

/** Finishes a task from a list, after asking when it still waits on another one. */
internal fun AppController.finishAsking(t: Task) = whenFree(t) { finishTask(t.id) }

/** Runs [go] unless [t] waits on an open task and the person says no. */
internal fun AppController.whenFree(t: Task, go: () -> Unit) {
    val w = TaskFlow.openBlockers(t, around(t.id)).firstOrNull()
    if (w == null) go()
    else scope.launch { if (ask("Still waiting", "This task is still waiting on ${w.title}. Mark done anyway?", ok = "Mark done")) go() }
}

/** Takes the tick off a finished step of a goal, however long ago it was set. One that repeats may still count as done, because of the time before: the message then says which day was taken back. */
internal fun AppController.untickGoalStep(id: String) {
    val old = state.tasks.find { it.id == id } ?: return
    val day = Goals.doneOn(old)
    val new = Engine.untick(old)
    putTask(new)
    toast(if (day != null && Goals.stepDone(new)) "${Dates.nice(day)} is no longer ticked" else "Reopened") { putTask(old) }
}

/** Skips one date of a repeating task, the next one when none is named. */
internal fun AppController.skipTask(id: String, date: String? = null) {
    val old = state.tasks.find { it.id == id } ?: return
    val on = date ?: old.dueDate ?: return
    val new = OneDate.skip(old, on)
    putTask(new)
    toast(if (on == old.dueDate) "Skipped${nextOn(new.dueDate)}" else "Skipped ${Dates.nice(on)}") { putTask(old) }
}

/** Puts one date of a repeating task on another day or time; its other dates stay. */
internal fun AppController.moveOneDate(id: String, date: String, to: String, time: String?) {
    val old = state.tasks.find { it.id == id } ?: return
    if (!OneDate.can(old, date)) return
    val (series, single) = OneDate.move(old, date, to, time)
    update { st -> st.copy(tasks = listOfNotNull(single) + st.tasks.map { if (it.id == id) series else it }) }
    toast("Moved to ${Dates.nice(to)}" + if (single != null) nextOn(series.dueDate) else "") {
        update { st -> st.copy(tasks = st.tasks.filter { it.id != single?.id }.map { if (it.id == id) old else it }) }
    }
}

/** Ticks or unticks a step. The last one may finish the whole task: then the task's row is struck out too. */
internal fun AppController.tickStep(taskId: String, stepId: String) {
    val old = state.tasks.find { it.id == taskId } ?: return
    val step = old.steps?.find { it.id == stepId } ?: return
    val finishes = Steps.toggleStep(old, stepId).history.size > old.history.size
    if (finishes) finish(taskId) {
        val before = state.tasks
        val cur = before.find { it.id == taskId } ?: return@finish
        val new = Steps.toggleStep(cur, stepId)
        putTask(new)
        told(before, cur, new, "All steps done, task finished")
    } else {
        putTask(Steps.toggleStep(old, stepId))
        if (!step.done) toast("Step done") { putTask(old) }
    }
}

/** Deletes a task. Undo also lets the tasks that started after it wait for it again. */
internal fun AppController.deleteTask(id: String) {
    val old = state.tasks.find { it.id == id } ?: return
    delete("Task deleted", old.attachments) { st -> st.copy(tasks = Blocking.dropBlocker(st.tasks.filter { it.id != id }, id)) }
}

/** Ticks a wish of the bucket list, or takes the tick off. The goal it became, if any, is left as it is. */
internal fun AppController.tickWish(id: String) {
    val old = state.bucket.find { it.id == id } ?: return
    fun put(w: Wish) = update { st -> st.copy(bucket = st.bucket.map { if (it.id == id) w else it }) }
    if (!old.doneAt.isNullOrEmpty()) { put(Wishes.tick(old, false)); toast("Back on your bucket list") { put(old) } }
    else finish(id) {
        val cur = state.bucket.find { it.id == id } ?: return@finish
        put(Wishes.tick(cur, true)); toast("Done. One off your bucket list.") { put(cur) }
    }
}

/** Plans a wish for this year, or puts it back to someday. */
internal fun AppController.planWish(id: String, now: Boolean) {
    val old = state.bucket.find { it.id == id } ?: return
    fun put(w: Wish) = update { st -> st.copy(bucket = st.bucket.map { if (it.id == id) w else it }) }
    put(Wishes.plan(old, now)); toast(if (now) "Planned for this year" else "Moved to Someday") { put(old) }
}

internal fun AppController.deleteWish(id: String) = delete("Deleted from your bucket list", state.bucket.find { it.id == id }?.attachments) { st -> st.copy(bucket = st.bucket.filter { it.id != id }) }

/** Puts a habit away, or takes it out again. */
internal fun AppController.archiveHabit(h: Habit) {
    val was = h.archived == true
    fun set(v: Boolean) = update { st -> st.copy(habits = st.habits.map { if (it.id == h.id) it.copy(archived = v) else it }) }
    set(!was)
    toast(if (was) "${h.name} is back" else "${h.name} archived") { set(was) }
}

/** What HiddenButton looks like: an eye on a phone, its word on a computer. */
internal val EYE = if (com.lifora.app.platform.IS_COMPUTER) "\"Hidden\"" else "The eye"

private fun hiddenToast(name: String, hide: Boolean, page: String) = if (hide) "Hidden. $EYE at the top of $page shows it" else "$name is back"

/** Hides a task, or shows it again. */
internal fun AppController.hideTask(t: Task, hide: Boolean = true) {
    fun set(v: Boolean) = update { st -> st.copy(tasks = st.tasks.map { if (it.id == t.id) it.copy(hidden = if (v) true else null) else it }) }
    set(hide)
    toast(hiddenToast(t.title, hide, "Tasks")) { set(!hide) }
}

/** Hides a habit, or shows it again. */
internal fun AppController.hideHabit(h: Habit, hide: Boolean = true) {
    fun set(v: Boolean) = update { st -> st.copy(habits = st.habits.map { if (it.id == h.id) it.copy(hidden = if (v) true else null) else it }) }
    set(hide)
    toast(hiddenToast(h.name, hide, "Habits")) { set(!hide) }
}

/** One check-in of a habit (a second tap on a finished one takes it back). [leaves]: its row goes away once it is done. */
internal fun AppController.checkHabit(id: String, date: String = Dates.today(), step: Int = 1, leaves: Boolean = false) {
    fun put(h: Habit) = update { st -> st.copy(habits = st.habits.map { if (it.id == h.id) h else it }) }
    val old = state.habits.find { it.id == id } ?: return
    val new = Habits.checkIn(old, date, step)
    val n = Habits.countOn(new, date)
    fun save() {
        put(new)
        if (n <= Habits.countOn(old, date)) return
        val day = if (date == Dates.today()) "" else " on ${Dates.nice(date)}"
        // the next one of its stack, only while the person is at it
        val next = if (day.isEmpty()) Habits.next(id, seen.habits, date)?.let { ". Next: ${it.name}" } ?: "" else ""
        toast(if (Habits.doneOn(new, date)) "${old.name} done$day$next" else "${old.name}: $n of ${old.target}$day") { put(old) }
    }
    if (leaves && Habits.doneOn(new, date)) finish(habitKey(id)) { save() } else save()
}

internal fun habitKey(id: String) = "habit:$id"

/** A subscription or a repeating expense was paid, or kept when its trial ends. */
internal fun AppController.paySub(id: String, key: String) = finish(key) {
    val old = state.subscriptions.find { it.id == id } ?: return@finish
    val trial = old.status == SubStatus.TRIAL
    update { st -> Bills.pay(st, id) }
    val new = state.subscriptions.find { it.id == id } ?: return@finish
    toast("${old.name} ${if (trial) "kept" else "paid"}${if (new.status == SubStatus.CANCELLED) ", that was the last one" else nextOn(new.nextRenewal)}") { update { st -> Bills.unpay(st, old) } }
}

/** Income arrived. */
internal fun AppController.receiveIncome(id: String, key: String) = finish(key) {
    val old = state.incomes.find { it.id == id } ?: return@finish
    val new = Finance.receiveIncome(old, Dates.today())
    update { st -> st.copy(incomes = st.incomes.map { if (it.id == id) new else it }) }
    toast("${old.name} received${nextOn(new.nextDate)}") { update { st -> st.copy(incomes = st.incomes.map { if (it.id == id) old else it }) } }
}
