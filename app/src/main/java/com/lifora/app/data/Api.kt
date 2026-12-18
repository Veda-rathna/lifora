package com.lifora.app.data

import android.content.Context
import com.lifora.app.core.LiforaJson
import com.lifora.app.model.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** A failed call. status 0 = no connection; 401 = signed out; 409 = changed on another device. */
class ApiError(val status: Int, message: String, val body: JsonObject? = null) : Exception(message)

/**
 * The Lifora server (the same Vercel API the web app uses). Sign-in is the HttpOnly session cookie
 * the server sets; it is kept on this device by [PrefsCookieJar] so the app stays signed in.
 */
class Api(private val base: String, cookieJar: CookieJar, client: OkHttpClient? = null) {
    private val http = (client?.newBuilder() ?: OkHttpClient.Builder())
        .cookieJar(cookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json".toMediaType()

    suspend fun call(method: String, path: String, body: JsonElement? = null): JsonObject = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(base.trimEnd('/') + path)
            .method(method, body?.let { LiforaJson.encodeToString(JsonElement.serializer(), it).toRequestBody(jsonType) })
            .header("accept", "application/json")
            .build()
        val res = try { http.newCall(req).execute() } catch (e: IOException) { throw ApiError(0, "No internet connection.") }
        res.use {
            val text = it.body?.string().orEmpty()
            val parsed = runCatching { LiforaJson.parseToJsonElement(text).jsonObject }.getOrNull()
            val data = parsed ?: JsonObject(emptyMap())
            if (!it.isSuccessful) throw ApiError(it.code, (data["error"] as? JsonPrimitive)?.contentOrNull ?: "Error ${it.code}", data)
            // every answer of the server is a JSON object: anything else (a Wi-Fi sign-in page, a proxy) is not the server
            if (parsed == null) throw ApiError(0, "No internet connection.")
            data
        }
    }

    private fun user(o: JsonObject): User =
        o["user"]?.let { u -> runCatching { LiforaJson.decodeFromJsonElement<User>(u) }.getOrNull() } ?: throw ApiError(0, "No internet connection.")

    suspend fun me(): User = user(call("GET", "/api/me"))
    suspend fun login(email: String, password: String): User = user(call("POST", "/api/auth/login", buildJsonObject { put("email", email); put("password", password) }))
    suspend fun signup(email: String, password: String, name: String): User =
        user(call("POST", "/api/auth/signup", buildJsonObject { put("email", email); put("password", password); put("name", name) }))
    suspend fun logout() { call("POST", "/api/auth/logout", JsonObject(emptyMap())) }

    /** The account's whole data document and its revision (data is null for a brand-new account). */
    suspend fun getState(): Pair<JsonObject?, Int> {
        val o = call("GET", "/api/state")
        // a brand-new account answers data: null; an answer without it must not be taken for one
        if (!o.containsKey("data")) throw ApiError(0, "No internet connection.")
        return (o["data"].takeIf { it != null && it != JsonNull } as? JsonObject) to (o["rev"]?.jsonPrimitive?.intOrNull ?: 0)
    }

    /** Saves the document if the server still has [baseRev]; otherwise throws ApiError(409) whose body has the newer data and rev. */
    suspend fun putState(data: JsonObject, baseRev: Int): Int =
        call("PUT", "/api/state", buildJsonObject { put("data", data); put("baseRev", baseRev) })["rev"]?.jsonPrimitive?.intOrNull
            ?: throw ApiError(0, "No internet connection.")

    // Google Calendar (the server does the syncing; the app asks and shows the result)
    suspend fun googleStatus() = call("GET", "/api/google/status")
    suspend fun googleSync() = call("POST", "/api/google/sync", JsonObject(emptyMap()))
    suspend fun googlePreview() = call("POST", "/api/google/preview", JsonObject(emptyMap()))
    suspend fun googleStart(allow: Int) = call("POST", "/api/google/start", buildJsonObject { put("allow", allow) })
    suspend fun googlePause() = call("POST", "/api/google/pause", JsonObject(emptyMap()))
    suspend fun googleUndo() = call("POST", "/api/google/undo", JsonObject(emptyMap()))
    suspend fun googleRemove(tasks: Boolean) = call("POST", "/api/google/remove", buildJsonObject { put("tasks", tasks) })
    suspend fun googleDisconnect() = call("POST", "/api/google/disconnect", JsonObject(emptyMap()))

    // Browser hand-off (docs/GOOGLE_SIGNIN.md; these two need the server change described there)
    /** A short-lived ticket that lets the system browser start connecting Google Calendar for the signed-in person. */
    suspend fun googleConnectTicket(): String = call("POST", "/api/google/connect-link", JsonObject(emptyMap()))["ticket"]!!.jsonPrimitive.content
    /** Trades the one-time code the browser brought back for a session (the cookie is stored like after a password sign-in). */
    suspend fun googleSignInExchange(code: String, verifier: String): User =
        user(call("POST", "/api/auth/google/exchange", buildJsonObject { put("code", code); put("verifier", verifier) }))
    /** Where the system browser is sent (absolute URLs on the server). */
    fun url(path: String) = base.trimEnd('/') + path

    // Attachments (files kept on the server; base64 body as on the web)
    suspend fun uploadFile(name: String, type: String, base64: String) =
        call("POST", "/api/attachments", buildJsonObject { put("name", name); put("type", type); put("data", base64) })
    suspend fun deleteFile(id: String) { call("DELETE", "/api/attachments?id=" + java.net.URLEncoder.encode(id, "UTF-8")) }
    fun fileUrl(id: String) = base.trimEnd('/') + "/api/attachments?id=" + java.net.URLEncoder.encode(id, "UTF-8")

    /** Lets other code (image loading, downloads) reuse the signed-in client. */
    val client: OkHttpClient get() = http
}

/** Keeps the server's cookies (the sign-in session) in this app's private storage. */
class PrefsCookieJar(context: Context) : CookieJar {
    private val prefs = context.getSharedPreferences("lifora.cookies", Context.MODE_PRIVATE)
    private val lock = Any()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) = synchronized(lock) {
        val all = load().filter { old -> cookies.none { it.name == old.name && it.domain == old.domain && it.path == old.path } } + cookies
        val live = all.filter { it.expiresAt > System.currentTimeMillis() }
        // each entry keeps its domain first, so host-only cookies parse back to the right site
        prefs.edit().putStringSet("all", live.map { it.domain + "\t" + it.toString() }.toSet()).apply()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) { load().filter { it.matches(url) && it.expiresAt > System.currentTimeMillis() } }

    fun clear() = synchronized(lock) { prefs.edit().clear().apply() }

    private fun load(): List<Cookie> = prefs.getStringSet("all", emptySet()).orEmpty().mapNotNull { s ->
        val tab = s.indexOf('\t')
        if (tab <= 0) return@mapNotNull null
        Cookie.parse("https://${s.substring(0, tab)}/".toHttpUrl(), s.substring(tab + 1))
    }
}
