package com.lifora.app.domain

import com.lifora.app.model.State
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.Waiting

/** Follow-up reminders for tasks that are waiting on someone, ported from src/lib/waiting.ts (T3). */
object WaitingRules {
    /** Default follow-up: 3 days from today. */
    fun defaultFollowUp(ref: String = Dates.today()): String = Dates.addDays(ref, 3)

    /** Waiting record for a task that just started waiting. */
    fun startWaiting(who: String, followUp: String? = null, ref: String = Dates.today()): Waiting =
        Waiting(who = who.trim(), since = ref, followUp = followUp)

    /** One follow-up item for each active waiting task whose follow-up date is within 7 days (or past). */
    fun waitingItems(st: State, ref: String = Dates.today()): List<Item> {
        val out = mutableListOf<Item>()
        for (t in st.tasks) {
            val w = t.waiting
            if (t.status != TaskStatus.ACTIVE || w == null || w.followUp.isNullOrEmpty()) continue
            val n = Dates.diffDays(ref, w.followUp)
            if (n > 7) continue
            out += Item(
                key = "waiting:${t.id}", kind = "task", id = t.id, title = "Follow up: ${t.title}",
                detail = "Waiting for ${w.who.ifEmpty { "someone" }} since ${Dates.nice(w.since)}",
                date = w.followUp, status = if (n < 0) "overdue" else if (n == 0) "due" else "soon",
            )
        }
        return out
    }
}
