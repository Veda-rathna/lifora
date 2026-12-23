package org.json

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

class JSONException(message: String) : RuntimeException(message)

private fun element(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is Number -> JsonPrimitive(v)
    is Boolean -> JsonPrimitive(v)
    is JSONObject -> v.element()
    is JSONArray -> v.element()
    else -> JsonPrimitive(v.toString())
}
private fun <T> read(f: () -> T): T = try { f() } catch (e: IllegalArgumentException) { throw JSONException(e.message.orEmpty()) }

/** Android's JSON object, as far as the shared code uses it. */
class JSONObject private constructor(private val map: MutableMap<String, JsonElement>) {
    constructor() : this(LinkedHashMap())
    constructor(s: String) : this(read { LinkedHashMap(Json.parseToJsonElement(s).jsonObject) })

    internal fun element() = JsonObject(map)
    private fun value(k: String) = (map[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }
    private fun <T> need(k: String, v: T?): T = v ?: throw JSONException("No value for $k")
    /** null takes the name away, as on Android */
    fun put(k: String, v: Any?): JSONObject { if (v == null) map.remove(k) else map[k] = element(v); return this }
    fun has(k: String) = k in map
    fun isNull(k: String) = (map[k] ?: JsonNull) is JsonNull
    fun getString(k: String): String = need(k, value(k)?.contentOrNull)
    fun getBoolean(k: String): Boolean = need(k, value(k)?.booleanOrNull)
    fun getInt(k: String): Int = need(k, value(k)?.doubleOrNull).toInt()
    fun getLong(k: String): Long = need(k, value(k)?.let { it.content.toLongOrNull() ?: it.doubleOrNull?.toLong() })
    fun optString(k: String, or: String = ""): String = value(k)?.contentOrNull ?: or
    fun optInt(k: String, or: Int = 0): Int = value(k)?.doubleOrNull?.toInt() ?: or
    fun optLong(k: String, or: Long = 0): Long = value(k)?.let { it.content.toLongOrNull() ?: it.doubleOrNull?.toLong() } ?: or
    fun optBoolean(k: String, or: Boolean = false): Boolean = value(k)?.booleanOrNull ?: or
    override fun toString() = element().toString()
}

class JSONArray private constructor(private val list: List<JsonElement>, @Suppress("UNUSED_PARAMETER") made: Unit) {
    constructor(l: Collection<*>) : this(l.map(::element), Unit)
    constructor(s: String) : this(read { Json.parseToJsonElement(s).jsonArray }, Unit)

    internal fun element() = JsonArray(list)
    fun length() = list.size
    fun optString(i: Int): String = (list.getOrNull(i) as? JsonPrimitive)?.contentOrNull.orEmpty()
    override fun toString() = element().toString()
}
