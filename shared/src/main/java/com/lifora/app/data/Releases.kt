package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** A version of Lifora that is newer than this one. [file] is the one this device installs, null when there is none or a person has to do it. */
class NewVersion(val version: String, val page: String, val file: ReleaseFile?)

/** One file of a release. [sha256] is its fingerprint: what was downloaded is only installed when it has the same one. */
class ReleaseFile(val name: String, val url: String, val size: Long, val sha256: String)

/** An update that did not go on. [message] is for the person; null when they stopped it themselves. */
class UpdateStopped(message: String?) : Exception(message)

/** Version numbers like 3.10.0. Every app has its own, written behind the first letters of its tag on GitHub: v3.10.0, computer-1.8.0, iphone-1.5.0. */
object Versions {
    private val FORM = Regex("\\d+(\\.\\d+){1,3}")
    private fun parts(v: String) = v.split('.').map { it.toLong() }

    /** Whether [a] comes after [b]; false when one of them is not a version. */
    fun newer(a: String, b: String): Boolean {
        if (!FORM.matches(a) || !FORM.matches(b)) return false
        val x = parts(a); val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) { val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 }); if (d != 0) return d > 0 }
        return false
    }

    /** The highest version among [tags] that begin with [prefix] and hold nothing but a version behind it. */
    fun newest(tags: List<String>, prefix: String): String? =
        tags.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }.filter(FORM::matches).reduceOrNull { a, b -> if (newer(b, a)) b else a }
}

/**
 * Asks GitHub, where Lifora is published, for a newer version. Nothing about the person or their data is sent. Two small questions instead of the list of all
 * releases, which has the text of every page in it: the tags of this app, and only when one of them is newer its release.
 */
class Releases(private val base: String = HOME, private val client: OkHttpClient = GoogleCalls.HTTP) {
    @Serializable private class Tag(val ref: String)
    @Serializable private class Asset(val name: String, val size: Long = 0, val digest: String? = null, @SerialName("browser_download_url") val url: String)
    @Serializable private class Release(@SerialName("html_url") val page: String, val draft: Boolean = false, val prerelease: Boolean = false, val assets: List<Asset> = emptyList())

    /** The newest version after [than], or null. [pick] chooses the name of the file this device needs. Throws [ApiError] without a connection. */
    suspend fun newer(prefix: String, than: String, pick: (List<String>) -> String?): NewVersion? {
        val tags = LiforaJson.decodeFromString(ListSerializer(Tag.serializer()), get("$base/git/matching-refs/tags/$prefix") ?: return null).map { it.ref.removePrefix("refs/tags/") }
        val v = Versions.newest(tags, prefix)?.takeIf { Versions.newer(it, than) } ?: return null
        // a tag whose release is not out yet has none
        val r = LiforaJson.decodeFromString(Release.serializer(), get("$base/releases/tags/$prefix$v") ?: return null)
        if (r.draft || r.prerelease) return null
        val sound = r.assets.filter { SHA.matches(it.digest.orEmpty()) && it.size > 0 }
        val file = pick(sound.map { it.name })?.let { n -> sound.first { it.name == n } }
        return NewVersion(v, r.page, file?.let { ReleaseFile(it.name, it.url, it.size, it.digest!!.removePrefix("sha256:")) })
    }

    private suspend fun get(url: String): String? = withContext(Dispatchers.IO) {
        try {
            client.newCall(Request.Builder().url(url).header("Accept", "application/vnd.github+json").build()).execute().use {
                when (it.code) { 200 -> it.body?.string(); 404 -> null; else -> throw ApiError(it.code, "GitHub did not answer. Try again later.") }
            }
        } catch (_: IOException) { throw ApiError.offline() }
    }

    companion object {
        const val HOME = "https://api.github.com/repos/Veda-rathna/lifora"
        private val SHA = Regex("sha256:[0-9a-f]{64}")
    }
}
