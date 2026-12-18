package com.lifora.app.core

import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Writes our typed edits back onto the JSON we read, so fields this app does not know about
 * (added by a newer web version) are never dropped on save.
 *
 * For an object of a known class: every key of [edited] wins; a key only in [original] is kept when the
 * class does not know it, and dropped when it does (we cleared that field). Lists of items with ids are
 * matched by id. Anything else takes [edited].
 */
object JsonOverlay {
    fun overlay(original: JsonElement?, edited: JsonElement, descriptor: SerialDescriptor): JsonElement {
        if (original == null) return edited
        val d = descriptor
        return when {
            edited is JsonObject && original is JsonObject && d.kind == StructureKind.CLASS -> {
                val known = (0 until d.elementsCount).associateBy { d.getElementName(it) }
                val out = LinkedHashMap<String, JsonElement>()
                for ((k, v) in edited) {
                    val i = known[k]
                    out[k] = if (i != null) overlay(original[k], v, d.getElementDescriptor(i)) else v
                }
                for ((k, v) in original) if (k !in out && k !in known) out[k] = v
                JsonObject(out)
            }
            edited is JsonArray && original is JsonArray && d.kind == StructureKind.LIST -> {
                val item = d.getElementDescriptor(0)
                val byId = original.mapNotNull { e -> idOf(e)?.let { it to e } }.toMap()
                if (byId.isEmpty()) edited
                else JsonArray(edited.map { e -> overlay(idOf(e)?.let(byId::get), e, item) })
            }
            else -> edited
        }
    }

    fun idOf(e: JsonElement): String? = ((e as? JsonObject)?.get("id") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
}
