package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import okio.ByteString.Companion.encodeUtf8
import java.time.Instant

/** Google Drive's app data folder on this computer: the calls [Drive] makes, answered as Google documents them. */
class FakeDrive {
    class Stored(val id: String, val created: Instant, val props: Map<String, String>, val bytes: ByteArray, val client: String = "", var open: Map<String, String> = emptyMap(), val name: String = "") {
        /** what a client sees: its own private labels, and the open ones */
        fun seenBy(who: String) = (if (who == client) props else emptyMap()) to open
    }
    /** the app a token belongs to: Google gives each its own private labels. "pc-..." is the computer app */
    private fun client(r: RecordedRequest) = r.getHeader("Authorization")!!.removePrefix("Bearer ").substringBefore('-', "")
    /** saves like versions up to 3.3: private labels only */
    @Volatile var oldVersion = false

    val files = LinkedHashMap<String, Stored>()
    var email = "asha@gmail.com"
    var now: Instant = Instant.parse("2026-12-20T08:00:00Z")
    @Volatile var offline = false
    /** error answers: status to body, used for every call while set */
    @Volatile var refuse: Pair<Int, String>? = null
    /** the next created file is stored, but the phone never hears back */
    @Volatile var loseAnswer = false
    /** the list does not show this file yet */
    @Volatile var hidden: String? = null
    /** runs once, just before a file is stored: another phone being faster */
    @Volatile var before: (() -> Unit)? = null
    val badTokens = mutableSetOf<String>()
    val calls = mutableListOf<String>()
    private var n = 0

    val server = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = answer(request)
        }
        start()
    }

    fun drive(token: suspend () -> String = { "t" }, expired: suspend (String) -> Unit = {}) = Drive(token, expired, server.url("/").toString())
    fun ofKind(kind: String) = synchronized(this) { files.values.filter { it.props["t"] == kind } }
    /** the data in the newest copy */
    fun newest(): JsonObject = DriveCopy.unpack(ofKind("state").maxBy { it.props["g"]!!.toInt() }.bytes)

    private fun json(s: String) = MockResponse().setHeader("content-type", "application/json").setBody(s)
    private fun text(m: Map<String, String>) = m.entries.joinToString(",", "{", "}") { (k, v) -> "\"$k\":\"$v\"" }
    private fun notFound() = json("""{"error":{"code":404,"errors":[{"reason":"notFound"}]}}""").setResponseCode(404)

    private fun answer(r: RecordedRequest): MockResponse {
        val u = r.requestUrl!!
        val path = u.encodedPath
        synchronized(this) { calls += "${r.method} $path" }
        if (offline) return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
        refuse?.let { (code, body) -> return json(body).setResponseCode(code) }
        if (r.getHeader("Authorization")!!.removePrefix("Bearer ") in badTokens) return json("""{"error":{"code":401,"errors":[{"reason":"authError"}]}}""").setResponseCode(401)
        if (path == "/upload/drive/v3/files") { before?.let { before = null; it() }; return synchronized(this) { create(r) } }
        return synchronized(this) {
            val id = path.removePrefix("/drive/v3/files").removePrefix("/")
            when {
                path == "/drive/v3/about" -> json("""{"user":{"displayName":"Asha Menon","emailAddress":"$email"}}""")
                id.isEmpty() -> {
                    check(u.queryParameter("spaces") == "appDataFolder")
                    val kind = Regex("value='([\\w-]+)'").find(u.queryParameter("q")!!)!!.groupValues[1]
                    // small pages, so paging is used too
                    val all = files.values.filter { f -> val (mine, open) = f.seenBy(client(r)); (mine["t"] == kind || open["t"] == kind || ("name = '" + f.name + "'") in u.queryParameter("q")!!) && f.id != hidden }
                    val from = u.queryParameter("pageToken")?.toInt() ?: 0
                    val list = all.drop(from).take(7).joinToString(",") { f -> """{"id":"${f.id}","createdTime":"${f.created}",${f.seenBy(client(r)).let { (mine, open) -> "\"appProperties\":${text(mine)},\"properties\":${text(open)}" }}}""" }
                    json("""{${if (from + 7 < all.size) "\"nextPageToken\":\"${from + 7}\"," else ""}"files":[$list]}""")
                }
                r.method == "DELETE" -> if (files.remove(id) != null) MockResponse().setResponseCode(204) else notFound()
                id !in files -> notFound()
                r.method == "PATCH" -> { files[id]!!.open = LiforaJson.parseToJsonElement(r.body.readUtf8()).jsonObject["properties"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content }; json("""{"id":"$id"}""") }
                u.queryParameter("alt") == "media" -> MockResponse().setBody(Buffer().write(files[id]!!.bytes))
                else -> json("""{"id":"$id"}""")
            }
        }
    }

    private fun create(r: RecordedRequest): MockResponse {
        val boundary = "--" + r.getHeader("Content-Type")!!.substringAfter("boundary=").trim('"')
        val body = r.body.readByteString()
        val gap = "\r\n\r\n".encodeUtf8()
        fun part(from: Int): Pair<okio.ByteString, Int> {
            val start = body.indexOf(gap, from) + 4
            val end = body.indexOf(("\r\n$boundary").encodeUtf8(), start)
            return body.substring(start, end) to end
        }
        val (meta, end) = part(0)
        val (bytes, _) = part(end + 2)
        val m = LiforaJson.parseToJsonElement(meta.utf8()).jsonObject
        check(m["parents"].toString() == "[\"appDataFolder\"]")
        val props = m["appProperties"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content }
        // Google's limit for one label: 124 bytes, name and value together
        check(props.all { (k, v) -> (k + v).toByteArray().size <= 124 }) { "label too long" }
        now = now.plusSeconds(1)
        val f = Stored("file${++n}", now, props, bytes.toByteArray(), client(r), if (oldVersion) emptyMap() else props, m["name"]!!.jsonPrimitive.content)
        files[f.id] = f
        if (loseAnswer) { loseAnswer = false; return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST) }
        return json("""{"id":"${f.id}"}""")
    }
}
