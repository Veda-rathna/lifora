package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Together
import com.lifora.app.platform.DEVICE
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.time.Instant

/** Where the two files of Lifora and Social Link are ([TogetherSync]). Every call throws [ApiError]; 404 when a file is not there any more. */
interface SharedFiles {
    /** [mark] changes with the content. [own]: it belongs to the person, and is not one that somebody else shared with them. */
    data class Look(val size: Long, val mark: String, val trashed: Boolean, val own: Boolean = true)
    data class Made(val mine: String, val theirs: String)

    /** Makes the folder with both files. */
    suspend fun make(mine: ByteArray, theirs: ByteArray): Made
    suspend fun look(id: String): Look
    suspend fun read(id: String): ByteArray
    /** Replaces what is in the file, which keeps its id, and returns the new [Look.mark]. */
    suspend fun write(id: String, bytes: ByteArray): String
}

/** The folder in the person's own Google Drive that they can see. With the permission drive.file Lifora reaches only what it made or what the person picked for it. */
class SharedDrive(token: suspend () -> String, expired: suspend (String) -> Unit = {}, base: String = "https://www.googleapis.com", client: OkHttpClient = GoogleCalls.HTTP) : SharedFiles {
    private val http = client
    private val once = client.newBuilder().retryOnConnectionFailure(false).build()
    private val api = base.trimEnd('/') + "/drive/v3/files"
    private val upload = base.trimEnd('/') + "/upload/drive/v3/files"
    private val calls = GoogleCalls(token, expired, Drive::error)

    private fun json(b: ByteArray): JsonObject = runCatching { LiforaJson.parseToJsonElement(b.decodeToString()).jsonObject }.getOrNull() ?: throw ApiError.offline()
    private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun url(base: String, id: String, vararg q: Pair<String, String>) = base.toHttpUrl().newBuilder().addPathSegment(id).apply { for ((k, v) in q) addQueryParameter(k, v) }.build()

    override suspend fun make(mine: ByteArray, theirs: ByteArray): SharedFiles.Made {
        val folder = json(calls.send(once) { url("$api?fields=id").post(buildJsonObject { put("name", Together.FOLDER); put("mimeType", "application/vnd.google-apps.folder") }.toString().toRequestBody(JSON)) }).text("id").ifEmpty { throw ApiError.offline() }
        try {
            return SharedFiles.Made(mine = add(Together.MY_FILE, folder, mine), theirs = add(Together.THEIR_FILE, folder, theirs))
        } catch (e: ApiError) {
            // half a folder helps nobody; it was made a moment ago and holds nothing of the person
            runCatching { calls.send(http) { url(url(api, folder)).delete() } }
            throw e
        }
    }

    private suspend fun add(name: String, folder: String, bytes: ByteArray): String {
        val meta = buildJsonObject { put("name", name); put("mimeType", "application/json"); putJsonArray("parents") { add(JsonPrimitive(folder)) } }
        val body = MultipartBody.Builder().setType("multipart/related".toMediaType()).addPart(meta.toString().toRequestBody(JSON)).addPart(bytes.toRequestBody(JSON)).build()
        return json(calls.send(once) { url("$upload?uploadType=multipart&fields=id").post(body) }).text("id").ifEmpty { throw ApiError.offline() }
    }

    override suspend fun look(id: String): SharedFiles.Look {
        val o = json(calls.send(http) { url(url(api, id, "fields" to "size,md5Checksum,trashed,ownedByMe")) })
        return SharedFiles.Look((o["size"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0, o.text("md5Checksum"), (o["trashed"] as? JsonPrimitive)?.booleanOrNull == true, (o["ownedByMe"] as? JsonPrimitive)?.booleanOrNull == true)
    }

    override suspend fun read(id: String): ByteArray = calls.send(http) { url(url(api, id, "alt" to "media")) }

    override suspend fun write(id: String, bytes: ByteArray): String =
        json(calls.send(http) { url(url(upload, id, "uploadType" to "media", "fields" to "md5Checksum")).patch(bytes.toRequestBody(JSON)) }).text("md5Checksum")

    private companion object { val JSON = "application/json; charset=UTF-8".toMediaType() }
}

/** A folder on this device in the place of Google Drive, for trying the connection without Google and without Social Link. The ids of its files tell it apart. */
class PretendDrive(private val dir: File) : SharedFiles {
    private fun file(id: String) = File(dir, id.filter { it.isLetterOrDigit() || it == '-' })
    override suspend fun make(mine: ByteArray, theirs: ByteArray): SharedFiles.Made {
        dir.mkdirs()
        return SharedFiles.Made(ID + Ids.uid(), ID + Ids.uid()).also { file(it.mine).writeBytes(mine); file(it.theirs).writeBytes(theirs) }
    }
    private fun there(id: String) = file(id).takeIf { it.exists() } ?: throw ApiError(404, "The file is no longer on this $DEVICE.")
    override suspend fun look(id: String) = there(id).readBytes().let { SharedFiles.Look(it.size.toLong(), DriveCopy.hash(it.decodeToString()), false) }
    override suspend fun read(id: String): ByteArray = there(id).readBytes()
    override suspend fun write(id: String, bytes: ByteArray): String { there(id).writeBytes(bytes); return DriveCopy.hash(bytes.decodeToString()) }

    companion object {
        private const val ID = Together.PRETEND
        fun owns(id: String) = id.startsWith(ID)
    }
}

/** Plays Social Link for [PretendDrive]: made-up people, and the answers the real one would give. It reads and writes the files only, like the real one. */
class PretendSocialLink(private val files: SharedFiles, private val mine: String, private val theirs: String) {
    private suspend fun open(id: String) = LiforaJson.parseToJsonElement(files.read(id).decodeToString()).jsonObject
    private fun JsonObject.list(k: String): List<JsonObject> = (this[k] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.with(vararg p: Pair<String, JsonElement>) = JsonObject(this + p)
    private suspend fun save(o: JsonObject) {
        val next = o.with("basis" to JsonPrimitive(((o["basis"] as? JsonPrimitive)?.longOrNull ?: 0) + 1), "written" to JsonPrimitive(now()))
        files.write(theirs, next.toString().encodeToByteArray())
    }
    private fun now() = Instant.ofEpochSecond(Instant.now().epochSecond).toString()

    /** Says yes, when it has not yet, and answers what Lifora asks. True when something changed. */
    suspend fun turn(): Boolean {
        val was = open(theirs)
        if (was.text("state") == "off") return false
        var now = if (was.text("state") == "new") hello(was) else was
        val lifora = open(mine)
        val asked = lifora.list("requests")
        val told = now.list("answers").associateBy { it.text("id") }
        val answers = asked.map { r ->
            told[r.text("id")] ?: buildJsonObject {
                val there = now.list("reminders").any { it.text("id") == r.text("of") }
                put("id", r.text("id")); put("ok", there); if (!there) put("why", "gone")
                now = now.with("reminders" to JsonArray(now.list("reminders").map { if (it.text("id") == r.text("of")) it.with("done" to JsonPrimitive(r.text("do") == "tick")) else it }))
            }
        }
        val done = lifora.list("answers").mapTo(HashSet()) { it.text("id") }
        now = now.with("answers" to JsonArray(answers), "requests" to JsonArray(now.list("requests").filter { it.text("id") !in done }))
        if (now == was) return false
        save(now)
        return true
    }

    /** Somebody ticks the first shared task there. False when there is none. */
    suspend fun tick(): Boolean {
        val t = open(mine).list("tasks").firstOrNull { it.text("done") == "false" && it.text("tick") == "true" } ?: return false
        ask("tick", t.text("id")) { put("date", t.text("date")) }
        return true
    }

    /** Somebody says there that the first name Lifora knows is one of the people. */
    suspend fun match(): Boolean {
        val n = open(mine).list("names").firstOrNull() ?: return false
        val people = open(theirs).list("people")
        val p = people.find { Together.plain(it.text("name")) == Together.plain(n.text("name")) } ?: people.firstOrNull() ?: return false
        ask("match", n.text("key")) { put("person", p.text("id")) }
        return true
    }

    suspend fun off() = open(theirs).let { save(JsonObject(Together.envelope(it.text("pair"), Together.THEIRS, "off", 0))) }

    private suspend fun ask(what: String, of: String, more: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) {
        val o = open(theirs)
        save(o.with("requests" to JsonArray(o.list("requests") + buildJsonObject { put("id", Ids.uid()); put("at", now()); put("do", what); put("of", of); more() })))
    }

    private fun hello(was: JsonObject): JsonObject {
        val today = Dates.today()
        fun born(year: String, days: Int) = year + Dates.addDays(today, days).drop(4)
        fun person(id: String, name: String, birthday: String?, nick: String? = null) = buildJsonObject { put("id", id); put("name", name); nick?.let { put("nick", it) }; birthday?.let { put("birthday", it) } }
        fun plan(id: String, title: String, who: List<String>, days: Int, time: String?, more: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) = buildJsonObject {
            put("id", id); put("title", title); putJsonArray("people") { who.forEach { add(JsonPrimitive(it)) } }; put("date", Dates.addDays(today, days)); time?.let { put("time", it) }; more()
        }
        return was.with(
            "state" to JsonPrimitive("on"),
            "people" to buildJsonArray {
                add(person("c_arun", "Arun Kumar", born("1991", 2))); add(person("c_meena", "Meena Lakshmi", born("-", 0), "Meenu")); add(person("c_ravi", "Ravi", null)); add(person("c_sara", "Sara Thomas", born("1988", 40)))
            },
            "joined" to JsonArray(emptyList()),
            "reminders" to buildJsonArray {
                add(plan("e_call", "Call about the trip", listOf("c_ravi"), 0, "18:30") { put("done", false) }); add(plan("e_book", "Give the book back", listOf("c_sara"), 3, null) { put("done", false) })
            },
            "events" to buildJsonArray { add(plan("e_dinner", "Dinner", listOf("c_arun", "c_meena"), 1, "19:00") { put("place", "Besant Nagar") }) },
        )
    }
}
