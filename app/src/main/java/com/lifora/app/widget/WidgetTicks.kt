package com.lifora.app.widget

import com.lifora.app.data.StateStore
import com.lifora.app.domain.Bills
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Habits
import com.lifora.app.model.State
import com.lifora.app.model.Subscription
import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import java.util.concurrent.ConcurrentHashMap

/**
 * Ticking in a widget, with the app's rule that everything ticked is struck out and can be undone: the change is saved at
 * once, and for [UNDO_MS] the row stays, struck out, with Undo, which puts the old object back.
 * Main thread only, like every change to [StateStore].
 */
object WidgetTicks {
    const val UNDO_MS = 6_000L

    /** What was ticked a moment ago: key to the object as it was. */
    private val old = ConcurrentHashMap<String, Any>()

    val keys: Set<String> get() = old.keys.toSet()

    /** Does what a tap on a tick asks. True when the data changed and an Undo is now on offer. A tap on a row that is out of date does nothing. */
    fun tap(store: StateStore, a: Act, ref: String = Dates.today()): Boolean {
        if (a.undo) { undo(store, a.key); return false }
        val st = store.state.value
        when (a.kind) {
            Act.TASK -> {
                val t = st.tasks.find { it.id == a.id } ?: return false
                if (t.status != TaskStatus.ACTIVE || t.dueDate.orEmpty() != a.was) return false
                old[a.key] = t
                put(store, Engine.completeTask(t, ref))
                return true
            }
            Act.SUB -> {
                val s = st.subscriptions.find { it.id == a.id } ?: return false
                if (Engine.subDue(s) != a.was) return false
                old[a.key] = s
                put(store, Bills.paidOrKept(s, ref))
                return true
            }
            Act.HABIT -> {
                val h = st.habits.find { it.id == a.id } ?: return false
                if (a.was != "$ref/${Habits.countOn(h, ref)}") return false
                store.update { x -> x.copy(habits = x.habits.map { if (it.id == h.id) Habits.checkIn(it, ref) else it }) } // a second tap takes it back
            }
        }
        return false
    }

    private fun undo(store: StateStore, key: String) { old.remove(key)?.let { put(store, it) } }

    private fun put(store: StateStore, x: Any) = store.update { st -> st.with(x) }

    private fun State.with(x: Any): State = when (x) {
        is Task -> copy(tasks = tasks.map { if (it.id == x.id) x else it })
        is Subscription -> copy(subscriptions = subscriptions.map { if (it.id == x.id) x else it })
        else -> this
    }

    /** The row's time to undo is over. [x] is null for all. */
    fun forget(key: String? = null) { if (key == null) old.clear() else old.remove(key) }

    /** [st] with what was ticked a moment ago put back, to draw the struck-out rows where they were. */
    fun shown(st: State): State = old.values.fold(st) { s, x -> s.with(x) }
}
