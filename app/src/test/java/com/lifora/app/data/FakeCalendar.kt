package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy

/** Google Calendar on this computer: the calls [GoogleCalendarApi] makes, answered as Google documents them. */
class FakeCalendar {
    class Cal(val name: String, val zone: String) { val events = LinkedHashMap<String, JsonObject>(); /** ids stay taken after an event was deleted */ val deleted = mutableSetOf<String>() }

    val calendars = LinkedHashMap<String, Cal>()
    val calls = mutableListOf<String>()
    @Volatile var offline = false
    @Volatile var refuse: Pair<Int, String>? = null
    /** the connection breaks after so many calls */
    @Volatile var breakAfter = Int.MAX_VALUE
    /** the event with this title is not accepted */
    @Volatile var badTitle: String? = null
    @Volatile var before: ((String) -> Unit)? = null
    private var n = 0

    val server = MockWebServer().apply {
        dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest) = answer(request) }
        start()
    }
    fun api(token: suspend () -> String = { "t" }, expired: suspend (String) -> Unit = {}) = GoogleCalendarApi(token, expired, server.url("/").toString())
    fun titles() = calendars.values.flatMap { c -> c.events.values.map { it["summary"]!!.jsonPrimitive.content } }.sorted()
    fun writes() = calls.count { !it.startsWith("GET") }

    private fun json(s: String, code: Int = 200) = MockResponse().setHeader("content-type", "application/json").setBody(s).setResponseCode(code)
    private fun error(code: Int, reason: String) = json("""{"error":{"code":$code,"errors":[{"reason":"$reason"}]}}""", code)

    private fun answer(r: RecordedRequest): MockResponse {
        val path = r.requestUrl!!.pathSegments // calendar, v3, calendars, <id>, events, <id>
        before?.invoke("${r.method} ${path.last()}")
        synchronized(this) {
            if (offline || breakAfter <= 0) return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
            breakAfter--
            calls += "${r.method} ${path.drop(2).joinToString("/")}"
            refuse?.let { (code, body) -> return json(body, code) }
            check(path.take(3) == listOf("calendar", "v3", "calendars"))
            fun sent() = LiforaJson.parseToJsonElement(r.body.readUtf8()).jsonObject
            val id = path.getOrNull(3)
            if (id == null) {
                check(r.method == "POST")
                val o = sent(); val new = "c${++n}@group.calendar.google.com"
                calendars[new] = Cal(o["summary"]!!.jsonPrimitive.content, o["timeZone"]!!.jsonPrimitive.content)
                return json("""{"id":"$new"}""")
            }
            val cal = calendars[id] ?: return error(404, "notFound")
            if (path.size == 4) return when (r.method) { "GET" -> json("""{"id":"$id"}"""); "DELETE" -> { calendars.remove(id); MockResponse().setResponseCode(204) }; else -> error("${r.method} on a calendar") }
            val ev = path.getOrNull(5)
            return when (r.method) {
                "GET" -> {
                    val from = r.requestUrl!!.queryParameter("pageToken")?.toInt() ?: 0
                    val all = cal.events.values.toList()
                    json("""{${if (from + 7 < all.size) "\"nextPageToken\":\"${from + 7}\"," else ""}"items":[${all.drop(from).take(7).joinToString(",")}]}""")
                }
                "DELETE" -> if (r.getHeader("If-Match").let { it != null && it != cal.events[ev!!]?.get("etag")?.jsonPrimitive?.content }) error(412, "conditionNotMet") else if (cal.events.remove(ev!!) != null) { cal.deleted += ev; MockResponse().setResponseCode(204) } else error(410, "deleted")
                "POST", "PUT" -> {
                    val o = sent(); val eid = ev ?: o["id"]!!.jsonPrimitive.content
                    check(Regex("[a-v0-9]{5,1024}").matches(eid)) { "Google refuses the id $eid" }
                    if (o["summary"]!!.jsonPrimitive.content == badTitle) return error(400, "invalid")
                    if (r.method == "POST" && (eid in cal.events || eid in cal.deleted)) return error(409, "duplicate")
                    if (r.method == "PUT" && eid !in cal.events && eid !in cal.deleted) return error(404, "notFound")
                    cal.deleted -= eid
                    cal.events[eid] = JsonObject(o + ("id" to JsonPrimitive(eid)))
                    json("""{"id":"$eid"}""")
                }
                else -> error("no such call")
            }
        }
    }
}
