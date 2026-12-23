package com.lifora.app.platform

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Small settings kept in one JSON file, with the calls of Android's SharedPreferences that the shared code uses. */
class Prefs(private val file: File) {
    private var map: Map<String, JsonElement> = runCatching { Json.parseToJsonElement(file.readText()).jsonObject.toMap() }.getOrDefault(emptyMap())
    private fun value(k: String) = map[k] as? JsonPrimitive

    val all: Map<String, Any?> @Synchronized get() = map.mapValues { (_, v) -> (v as? JsonPrimitive)?.let { if (it.isString) it.content else it.booleanOrNull ?: it.longOrNull } }
    @Synchronized fun contains(k: String) = k in map
    @Synchronized fun getString(k: String, default: String?): String? = value(k)?.contentOrNull ?: default
    @Synchronized fun getBoolean(k: String, default: Boolean): Boolean = value(k)?.booleanOrNull ?: default
    @Synchronized fun getInt(k: String, default: Int): Int = value(k)?.intOrNull ?: default
    @Synchronized fun getStringSet(k: String, default: Set<String>?): Set<String>? = (map[k] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.toSet() ?: default

    fun edit() = Editor()

    inner class Editor {
        private val changes = mutableListOf<(MutableMap<String, JsonElement>) -> Unit>()
        private fun put(k: String, v: JsonElement?) = apply { changes += { m -> if (v == null) m.remove(k) else m[k] = v } }
        fun putString(k: String, v: String?) = put(k, v?.let(::JsonPrimitive))
        fun putBoolean(k: String, v: Boolean) = put(k, JsonPrimitive(v))
        fun putInt(k: String, v: Int) = put(k, JsonPrimitive(v))
        fun putLong(k: String, v: Long) = put(k, JsonPrimitive(v))
        fun putStringSet(k: String, v: Set<String>?) = put(k, v?.let { s -> JsonArray(s.map(::JsonPrimitive)) })
        fun remove(k: String) = put(k, null)
        fun clear() = apply { changes += { m -> m.clear() } }
        fun apply() { commit() }
        fun commit(): Boolean = synchronized(this@Prefs) {
            map = LinkedHashMap(map).also { m -> changes.forEach { it(m) } }
            write()
        }
    }

    /** Written beside the old file first, so a power cut never leaves half a file. */
    private fun write(): Boolean = runCatching {
        file.parentFile.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(Json.encodeToString(JsonObject.serializer(), JsonObject(map)))
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }.isSuccess
}
