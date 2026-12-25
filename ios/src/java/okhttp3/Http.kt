@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
@file:Suppress("unused")

package okhttp3

import kotlinx.cinterop.convert
import platform.Foundation.NSData
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionTask
import platform.Foundation.NSURLSessionTaskDelegateProtocol
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.darwin.DISPATCH_TIME_FOREVER
import platform.darwin.NSObject
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait
import java.io.IOException
import java.io.toBytes
import java.io.data
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/*
 * The calls of OkHttp that Lifora makes, carried out by the iPhone's own URLSession. As there, execute() waits for the answer, so call it away from the main thread.
 */

class HttpUrl internal constructor(private val start: String, private val path: List<String>, private val query: List<Pair<String, String?>>) {
    val host get() = start.substringAfter("://").substringBefore('/').substringBefore(':')
    val encodedPath get() = "/" + path.joinToString("/")
    fun newBuilder() = Builder(this)
    override fun toString() = start + encodedPath + (if (query.isEmpty()) "" else "?" + query.joinToString("&") { (k, v) -> if (v == null) k else "$k=$v" })

    class Builder internal constructor(private val from: HttpUrl) {
        private val path = from.path.toMutableList()
        private val query = from.query.toMutableList()
        private fun code(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        fun addPathSegment(s: String) = apply { if (path.lastOrNull() == "") path.removeAt(path.lastIndex); path += code(s) }
        fun addQueryParameter(k: String, v: String?) = apply { query += code(k) to v?.let(::code) }
        fun build() = HttpUrl(from.start, path.toList(), query.toList())
    }

    companion object {
        fun String.toHttpUrl(): HttpUrl {
            require(startsWith("https://") || startsWith("http://")) { "Expected URL scheme 'http' or 'https'" }
            val all = substringBefore('#'); val main = all.substringBefore('?')
            val host = main.indexOf('/', main.indexOf("://") + 3).let { if (it < 0) main.length else it }
            require(host > main.indexOf("://") + 3) { "Invalid URL host" }
            return HttpUrl(main.substring(0, host), main.substring(host).removePrefix("/").split('/'), if ('?' !in all) emptyList() else all.substringAfter('?').split('&').filter { it.isNotEmpty() }.map { it.substringBefore('=') to if ('=' in it) it.substringAfter('=') else null })
        }
    }
}

class MediaType private constructor(private val s: String) {
    override fun toString() = s
    companion object {
        private val FORM = Regex("[\\w!#$&^+.*-]+/[\\w!#$&^+.*-]+(\\s*;.*)?")
        fun String.toMediaType(): MediaType { require(FORM.matches(this)) { "No subtype found for: \"$this\"" }; return MediaType(this) }
    }
}

open class RequestBody internal constructor(val type: MediaType?, internal val bytes: ByteArray) {
    companion object {
        fun String.toRequestBody(type: MediaType? = null) = RequestBody(type, encodeToByteArray())
        fun ByteArray.toRequestBody(type: MediaType? = null) = RequestBody(type, this)
    }
}

/** Several bodies in one, each with its own type. */
class MultipartBody private constructor(type: MediaType, bytes: ByteArray) : RequestBody(type, bytes) {
    class Builder {
        private val boundary = java.util.UUID.randomUUID().toString()
        private var type = "multipart/mixed"
        private val parts = mutableListOf<RequestBody>()
        fun setType(t: MediaType) = apply { type = t.toString() }
        fun addPart(b: RequestBody) = apply { parts += b }
        fun build(): MultipartBody {
            val out = java.io.ByteArrayOutputStream()
            for (p in parts) { out.write("--$boundary\r\n${p.type?.let { "Content-Type: $it\r\n" } ?: ""}\r\n".encodeToByteArray()); out.write(p.bytes); out.write("\r\n".encodeToByteArray()) }
            out.write("--$boundary--\r\n".encodeToByteArray())
            return MultipartBody(with(MediaType) { "$type; boundary=$boundary".toMediaType() }, out.toByteArray())
        }
    }
}

class FormBody private constructor(type: MediaType, bytes: ByteArray) : RequestBody(type, bytes) {
    class Builder {
        private val fields = mutableListOf<String>()
        fun add(k: String, v: String) = apply { fields += URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8") }
        fun build() = FormBody(with(MediaType) { "application/x-www-form-urlencoded".toMediaType() }, fields.joinToString("&").encodeToByteArray())
    }
}

class Request private constructor(internal val url: String, internal val method: String, internal val headers: Map<String, String>, internal val body: RequestBody?) {
    class Builder {
        private var url = ""
        private var method = "GET"
        private var body: RequestBody? = null
        private val headers = LinkedHashMap<String, String>()
        fun url(u: String) = apply { url = u }
        fun url(u: HttpUrl) = url(u.toString())
        fun header(k: String, v: String) = apply { headers[k] = v }
        fun post(b: RequestBody) = apply { method = "POST"; body = b }
        fun put(b: RequestBody) = apply { method = "PUT"; body = b }
        fun patch(b: RequestBody) = apply { method = "PATCH"; body = b }
        fun delete() = apply { method = "DELETE" }
        fun build() = Request(url, method, headers.toMap(), body)
    }
}

class ResponseBody internal constructor(private val b: ByteArray) {
    fun bytes() = b
    fun string() = b.decodeToString()
}
class Response internal constructor(val code: Int, val body: ResponseBody?) : AutoCloseable {
    val isSuccessful get() = code in 200..299
    override fun close() {}
}

class OkHttpClient private constructor(private val b: Builder) {
    constructor() : this(Builder())

    class Builder {
        internal var seconds = 30.0
        internal var redirects = true
        fun connectTimeout(n: Long, u: TimeUnit) = wait(n, u)
        fun readTimeout(n: Long, u: TimeUnit) = wait(n, u)
        fun writeTimeout(n: Long, u: TimeUnit) = wait(n, u)
        /** URLSession has one time limit: how long nothing may come. */
        private fun wait(n: Long, u: TimeUnit) = apply { seconds = maxOf(seconds, n * u.seconds) }
        /** URLSession repeats only what is safe to repeat, never a POST. */
        fun retryOnConnectionFailure(@Suppress("UNUSED_PARAMETER") on: Boolean) = this
        fun followRedirects(on: Boolean) = apply { redirects = on }
        fun build() = OkHttpClient(this)
    }
    fun newBuilder() = Builder().also { it.seconds = b.seconds; it.redirects = b.redirects }

    private val session by lazy {
        val c = NSURLSessionConfiguration.ephemeralSessionConfiguration
        c.timeoutIntervalForRequest = b.seconds
        c.HTTPShouldSetCookies = false
        c.requestCachePolicy = NSURLRequestReloadIgnoringLocalCacheData
        NSURLSession.sessionWithConfiguration(c, if (b.redirects) null else Stay(), null)
    }

    private class Stay : NSObject(), NSURLSessionTaskDelegateProtocol {
        override fun URLSession(session: NSURLSession, task: NSURLSessionTask, willPerformHTTPRedirection: NSHTTPURLResponse, newRequest: NSURLRequest, completionHandler: (NSURLRequest?) -> Unit) = completionHandler(null)
    }

    fun newCall(r: Request) = Call(r)
    inner class Call internal constructor(private val r: Request) {
        fun execute(): Response {
            val q = NSMutableURLRequest(NSURL.URLWithString(r.url) ?: throw IOException("not an address"))
            q.setHTTPMethod(r.method)
            for ((k, v) in r.headers) q.setValue(v, forHTTPHeaderField = k)
            r.body?.let { b -> q.setHTTPBody(b.bytes.data()); b.type?.let { q.setValue(it.toString(), forHTTPHeaderField = "Content-Type") } }
            val done = dispatch_semaphore_create(0.convert())
            var got: NSData? = null; var head: NSHTTPURLResponse? = null; var error: String? = null
            session.dataTaskWithRequest(q) { d, h, e -> got = d; head = h as? NSHTTPURLResponse; error = e?.localizedDescription; dispatch_semaphore_signal(done) }.resume()
            dispatch_semaphore_wait(done, DISPATCH_TIME_FOREVER)
            val h = head
            if (error != null || h == null) throw IOException(error ?: "no answer")
            return Response(h.statusCode.toInt(), ResponseBody(got?.toBytes() ?: ByteArray(0)))
        }
    }
}

/** Only for the old Lifora account, which an iPhone never had: nothing is read. */
class Cookie private constructor(val name: String, val value: String) {
    fun matches(@Suppress("UNUSED_PARAMETER") u: HttpUrl) = false
    companion object { fun parse(@Suppress("UNUSED_PARAMETER") u: HttpUrl, @Suppress("UNUSED_PARAMETER") s: String): Cookie? = null }
}
