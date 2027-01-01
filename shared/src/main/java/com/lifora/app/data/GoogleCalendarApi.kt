package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import com.lifora.app.domain.CalendarOut
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody

/** An event in the Lifora calendar. [key] and [version] are Lifora's marks on it ([CalendarOut]); [key] is null for one somebody else made there, and only then [body] is what it says.
 * [uneven]: single days of its repeat were moved or deleted in Google. */
data class GoogleEvent(val id: String, val key: String?, val version: String?, val body: JsonObject? = null, val uneven: Boolean = false)

/**
 * Google Calendar (REST v3), with the permission "calendar.app.created": Google lets Lifora see and change only the calendars that Lifora itself made.
 * The person's own calendars cannot be read or written, whatever this code does.
 */
class GoogleCalendarApi(token: suspend () -> String, expired: suspend (String) -> Unit = {}, base: String = "https://www.googleapis.com", client: OkHttpClient = GoogleCalls.HTTP) {
    private val http = client
    /** Making a calendar must not be repeated behind our back: there could be two. */
    private val once = client.newBuilder().retryOnConnectionFailure(false).build()
    private val api = base.trimEnd('/') + "/calendar/v3"
    private val calls = GoogleCalls(token, expired, ::error)

    private fun json(b: ByteArray): JsonObject =
        runCatching { LiforaJson.parseToJsonElement(b.toString(Charsets.UTF_8)).jsonObject }.getOrNull() ?: throw ApiError.offline() // not Google: a Wi-Fi sign-in page, a proxy
    private fun body(o: JsonObject) = o.toString().toRequestBody("application/json; charset=UTF-8".toMediaType())
    private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun calendar(id: String): HttpUrl.Builder {
        // the last line of defence behind the permission: only a calendar somebody added has this ending, never the main one
        if (!id.endsWith(ADDED)) throw ApiError(GONE, "This is not a calendar Lifora made.")
        return "$api/calendars".toHttpUrl().newBuilder().addPathSegment(id)
    }
    private fun event(cal: String, id: String? = null) = calendar(cal).addPathSegment("events").apply { if (id != null) addPathSegment(id) }

    /** Makes a calendar and returns its id. */
    suspend fun create(name: String, about: String, zone: String): String {
        val o = buildJsonObject { put("summary", name); put("description", about); put("timeZone", zone) }
        return json(calls.send(once) { url("$api/calendars").post(body(o)) }).text("id").ifEmpty { throw ApiError.offline() }
    }

    suspend fun exists(cal: String): Boolean = try { calls.send(http) { url(calendar(cal).build()) }; true } catch (e: ApiError) { if (e.status == GONE) false else throw e }

    /** Deletes the calendar with everything in it; one that is already gone is fine. */
    suspend fun delete(cal: String) { try { calls.send(http) { url(calendar(cal).build()).delete() } } catch (e: ApiError) { if (e.status != GONE) throw e } }

    /** Every event in the calendar, a repeating one once. Throws [GONE] when there is no such calendar. */
    suspend fun list(cal: String): List<GoogleEvent> {
        val out = mutableListOf<GoogleEvent>()
        val uneven = HashSet<String>()
        var page: String? = null
        do {
            val u = event(cal).addQueryParameter("maxResults", "2500").addQueryParameter("fields", "nextPageToken,items(id,status,recurringEventId,extendedProperties/private,summary,description,start,end,recurrence,attendees/email,location,hangoutLink,etag,attachments/fileUrl,conferenceData/conferenceId)")
                .apply { page?.let { addQueryParameter("pageToken", it) } }.build()
            val o = json(calls.send(http) { url(u) })
            for (e in o["items"] as? JsonArray ?: JsonArray(emptyList())) {
                e as JsonObject
                // one day of a repeating event that was moved or deleted in Google belongs to its series
                if (e.text("recurringEventId").isNotEmpty()) { uneven += e.text("recurringEventId"); continue }
                if (e.text("status") == "cancelled") continue
                val marks = (e["extendedProperties"] as? JsonObject)?.get("private") as? JsonObject ?: JsonObject(emptyMap())
                val key = marks.text(CalendarOut.KEY).ifEmpty { null }
                out += GoogleEvent(e.text("id"), key, marks.text(CalendarOut.VERSION).ifEmpty { null }, if (key == null) e else null)
            }
            page = o.text("nextPageToken").ifEmpty { null }
        } while (page != null)
        return if (uneven.isEmpty()) out else out.map { if (it.id in uneven) it.copy(uneven = true) else it }
    }

    /** Writes an event under its own id, so doing it twice makes one. [there]: it is in the calendar already. */
    suspend fun put(cal: String, id: String, event: JsonObject, there: Boolean) {
        if (!there) try {
            calls.send(http) { url(event(cal).build()).post(body(JsonObject(event + ("id" to JsonPrimitive(id))))) }
            return
        } catch (e: ApiError) { if (e.status != TAKEN) throw e } // Google remembers the ids of deleted events; writing over it brings it back
        calls.send(http) { url(event(cal, id).build()).put(body(event)) }
    }

    /** [etag]: only while the event is still the one with this mark; otherwise Google answers [CHANGED]. */
    suspend fun remove(cal: String, id: String, etag: String? = null) { try { calls.send(http) { url(event(cal, id).build()).delete().also { if (etag != null) it.header("If-Match", etag) } } } catch (e: ApiError) { if (e.status != GONE) throw e } }

    companion object {
        const val GONE = 404
        const val TAKEN = 409
        const val CHANGED = 412
        const val ADDED = "@group.calendar.google.com"

        internal fun error(code: Int, body: String): ApiError {
            val err = runCatching { LiforaJson.parseToJsonElement(body).jsonObject["error"] as? JsonObject }.getOrNull()
            val reason = (((err?.get("errors") as? JsonArray)?.firstOrNull() as? JsonObject)?.get("reason") as? JsonPrimitive)?.contentOrNull.orEmpty()
            return when {
                code == 401 || reason == "insufficientPermissions" || reason == "authError" || "ACCESS_TOKEN_SCOPE_INSUFFICIENT" in body -> ApiError.signIn()
                code == 429 || reason in listOf("rateLimitExceeded", "userRateLimitExceeded", "quotaExceeded") -> ApiError(429, "Google Calendar is busy. Lifora will go on by itself.")
                reason == "accessNotConfigured" || "SERVICE_DISABLED" in body -> ApiError(403, "Google Calendar is not switched on for Lifora yet.")
                code == 404 || code == 410 -> ApiError(GONE, "The Lifora calendar is no longer in Google Calendar.")
                code == TAKEN -> ApiError(TAKEN, "This event is there already.")
                else -> ApiError(code, "Google Calendar did not answer as expected ($code). Lifora will try again.")
            }
        }
    }
}
