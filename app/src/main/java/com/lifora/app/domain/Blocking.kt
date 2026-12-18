package com.lifora.app.domain

import com.lifora.app.model.Task
import com.lifora.app.model.TaskStatus

/** Task dependencies ("Starts after"), ported from src/lib/blocking.ts. */
object Blocking {
    // TODO(merge): use TaskFlow
    private fun openBlockers(t: Task, all: List<Task>): List<Task> {
        val ids = t.blockedBy
        if (ids.isNullOrEmpty()) return emptyList()
        val byId = LinkedHashMap<String, Task>().also { m -> all.forEach { m[it.id] = it } }
        return ids.mapNotNull { byId[it] }.filter { it.status == TaskStatus.ACTIVE && it.recurrence == null }
    }

    /** True when making `blockerId` a blocker of `taskId` would create a loop (including self). */
    fun wouldCycle(tasks: List<Task>, taskId: String, blockerId: String): Boolean {
        if (taskId == blockerId) return true
        val byId = LinkedHashMap<String, Task>().also { m -> tasks.forEach { m[it.id] = it } }
        val seen = HashSet<String>()
        val stack = ArrayList<String>().apply { add(blockerId) }
        while (stack.isNotEmpty()) {
            val id = stack.removeAt(stack.size - 1)
            if (id == taskId) return true
            if (!seen.add(id)) continue
            stack.addAll(byId[id]?.blockedBy ?: emptyList())
        }
        return false
    }

    fun addBlocker(t: Task, blockerId: String): Task {
        if (t.id == blockerId || t.blockedBy?.contains(blockerId) == true) return t
        return t.copy(blockedBy = (t.blockedBy ?: emptyList()) + blockerId)
    }

    fun removeBlocker(t: Task, blockerId: String): Task {
        if (t.blockedBy?.contains(blockerId) != true) return t
        val left = t.blockedBy.filter { it != blockerId }
        return t.copy(blockedBy = left.ifEmpty { null })
    }

    /** Tasks that had open blockers before and have none after. */
    fun unlockedBy(before: List<Task>, after: List<Task>): List<Task> {
        val was = before.filter { it.status == TaskStatus.ACTIVE && openBlockers(it, before).isNotEmpty() }.map { it.id }.toSet()
        return after.filter { it.id in was && it.status == TaskStatus.ACTIVE && openBlockers(it, after).isEmpty() }
    }

    /** Tasks that wait on `id`. */
    fun dependents(tasks: List<Task>, id: String): List<Task> = tasks.filter { it.blockedBy?.contains(id) == true }

    /** Remove a deleted task's id from everyone's blockedBy. Returns the new list (the web mutated a draft). */
    fun dropBlocker(tasks: List<Task>, id: String): List<Task> = tasks.map { removeBlocker(it, id) }

    fun unlockMessage(unlocked: List<Task>): String {
        if (unlocked.isEmpty()) return ""
        return "Now you can start: ${unlocked[0].title}${if (unlocked.size > 1) " (+${unlocked.size - 1} more)" else ""}"
    }

    /** Toast "Now you can start: X" when `after` unblocked something. Returns true if it toasted. */
    fun notifyUnlocked(before: List<Task>, after: List<Task>, toast: (String, (() -> Unit)?) -> Unit, undo: (() -> Unit)? = null): Boolean {
        val msg = unlockMessage(unlockedBy(before, after))
        if (msg.isEmpty()) return false
        toast(msg, undo)
        return true
    }

    /** Call site helper: task `id` was just completed (tasks as they were before the update). */
    fun notifyDone(before: List<Task>, id: String, toast: (String, (() -> Unit)?) -> Unit, undo: (() -> Unit)? = null): Boolean {
        val after = before.map { if (it.id == id && it.recurrence == null) it.copy(status = TaskStatus.DONE) else it }
        return notifyUnlocked(before, after, toast, undo)
    }

    /** "Starts after: A (+2 more)" or '' when nothing is open. */
    fun blockerLine(t: Task, all: List<Task>): String {
        val open = openBlockers(t, all)
        return if (open.isNotEmpty()) "Starts after: ${open[0].title}${if (open.size > 1) " (+${open.size - 1} more)" else ""}" else ""
    }
}
