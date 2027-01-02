package com.lifora.app.core

import com.lifora.app.domain.Bin
import com.lifora.app.domain.Bills
import com.lifora.app.domain.CalendarIn
import com.lifora.app.model.State
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * Three-way merge of two devices' edits, ported from mergeStates in the web app (src/lib/sync.ts) so
 * both apps resolve a clash the same way. `base` is the last copy both sides agreed on, `local` has
 * this device's edits, `server` the other device's. Lists of items with ids merge item by item;
 * number maps (Habit.log) key by key; other values take this device's value only if it changed it.
 */
object StateMerge {
    /**
     * [merge] for whole copies of the data, which can come from different versions of the app. A field that is new in this version is missing in an older copy;
     * without filling it in first, its usual value would look like a change made here and win over what another device really chose.
     * An empty [base] stays empty: there is no copy both sides agreed on.
     */
    fun copies(base: JsonObject, local: JsonObject, server: JsonObject): JsonObject {
        val b = if (base.isEmpty()) base else filled(base); val l = filled(local); val s = filled(server)
        return if (b == null || l == null || s == null) merge(base, local, server) else binned(b, l, s, merge(b, l, s))
    }

    /** Whether two copies say something different; a field that only one of them writes out with its usual value does not count. */
    fun differ(a: JsonObject, b: JsonObject): Boolean = a != b && (filled(a) ?: a) != (filled(b) ?: b)

    /** [copy] with every field this version knows, or null when this version cannot read it. */
    private fun filled(copy: JsonObject): JsonObject? =
        runCatching { copy.toState().over(copy) }.getOrNull()

    fun merge(base: JsonObject, local: JsonObject, server: JsonObject): JsonObject {
        val out = LinkedHashMap<String, JsonElement>(server)
        for (key in (local.keys + server.keys)) {
            val bv = base[key]; val lv = local[key]; val sv = server[key]
            if (same(lv, bv)) continue // this device didn't touch it
            when {
                isIdList(lv) && isIdList(sv) -> out[key] = mergeList(if (isIdList(bv)) bv as JsonArray else JsonArray(emptyList()), lv as JsonArray, sv as JsonArray)
                key == "settings" && lv is JsonObject && sv is JsonObject -> {
                    val bs = bv as? JsonObject ?: JsonObject(emptyMap())
                    val merged = LinkedHashMap<String, JsonElement>(sv)
                    for (k in lv.keys + bs.keys) if (!same(lv[k], bs[k])) {
                        val v = lv[k]
                        // no value: this device switched it off
                        if (v != null) merged[k] = v else merged.remove(k)
                    }
                    out[key] = JsonObject(merged)
                }
                lv != null -> out[key] = lv
                else -> out.remove(key)
            }
        }
        return JsonObject(out)
    }

    /**
     * The bin ([Bin]) after a merge, so that no change is lost between it and the lists. Of something in the bin that
     * - was changed on the other device (a habit ticked offline), the copy in the bin gets the change;
     * - is in its list again (put back, or changed elsewhere, which wins over the delete), the one in the list gets what only the copy had, and leaves the bin.
     * What both devices deleted is in the bin once. An entry one device took out (all put back, or deleted for good) does not return because the other one changed it.
     */
    private fun binned(base: JsonObject, local: JsonObject, server: JsonObject, merged: JsonObject): JsonObject {
        fun bin(o: JsonObject) = (o["bin"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
        if (listOf(base, local, server, merged).all { bin(it).isEmpty() }) return merged
        fun byId(l: List<JsonElement>) = l.filterIsInstance<JsonObject>().associateBy { JsonOverlay.idOf(it) }
        fun list(o: JsonObject, l: String) = (o[l] as? JsonArray).orEmpty()
        val out = LinkedHashMap<String, JsonElement>(merged)
        val entries = bin(merged); val there = byId(entries).keys
        val all = entries + (bin(local) + bin(server)).filter { JsonOverlay.idOf(it) !in there }
        var kept = entries
        for (l in Bin.LISTS) {
            val was = byId(list(base, l)); val wasBin = byId(bin(base).flatMap { list(it, l) }); val mine = byId(list(local, l))
            val now = LinkedHashMap(byId(list(merged, l)))
            // both put it back and then changed it: there is no common one in the lists, so the merge took one side
            val both = (list(local, l) + list(server, l)).filter { JsonOverlay.idOf(it).let { id -> id !in was && id in wasBin } }
            for (x in (all.flatMap { list(it, l) } + both).filterIsInstance<JsonObject>()) {
                val id = JsonOverlay.idOf(x); val live = now[id] ?: continue
                // the copy's own ancestor: an old copy of something that is in its list as well is nobody's change
                val b = wasBin[id] ?: was[id] ?: continue
                if (x != b) now[id] = mergeItem(b, live, x)
            }
            if (now.isNotEmpty()) out[l] = JsonArray(now.values.toList())
            kept = kept.map { e -> if (l !in e) e else JsonObject(e + (l to JsonArray(list(e, l).map { x ->
                val id = JsonOverlay.idOf(x)
                if (id in now || x !is JsonObject) return@map x
                // also what the copy of the other device has when both deleted it
                val copies = all.filter { it["id"] != e["id"] }.flatMap { list(it, l) }.filterIsInstance<JsonObject>().filter { JsonOverlay.idOf(it) == id }.map { it to (wasBin[id] ?: was[id]) }
                (listOfNotNull(mine[id]).map { it to (was[id] ?: wasBin[id]) } + copies).fold(x) { y, (m, b) -> if (b == null || m == b) y else mergeItem(b, m, y) }
            }))) }
        }
        out["bin"] = JsonArray(kept)
        val gone = bin(base).map { JsonOverlay.idOf(it) }.filter { id -> bin(local).none { JsonOverlay.idOf(it) == id } || bin(server).none { JsonOverlay.idOf(it) == id } }
        val st = JsonObject(out).toState()
        return Bin.settle(st).let { s -> s.copy(bin = Bin.once(s.bin.filter { it.id !in gone })) }.over(JsonObject(out))
    }

    private fun same(a: JsonElement?, b: JsonElement?): Boolean = a == b
    private fun isIdList(v: JsonElement?): Boolean = v is JsonArray && v.all { JsonOverlay.idOf(it) != null }
    private fun id(e: JsonElement) = JsonOverlay.idOf(e)!!

    private fun mergeItem(base: JsonObject, local: JsonObject, server: JsonObject): JsonObject {
        val out = LinkedHashMap<String, JsonElement>()
        for (k in (server.keys + local.keys)) {
            val bv = base[k]; val lv = local[k]; val sv = server[k]
            val v: JsonElement? = when {
                same(lv, sv) -> lv
                lv is JsonArray && sv is JsonArray && lv.size + sv.size > 0 && isIdList(lv) && isIdList(sv) ->
                    mergeList(if (isIdList(bv)) bv as JsonArray else JsonArray(emptyList()), lv, sv)
                lv is JsonObject && sv is JsonObject && (lv.values + sv.values).all { it is JsonPrimitive && !it.isString && it.doubleOrNull != null } -> {
                    val bm = bv as? JsonObject ?: JsonObject(emptyMap())
                    val m = LinkedHashMap<String, JsonElement>()
                    for (key in (lv.keys + sv.keys)) {
                        val lc = !same(lv[key], bm[key]); val sc = !same(sv[key], bm[key])
                        val value = when {
                            lc && sc -> {
                                val a = (lv[key] as? JsonPrimitive)?.doubleOrNull ?: 0.0
                                val b = (sv[key] as? JsonPrimitive)?.doubleOrNull ?: 0.0
                                if (a >= b) lv[key] ?: JsonPrimitive(0) else sv[key] ?: JsonPrimitive(0)
                            }
                            lc -> lv[key]
                            sc -> sv[key]
                            else -> bm[key]
                        }
                        if (value != null) m[key] = value
                    }
                    JsonObject(m)
                }
                else -> if (!same(lv, bv)) lv else sv
            }
            if (v != null) out[k] = v
        }
        return JsonObject(out)
    }

    /**
     * What a form saves: [edited] is laid over [live], the item as it is by now. A tick from a widget or a change from another phone that came in while the
     * form was open ([opened] is what it started with) is kept, unless the form changed the same field.
     */
    fun <T> edit(opened: T?, edited: T, live: T?, type: KSerializer<T>): T {
        if (opened == null || live == null || opened == live) return edited
        fun json(x: T) = LiforaJson.encodeToJsonElement(type, x) as JsonObject
        return LiforaJson.decodeFromJsonElement(type, mergeItem(json(opened), json(edited), json(live)))
    }

    /** Undo: [live] without the step from [before] to [after]. What came after that step stays. */
    fun back(before: State, after: State, live: State): State =
        if (live == after) before else Bin.settle(merge(after.toJson(), before.toJson(), live.toJson()).toState())

    private fun mergeList(base: JsonArray, local: JsonArray, server: JsonArray): JsonArray {
        val b = base.associateBy(::id)
        val l = local.associateBy(::id)
        val out = server.filter { x ->
            // drop items this device deleted (unless the other device changed them meanwhile)
            if (b.containsKey(id(x)) && !l.containsKey(id(x))) !same(b[id(x)], x) else true
        }.map { x ->
            val mine = l[id(x)]
            val was = b[id(x)]
            when {
                mine == null || same(mine, was) -> x
                // both took the same event over from Google Calendar: what one of them did with the task since wins over the other's untouched copy
                was == null && id(x).startsWith(CalendarIn.TASK) && CalendarIn.untouched(mine) && !CalendarIn.untouched(x) -> x
                // both recorded the same autopay: the one saved first knew the newest price, this device only had its older copy
                was == null && id(x).startsWith(Bills.AUTO) -> x
                // both devices changed it: combine field by field instead of losing one side
                was != null && !same(was, x) && was is JsonObject && mine is JsonObject && x is JsonObject -> mergeItem(was, mine, x)
                else -> mine
            }
        }.toMutableList()
        val have = out.map(::id).toMutableSet()
        // add items created on this device; keep this device's order for them
        for (x in local) if (!b.containsKey(id(x)) && have.add(id(x))) out.add(x)
        return JsonArray(out)
    }
}
