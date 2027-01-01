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

/** A version of Lifora that is newer than this one. [file] is the one this device installs, null when there is none or a person has to do it. [test]: only for those who asked for test versions. */
class NewVersion(val version: String, val page: String, val file: ReleaseFile?, val test: Boolean = false)

/** One file of a release. [sha256] is its fingerprint: what was downloaded is only installed when it has the same one. */
class ReleaseFile(val name: String, val url: String, val size: Long, val sha256: String)

/** Thrown while the file for a device is chosen: this release gets it a little later (the files for Macs, docs/PUBLISH.md). Nothing is offered until then. */
class FileComesLater : Exception()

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

    /**
     * The number a test version has in the app of [prefix], read from the [name] of one of its files, or null when that file is for another app. All apps share
     * one page there, and its tag has only Android's number: test-3.14.1 holds Lifora-3.14.1-test.apk, Lifora-1.12.1-test-Windows.exe and Lifora-1.9.1-test-iPhone.ipa.
     */
    fun ofTest(name: String, prefix: String): String? {
        val (number, rest) = TEST_FILE.matchEntire(name)?.destructured ?: return null
        val app = when { rest == ".apk" -> "v"; rest == "-iPhone.ipa" -> "iphone-"; COMPUTERS.any { rest.startsWith(it) } -> "computer-"; else -> null }
        return number.takeIf { app == prefix && FORM.matches(it) }
    }
    private val TEST_FILE = Regex("Lifora-([0-9.]+)-test([.-].+)")
    private val COMPUTERS = listOf("-Windows.", "-Linux.", "-Mac-")
}

/**
 * Asks GitHub, where Lifora is published, for a newer version. Nothing about the person or their data is sent. Two small questions instead of the list of all
 * releases, which has the text of every page in it: the tags of this app, and only when one of them is newer its release.
 */
class Releases(private val base: String = HOME, private val client: OkHttpClient = GoogleCalls.HTTP) {
    @Serializable private class Tag(val ref: String)
    @Serializable private class Asset(val name: String, val size: Long = 0, val digest: String? = null, @SerialName("browser_download_url") val url: String)
    @Serializable private class Release(@SerialName("html_url") val page: String, val draft: Boolean = false, val prerelease: Boolean = false, val assets: List<Asset> = emptyList())

    /**
     * The newest version after [than], or null; also a test version when [tests], as long as no official one is as new. [pick] chooses the name of the file this
     * device needs. Throws [ApiError] without a connection.
     */
    suspend fun newer(prefix: String, than: String, tests: Boolean = false, pick: (List<String>) -> String?): NewVersion? {
        val official = official(prefix, than, pick)
        if (!tests) return official
        val test = try { test(prefix, than, pick) } catch (e: ApiError) { if (official == null) throw e else null }
        return if (test != null && (official == null || Versions.newer(test.version, official.version))) test else official
    }

    private suspend fun official(prefix: String, than: String, pick: (List<String>) -> String?): NewVersion? {
        val v = Versions.newest(tags(prefix), prefix)?.takeIf { Versions.newer(it, than) } ?: return null
        // a tag whose release is not out yet has none
        val r = LiforaJson.decodeFromString(Release.serializer(), get("$base/releases/tags/$prefix$v") ?: return null)
        if (r.draft || r.prerelease) return null
        return try { NewVersion(v, r.page, file(r, pick)) } catch (_: FileComesLater) { null }
    }

    /** Test versions are pre-releases with tags of their own (docs/UPDATES.md). One may leave this app out, then the one before it counts. */
    private suspend fun test(prefix: String, than: String, pick: (List<String>) -> String?): NewVersion? {
        val left = tags(TESTS).toMutableList()
        repeat(TESTS_ASKED) {
            val newest = TESTS + (Versions.newest(left, TESTS) ?: return null)
            left -= newest
            val r = get("$base/releases/tags/$newest")?.let { LiforaJson.decodeFromString(Release.serializer(), it) }
            val v = if (r == null || r.draft || !r.prerelease) null else r.assets.firstNotNullOfOrNull { Versions.ofTest(it.name, prefix) }
            if (v != null) return if (Versions.newer(v, than)) try { NewVersion(v, r!!.page, file(r, pick), test = true) } catch (_: FileComesLater) { null } else null
        }
        return null
    }

    private suspend fun tags(prefix: String): List<String> =
        get("$base/git/matching-refs/tags/$prefix")?.let { a -> LiforaJson.decodeFromString(ListSerializer(Tag.serializer()), a).map { it.ref.removePrefix("refs/tags/") } }.orEmpty()

    private fun file(r: Release, pick: (List<String>) -> String?): ReleaseFile? {
        val sound = r.assets.filter { SHA.matches(it.digest.orEmpty()) && it.size > 0 }
        return pick(sound.map { it.name })?.let { n -> sound.first { it.name == n } }?.let { ReleaseFile(it.name, it.url, it.size, it.digest!!.removePrefix("sha256:")) }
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
        const val TESTS = "test-"
        /** So many pages of test versions are asked for at most. */
        private const val TESTS_ASKED = 3
        private val SHA = Regex("sha256:[0-9a-f]{64}")
    }
}
