package com.lifora.app.data

import com.lifora.app.platform.DEVICE
import com.lifora.app.core.LiforaJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * One file in Lifora's hidden folder. [props] are the small labels Lifora puts on it. They are written twice: as Drive's appProperties, all that
 * versions up to 3.3 know, and as properties. Google ties appProperties to the client that wrote them, and the phone app and the computer app are two
 * clients, so only properties are sure to be readable by both. [forAll]: it has those.
 */
data class DriveFile(val id: String, val createdTime: String, val props: Map<String, String>, val forAll: Boolean = true)

/**
 * Google Drive (REST v3), only the hidden "app data" folder that belongs to Lifora in the person's own Drive. The app cannot
 * see any of their other files. [token] gives an access token; [expired] is told when Google refuses one.
 */
class Drive(
    private val token: suspend () -> String,
    private val expired: suspend (String) -> Unit = {},
    base: String = "https://www.googleapis.com",
    client: OkHttpClient = HTTP,
) {
    private val http = client
    /** Adding a file must not be repeated behind our back: it could be there twice. */
    private val once = client.newBuilder().retryOnConnectionFailure(false).build()
    private val api = base.trimEnd('/') + "/drive/v3"
    private val upload = base.trimEnd('/') + "/upload/drive/v3/files"

    /** Runs a request with a token. A refused token is thrown away and tried once more with a new one. */
    private suspend fun send(by: OkHttpClient = http, build: Request.Builder.() -> Request.Builder): ByteArray {
        var again = true
        while (true) {
            val t = token()
            val (code, body) = withContext(Dispatchers.IO) {
                try { by.newCall(build(Request.Builder()).header("Authorization", "Bearer $t").build()).execute().use { it.code to (it.body?.bytes() ?: ByteArray(0)) } }
                catch (_: IOException) { throw ApiError.offline() }
            }
            if (code in 200..299) return body
            val e = error(code, body.toString(Charsets.UTF_8))
            if (e.status != ApiError.SIGN_IN || !again) throw e
            again = false
            expired(t)
        }
    }

    private fun json(b: ByteArray): JsonObject =
        runCatching { LiforaJson.parseToJsonElement(b.toString(Charsets.UTF_8)).jsonObject }.getOrNull() ?: throw ApiError.offline() // not Google: a Wi-Fi sign-in page, a proxy

    /** The person's name and email address. */
    suspend fun about(): Pair<String, String> {
        val u = json(send { url("$api/about?fields=user(displayName,emailAddress)") })["user"] as? JsonObject ?: throw ApiError.offline()
        return u.text("displayName") to u.text("emailAddress").ifEmpty { throw ApiError(500, "Google did not say which account this is. Please try again.") }
    }

    /** Every file whose label [KIND] is [kind]. A saved copy whose labels this app cannot read stops everything: going on would start a second history beside it. */
    suspend fun list(kind: String): List<DriveFile> {
        val out = mutableListOf<DriveFile>()
        var page: String? = null
        do {
            val u = "$api/files".toHttpUrl().newBuilder()
                .addQueryParameter("spaces", "appDataFolder").addQueryParameter("pageSize", "1000")
                .addQueryParameter("q", "(appProperties has { key='$KIND' and value='$kind' } or properties has { key='$KIND' and value='$kind' }${if (kind == STATE) " or name = '$STATE_NAME'" else ""}) and trashed = false")
                .addQueryParameter("fields", "nextPageToken,files(id,createdTime,appProperties,properties)")
                .apply { page?.let { addQueryParameter("pageToken", it) } }.build()
            val o = json(send { url(u) })
            val files = o["files"] as? JsonArray ?: throw ApiError.offline()
            files.forEach { f ->
                f as JsonObject
                fun labels(k: String) = (f[k] as? JsonObject).orEmpty().mapValues { (it.value as? JsonPrimitive)?.contentOrNull.orEmpty() }
                val open = labels("properties")
                val props = labels("appProperties") + open
                if (KIND !in props) throw ApiError(ApiError.OLD_COPY, "Your data was saved by an older Lifora. Update Lifora on your phone and open it once while it is online, then try again here.")
                out += DriveFile(f.text("id"), f.text("createdTime"), props, forAll = KIND in open)
            }
            page = o.text("nextPageToken").ifEmpty { null }
        } while (page != null)
        return out
    }

    /** Adds a file and returns its id. */
    suspend fun create(name: String, type: String, bytes: ByteArray, props: Map<String, String>): String {
        val meta = buildJsonObject {
            put("name", name)
            putJsonArray("parents") { add(JsonPrimitive("appDataFolder")) }
            for (field in listOf("appProperties", "properties")) putJsonObject(field) { for ((k, v) in props) put(k, v) }
        }
        val body: RequestBody = MultipartBody.Builder().setType("multipart/related".toMediaType())
            .addPart(meta.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .addPart(bytes.toRequestBody(type.toMediaTypeSafe())).build()
        return json(send(once) { url("$upload?uploadType=multipart&fields=id").post(body) }).text("id").ifEmpty { throw ApiError.offline() }
    }

    /** Makes the labels of files saved up to 3.3 readable for Lifora on every kind of device ([DriveFile.forAll]). */
    suspend fun openLabels() {
        for (kind in listOf(STATE, FILE)) for (f in list(kind)) if (!f.forAll) {
            val body = buildJsonObject { putJsonObject("properties") { for ((k, v) in f.props) put(k, v) } }
            try {
                send { url("$api/files".toHttpUrl().newBuilder().addPathSegment(f.id).addQueryParameter("fields", "id").build()).patch(body.toString().toRequestBody("application/json; charset=UTF-8".toMediaType())) }
            } catch (e: ApiError) { if (e.status != 404) throw e }
        }
    }

    suspend fun download(id: String): ByteArray = send { url("$api/files".toHttpUrl().newBuilder().addPathSegment(id).addQueryParameter("alt", "media").build()) }

    suspend fun exists(id: String): Boolean =
        try { send { url("$api/files".toHttpUrl().newBuilder().addPathSegment(id).addQueryParameter("fields", "id").build()) }; true } catch (e: ApiError) { if (e.status == 404) false else throw e }

    /** Deletes a file for good; one that is already gone is fine. */
    suspend fun delete(id: String) {
        try { send { url("$api/files".toHttpUrl().newBuilder().addPathSegment(id).build()).delete() } } catch (e: ApiError) { if (e.status != 404) throw e }
    }

    companion object {
        /** The label that says what a file is: [STATE] (all the data) or [FILE] (an attachment). */
        const val KIND = "t"
        const val STATE = "state"
        const val FILE = "file"
        const val STATE_NAME = "lifora.json.gz"

        private val HTTP by lazy {
            OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build()
        }

        private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        private fun String.toMediaTypeSafe() = runCatching { toMediaType() }.getOrElse { "application/octet-stream".toMediaType() }

        /** Google's error answers in the person's words. */
        internal fun error(code: Int, body: String): ApiError {
            val err = runCatching { LiforaJson.parseToJsonElement(body).jsonObject["error"] as? JsonObject }.getOrNull()
            val reason = ((err?.get("errors") as? JsonArray)?.firstOrNull() as? JsonObject)?.text("reason").orEmpty()
            return when {
                code == 401 || reason == "insufficientPermissions" || reason == "authError" -> ApiError.signIn()
                reason == "storageQuotaExceeded" -> ApiError(ApiError.FULL, "Your Google Drive is full. Free up some space there; your changes are safe on this $DEVICE.")
                code == 429 || reason == "rateLimitExceeded" || reason == "userRateLimitExceeded" -> ApiError(429, "Google Drive is busy. Lifora will try again.")
                reason == "accessNotConfigured" || body.contains("SERVICE_DISABLED") -> ApiError(403, "The Google Drive API is not switched on for this app yet.")
                code == 404 -> ApiError(404, "The file is no longer in Google Drive.")
                else -> ApiError(code, "Google Drive did not answer as expected ($code). Lifora will try again.")
            }
        }
    }
}
