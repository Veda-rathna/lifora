package com.lifora.app.domain

import com.lifora.app.model.Attachment
import com.lifora.app.model.BinLink
import com.lifora.app.model.Binned
import com.lifora.app.model.Habit
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.model.Wish

/**
 * What AI assistants deleted ([State.bin]). It is part of the data, so it reaches every device. Only the person puts things back or deletes them for good.
 * A thing that is in the lists again (another device changed it after the delete, which wins) no longer counts as deleted, whatever the bin says: ask [shown].
 */
object Bin {
    /** The lists of the data that a [Binned] has as well. */
    val LISTS = listOf("tasks", "habits", "goals", "plans")
    const val GOAL = "goal"
    const val PLAN = "plan"
    const val BLOCKER = "blocker"
    /** From a date whose day type leaves a repeating task out, to that task. */
    const val DAY = "day"

    /** One row: a thing that can be put back. The tasks of a deleted plan come back with it and have no row. */
    class Row(val id: String, val name: String, val about: String)

    fun ids(b: Binned): Set<String> = (b.tasks.map { it.id } + b.habits.map { it.id } + b.goals.map { it.id } + b.plans.map { it.id }).toSet()
    fun files(st: State): List<Attachment> = st.bin.flatMap { b -> b.tasks.flatMap { it.attachments.orEmpty() } }

    /** Moves what has one of [ids] into the bin, as one entry. What named it lets go of it, as when the person deletes it. */
    fun delete(st: State, ids: Set<String>, entry: String, at: String, who: String): State {
        val links = ArrayList<BinLink>()
        fun link(from: String, field: String, to: String?): Boolean { if (to == null || to !in ids) return false; links += BinLink("$from:$field:$to", from, field, to); return true }
        val places = LinkedHashMap<String, Int>()
        fun <T> take(all: List<T>, id: (T) -> String): List<T> = all.filterIndexed { i, x -> (id(x) in ids).also { if (it) places[id(x)] = i } }
        val gone = Binned(entry, at, who, take(st.tasks) { it.id }, take(st.habits) { it.id }, take(st.goals) { it.id }, take(st.plans) { it.id })
        if (places.isEmpty()) return st
        val tasks = st.tasks.filter { it.id !in ids }.map { t ->
            var x = t
            if (link(t.id, GOAL, t.goalId)) x = x.copy(goalId = null)
            if (link(t.id, PLAN, t.planId)) x = x.copy(planId = null)
            for (b in t.blockedBy.orEmpty()) if (link(t.id, BLOCKER, b)) x = Blocking.removeBlocker(x, b)
            x
        }
        val habits = st.habits.filter { it.id !in ids }.map { if (link(it.id, GOAL, it.goalId)) it.copy(goalId = null) else it }
        val bucket = st.bucket.map { if (link(it.id, GOAL, it.goalId)) it.copy(goalId = null) else it }
        for (m in st.days) for (id in m.left?.keys.orEmpty()) link(m.id, DAY, id)
        return st.copy(
            tasks = tasks, habits = habits, bucket = bucket, goals = st.goals.filter { it.id !in ids }, plans = st.plans.filter { it.id !in ids },
            // an older copy of the same thing is out of date now
            bin = without(st.bin, ids) + gone.copy(places = places, links = links),
        )
    }

    /** [bin] without the things in [ids]; entries with nothing left go. */
    fun without(bin: List<Binned>, ids: Set<String>): List<Binned> = bin.map { b ->
        if (ids(b).none { it in ids }) b
        else b.copy(tasks = b.tasks.filter { it.id !in ids }, habits = b.habits.filter { it.id !in ids }, goals = b.goals.filter { it.id !in ids }, plans = b.plans.filter { it.id !in ids },
            places = b.places.filterKeys { it !in ids }, links = b.links.filter { it.to !in ids })
    }.filter { ids(it).isNotEmpty() }

    private fun living(st: State): Set<String> = (st.tasks.map { it.id } + st.habits.map { it.id } + st.goals.map { it.id } + st.plans.map { it.id }).toSet()

    /** What is really gone and can be put back, the newest first. */
    fun shown(st: State): List<Binned> = if (st.bin.isEmpty()) emptyList() else without(st.bin, living(st)).sortedByDescending { it.at }

    /** Puts back everything of [entry], or only [id] (a plan with its tasks). What was changed since stays; what is there already is left alone. */
    fun restore(st: State, entry: String, id: String? = null): State {
        val b = shown(st).find { it.id == entry } ?: return st
        val back = if (id == null) ids(b) else setOf(id) + if (b.plans.any { it.id == id }) b.tasks.filter { it.planId == id }.map { it.id } else emptyList()
        if (ids(b).none { it in back }) return st
        fun <T> put(all: List<T>, more: List<T>, idOf: (T) -> String): List<T> {
            val out = all.toMutableList()
            for (x in more.filter { idOf(it) in back }.sortedBy { b.places[idOf(it)] ?: Int.MAX_VALUE }) out.add((b.places[idOf(x)] ?: out.size).coerceIn(0, out.size), x)
            return out
        }
        val next = st.copy(tasks = put(st.tasks, b.tasks) { it.id }, habits = put(st.habits, b.habits) { it.id }, goals = put(st.goals, b.goals) { it.id }, plans = put(st.plans, b.plans) { it.id }, bin = without(st.bin, back))
        // what it named may have been deleted for good meanwhile; what is still in the bin can come back too
        val known = living(next) + next.bin.flatMap { ids(it) }
        val areas = st.lifeAreas.map { it.id }.toSet(); val assets = st.assets.map { it.id }.toSet()
        fun String?.among(all: Set<String>) = this?.takeIf { it in all }
        fun clean(t: Task) = if (t.id !in back) t else t.copy(goalId = t.goalId.among(known), planId = t.planId.among(known), areaId = t.areaId.among(areas), assetId = t.assetId.among(assets), blockedBy = t.blockedBy?.filter { it in known }?.ifEmpty { null })
        val whole = next.copy(
            tasks = next.tasks.map { clean(it) }, habits = next.habits.map { if (it.id in back) it.copy(goalId = it.goalId.among(known), areaId = it.areaId.among(areas)) else it },
            goals = next.goals.map { if (it.id in back) it.copy(areaId = it.areaId.among(areas)) else it }, plans = next.plans.map { if (it.id in back) it.copy(areaId = it.areaId.among(areas)) else it },
        )
        return tie(open(whole, back), b.links.filter { it.to in back }).days(back, b.links)
    }

    /** The things in [ids] no longer wait for what, by now, waits for them. */
    private fun open(st: State, ids: Set<String>): State {
        var tasks = st.tasks
        for (id in ids) for (b in tasks.find { it.id == id }?.blockedBy.orEmpty()) if (Blocking.wouldCycle(tasks, id, b)) tasks = tasks.map { if (it.id == id) Blocking.removeBlocker(it, b) else it }
        return st.copy(tasks = tasks)
    }

    /** What pointed to something that is back does so again, unless it was given something else since. It may be in the bin itself by now. */
    private fun tie(st: State, links: List<BinLink>): State = links.fold(st) { s, l ->
        // the person may have made the other one wait for this one meanwhile
        if (l.field == BLOCKER && Blocking.wouldCycle(s.tasks, l.from, l.to)) return@fold s
        fun task(t: Task) = if (t.id != l.from) t else when (l.field) {
            GOAL -> if (t.goalId == null) t.copy(goalId = l.to) else t
            PLAN -> if (t.planId == null) t.copy(planId = l.to) else t
            BLOCKER -> Blocking.addBlocker(t, l.to)
            else -> t
        }
        fun habit(h: Habit) = if (h.id == l.from && l.field == GOAL && h.goalId == null) h.copy(goalId = l.to) else h
        fun wish(w: Wish) = if (w.id == l.from && l.field == GOAL && w.goalId == null) w.copy(goalId = l.to) else w
        s.copy(tasks = s.tasks.map(::task), habits = s.habits.map(::habit), bucket = s.bucket.map(::wish), bin = s.bin.map { e -> e.copy(tasks = e.tasks.map(::task), habits = e.habits.map(::habit)) })
    }

    /** After a merge: what another device brought back is out of the bin, and what pointed to it does so again. */
    fun settle(st: State): State {
        val here = living(st)
        if (st.bin.none { b -> ids(b).let { l -> l.isEmpty() || l.any { it in here } } }) return st
        val links = st.bin.flatMap { it.links }.filter { it.to in here }
        return tie(st.copy(bin = without(st.bin, here)), links).days(st.bin.flatMap { ids(it) }.filterTo(HashSet()) { it in here }, links)
    }
    private fun State.days(back: Set<String>, links: List<BinLink>) = DayTypes.back(this, back, links.filter { it.field == DAY }.map { it.from to it.to })

    /** Deletes [entries] for good. What was put back before no longer names what is gone now. */
    fun empty(st: State, entries: Set<String>): State {
        val (out, left) = st.bin.partition { it.id in entries }
        val gone = out.flatMap { ids(it) }.toSet() - living(st)
        fun String?.left() = this?.takeIf { it !in gone }
        return st.copy(bin = left, habits = st.habits.map { if (it.goalId in gone) it.copy(goalId = null) else it }, bucket = st.bucket.map { if (it.goalId in gone) it.copy(goalId = null) else it },
            tasks = st.tasks.map { t -> if (t.goalId in gone || t.planId in gone || t.blockedBy.orEmpty().any { it in gone }) t.copy(goalId = t.goalId.left(), planId = t.planId.left(), blockedBy = t.blockedBy?.filter { it !in gone }?.ifEmpty { null }) else t })
    }

    /** Both devices deleted the same thing: only the newest entry keeps it, with all that pointed to it. */
    fun once(bin: List<Binned>): List<Binned> {
        val owner = HashMap<String, String>()
        for (b in bin.sortedWith(compareBy({ it.at }, { it.id }))) for (id in ids(b)) owner[id] = b.id
        if (bin.sumOf { ids(it).size } == owner.size) return bin.filter { ids(it).isNotEmpty() }
        val links = bin.flatMap { it.links }.distinctBy { it.id }.groupBy { owner[it.to] }
        return bin.map { b -> without(listOf(b), ids(b).filter { owner[it] != b.id }.toSet()).singleOrNull()?.copy(links = links[b.id].orEmpty()) }.filterNotNull()
    }

    /** [change] also for the tasks in the bin, for what has to be true of them when they come back. It may change tasks, but not add, drop or move any. */
    fun along(st: State, change: (State) -> State): State {
        if (st.bin.isEmpty()) return change(st)
        val n = st.tasks.size
        val out = change(st.copy(tasks = st.tasks + st.bin.flatMap { it.tasks }))
        var at = n
        return out.copy(tasks = out.tasks.take(n), bin = st.bin.map { b -> b.copy(tasks = out.tasks.subList(at, at + b.tasks.size).toList()).also { at += b.tasks.size } })
    }

    private fun name(name: String, hidden: Boolean?) = if (hidden == true) HIDDEN else name
    const val HIDDEN = "A hidden item"

    /** What [b] has to put back, in the person's words. What was hidden on another device meanwhile is not named. */
    fun rows(b: Binned): List<Row> {
        val plans = b.plans.map { it.id }.toSet()
        fun with(n: Int, one: String, more: String = one + "s") = if (n == 0) "" else " with $n ${if (n == 1) one else more}"
        return b.plans.map { p -> Row(p.id, p.name, "Plan" + with(b.tasks.count { it.planId == p.id }, "task")) } + b.goals.map { Row(it.id, it.name, "Goal") } +
            b.habits.map { h -> Row(h.id, name(h.name, h.hidden), "Habit" + with(h.log.count { it.value > 0 }, "ticked day")) } +
            b.tasks.filter { it.planId !in plans }.map { t -> Row(t.id, name(t.title, t.hidden), "Task" + with(t.history.size, "entry", "entries") + if (t.history.isEmpty()) "" else " in its history") }
    }
}
