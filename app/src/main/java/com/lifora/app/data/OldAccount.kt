package com.lifora.app.data

import android.content.Context
import com.lifora.app.core.LiforaJson
import com.lifora.app.model.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * The move away from the old Lifora account. Up to 2.7 the app kept its data on the web app's server; since 3.0 the two have nothing to
 * do with each other. An updated phone brings its data along: what is on the phone at once ([localCopy]), and once, when there is a connection, the latest
 * copy and the attached files from the account ([latest], [file]). It only ever reads there, then [forget]s the sign-in for good.
 */
class OldAccount(private val context: Context, private val base: String = "https://remember-life-app.vercel.app") {
    /** The file up to 2.7. */
    @Serializable private data class OldCache(val local: JsonObject, val base: JsonObject)
    data class Local(val data: JsonObject, val lastShared: JsonObject)

    private val cookies = context.getSharedPreferences("lifora.cookies", Context.MODE_PRIVATE)
    private fun cache(u: User) = File(context.filesDir, "data/cache-${u.id}.json")
    private val outbox = File(context.filesDir, "outbox")

    fun localCopy(u: User): Local? =
        runCatching { LiforaJson.decodeFromString(OldCache.serializer(), cache(u).readText()) }.getOrNull()?.takeIf { it.local.isNotEmpty() }?.let { Local(it.local, it.base) }

    /** Files that were still waiting to be uploaded: id to bytes. */
    fun waitingFiles(): Map<String, ByteArray> =
        outbox.listFiles { f -> f.name.endsWith(".bin") }.orEmpty().mapNotNull { f -> runCatching { f.name.removeSuffix(".bin") to f.readBytes() }.getOrNull() }.toMap()

    /** The latest copy in the account; null when it has none. */
    suspend fun latest(): JsonObject? {
        val o = runCatching { LiforaJson.parseToJsonElement(get("/api/state").toString(Charsets.UTF_8)).jsonObject }.getOrElse { throw it as? ApiError ?: ApiError.offline() }
        if (!o.containsKey("data")) throw ApiError.offline()
        return o["data"].takeIf { it != JsonNull } as? JsonObject
    }

    suspend fun file(id: String): ByteArray = get("/api/attachments?id=" + java.net.URLEncoder.encode(id, "UTF-8"))

    /** Forgets the old sign-in and its files on this phone. */
    fun forget(u: User) {
        cookies.edit().clear().apply()
        context.getSharedPreferences("lifora.oauth", Context.MODE_PRIVATE).edit().clear().apply()
        cache(u).delete()
        outbox.deleteRecursively()
    }

    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).followRedirects(false).build()

    private suspend fun get(path: String): ByteArray = withContext(Dispatchers.IO) {
        val url = (base.trimEnd('/') + path).toHttpUrl()
        try {
            http.newCall(Request.Builder().url(url).header("Cookie", signIn(url)).build()).execute().use { r ->
                val b = r.body?.bytes() ?: ByteArray(0)
                if (r.isSuccessful) b else throw ApiError(r.code, "Error ${r.code}")
            }
        } catch (_: IOException) { throw ApiError.offline() }
    }

    /** The saved sign-in cookie, as the old app wrote it: "domain<tab>set-cookie text". */
    private fun signIn(url: HttpUrl): String = cookies.getStringSet("all", emptySet()).orEmpty().mapNotNull { s ->
        val tab = s.indexOf('\t')
        if (tab <= 0) null else Cookie.parse("https://${s.substring(0, tab)}/".toHttpUrl(), s.substring(tab + 1))
    }.filter { it.matches(url) }.joinToString("; ") { "${it.name}=${it.value}" }
}
