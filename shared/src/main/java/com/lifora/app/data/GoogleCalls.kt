package com.lifora.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** How [Drive] and [GoogleCalendarApi] talk to Google. [token] gives an access token, [expired] is told when Google refuses one, [error] puts an error answer in words. */
internal class GoogleCalls(private val token: suspend () -> String, private val expired: suspend (String) -> Unit, private val error: (code: Int, body: String) -> ApiError) {
    /** Runs a request with a token. A refused token is thrown away and tried once more with a new one. */
    suspend fun send(by: OkHttpClient, build: Request.Builder.() -> Request.Builder): ByteArray {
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

    companion object {
        val HTTP by lazy {
            OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build()
        }
    }
}
