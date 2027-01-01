package com.lifora.app.core

import com.lifora.app.domain.Bin
import com.lifora.app.model.State
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

/** One JSON setup for the whole app: tolerant when reading what the web app wrote, minimal when writing. */
val LiforaJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    coerceInputValues = true
    isLenient = true
}

/** Encodes like JavaScript does (whole numbers without ".0"), so comparing with what the web app saved works. */
fun State.toJson(): JsonObject = normalizeNumbers(LiforaJson.encodeToJsonElement(State.serializer(), this)) as JsonObject

/** 3.0 -> 3, the way JSON.stringify writes numbers; strings and other values are left alone. */
fun normalizeNumbers(e: JsonElement): JsonElement = when (e) {
    is JsonObject -> JsonObject(e.mapValues { normalizeNumbers(it.value) })
    is JsonArray -> JsonArray(e.map(::normalizeNumbers))
    is JsonPrimitive -> {
        val d = if (!e.isString) e.doubleOrNull else null
        if (d != null && d.isFinite() && d == Math.floor(d) && kotlin.math.abs(d) < 9.007199254740991E15 && (e.content.contains('.') || e.content.contains('E') || e.content.contains('e'))) JsonPrimitive(d.toLong()) else e
    }
}
fun JsonElement.toState(): State = LiforaJson.decodeFromJsonElement(State.serializer(), this)

/** This laid over the JSON it came from, so that fields this version does not know are kept ([JsonOverlay]), also of what moved into the bin or out of it. */
fun State.over(original: JsonObject): JsonObject = JsonOverlay.overlay(moved(original, this), toJson(), State.serializer().descriptor) as JsonObject

/** [original] with each thing wherever [now] may have it: in its list and in its entry of the bin. */
private fun moved(original: JsonObject, now: State): JsonObject {
    val entries = (original["bin"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    if (entries.isEmpty() && now.bin.isEmpty()) return original
    val out = LinkedHashMap<String, JsonElement>(original)
    // the one in the list last: of two it is the one that counts
    val all = Bin.LISTS.associateWith { l -> JsonArray(entries.flatMap { (it[l] as? JsonArray).orEmpty() } + (original[l] as? JsonArray).orEmpty()) }
    out.putAll(all)
    out["bin"] = JsonArray(now.bin.map { b ->
        val ids = Bin.ids(b)
        JsonObject(entries.find { JsonOverlay.idOf(it) == b.id }.orEmpty() + ("id" to JsonPrimitive(b.id)) + all.mapValues { (_, l) -> JsonArray(l.filter { JsonOverlay.idOf(it) in ids }) })
    })
    return JsonObject(out)
}
