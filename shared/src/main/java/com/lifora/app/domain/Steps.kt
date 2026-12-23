package com.lifora.app.domain

import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus
import com.lifora.app.model.TaskStep

/** Steps inside a task: small pure helpers. Ported from src/lib/steps.ts. */
object Steps {
    data class Progress(val done: Int, val total: Int)

    /** Adds a step; a blank title returns the same task. */
    fun addStep(t: Task, title: String): Task {
        val name = title.trim()
        if (name.isEmpty()) return t
        val step = TaskStep(id = Ids.uid(), title = name, done = false)
        return t.copy(steps = (t.steps ?: emptyList()) + step)
    }

    /** Tick or untick a step. With doneWithSteps, ticking the last one completes an active task. */
    fun toggleStep(t: Task, id: String, doneDate: String? = null): Task {
        val steps = t.steps
        if (steps == null || steps.none { it.id == id }) return t
        val next = t.copy(steps = steps.map { if (it.id == id) it.copy(done = !it.done) else it })
        val (done, total) = stepProgress(next)
        if (next.doneWithSteps == true && t.status == TaskStatus.ACTIVE && total > 0 && done == total) {
            return if (doneDate != null) Engine.completeTask(next, doneDate) else Engine.completeTask(next)
        }
        return next
    }

    /** Move a step one place up (-1) or down (+1). Returns the same task at the ends. */
    fun moveStep(t: Task, id: String, dir: Int): Task {
        val steps = (t.steps ?: emptyList()).toMutableList()
        val i = steps.indexOfFirst { it.id == id }
        val j = i + dir
        if (i < 0 || j < 0 || j >= steps.size) return t
        val tmp = steps[i]; steps[i] = steps[j]; steps[j] = tmp
        return t.copy(steps = steps)
    }

    fun stepProgress(t: Task): Progress {
        val steps = t.steps ?: emptyList()
        return Progress(steps.count { it.done }, steps.size)
    }
}
