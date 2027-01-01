package com.lifora.app.assist

import com.lifora.app.platform.APP_VERSION
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * What an assistant starts: `Lifora --assistant <key>`. It speaks the Model Context Protocol, one JSON message on each line of its input and output, and
 * hands every action to the Lifora that is running ([Door]). It opens no window, reads no data itself and ends when the assistant closes its input.
 *
 * It knows both ways the protocol is spoken: the older one that starts with "initialize", and the one of 2026-07-28 where each message stands alone.
 */
class Bridge(private val dir: File, private val key: String, private val out: OutputStream) {
    fun run(input: InputStream) {
        val work = Executors.newCachedThreadPool { r -> Thread(r, "call").apply { isDaemon = true } }
        val lines = input.bufferedReader(Charsets.UTF_8)
        while (true) {
            val line = lines.readLine() ?: break
            if (line.isBlank()) continue
            val msg = runCatching { Json.parseToJsonElement(line) }.getOrNull()
            if (msg == null) { fail(JsonNull, -32700, "This is not JSON"); continue }
            // a call can wait for the person; other messages must not wait for it
            val method = ((msg as? JsonObject)?.get("method") as? JsonPrimitive)?.contentOrNull
            if (method == "initialize" || method == "server/discover") work.execute { Door.call(dir, key, Assistants.HELLO, NONE) }
            if (method == "tools/call") work.execute { answer(msg) } else answer(msg)
        }
        work.shutdown(); work.awaitTermination(3, TimeUnit.SECONDS)
    }

    private fun answer(msg: JsonElement) {
        val o = msg as? JsonObject
        val method = (o?.get("method") as? JsonPrimitive)?.contentOrNull
        val id = o?.get("id")
        if (o == null || method == null) { if (o == null || "result" !in o && "error" !in o) fail(id ?: JsonNull, -32600, "This is not a request"); return }
        if (id == null) return // a notification wants no answer
        val params = o["params"] as? JsonObject ?: NONE
        val asked = ((params["_meta"] as? JsonObject)?.get("io.modelcontextprotocol/protocolVersion") as? JsonPrimitive)?.contentOrNull
        if (asked != null && asked !in NEW + OLD) return fail(id, -32022, "Unsupported protocol version", buildJsonObject { put("supported", strings(NEW + OLD)); put("requested", asked) })
        val alone = asked in NEW || method == "server/discover"
        val result: JsonObject = when (method) {
            "initialize" -> {
                val want = (params["protocolVersion"] as? JsonPrimitive)?.contentOrNull
                buildJsonObject { put("protocolVersion", if (want in OLD) want else OLD.first()); put("capabilities", CAN); put("serverInfo", ME); put("instructions", AssistTools.ABOUT) }
            }
            "server/discover" -> buildJsonObject { put("supportedVersions", strings(NEW + OLD)); put("capabilities", CAN); put("instructions", AssistTools.ABOUT); keep() }
            "ping" -> NONE
            "tools/list" -> buildJsonObject { put("tools", JsonArray(AssistTools.ALL.map(::describe))); if (alone) keep() }
            "tools/call" -> {
                val name = (params["name"] as? JsonPrimitive)?.contentOrNull
                if (name == null || AssistTools.find(name) == null) return fail(id, -32602, "Unknown tool: $name")
                val args = when (val a = params["arguments"]) { null, JsonNull -> NONE; is JsonObject -> a; else -> return fail(id, -32602, "\"arguments\" must be an object") }
                val (text, bad) = Door.call(dir, key, name, args)
                buildJsonObject {
                    put("content", JsonArray(listOf(buildJsonObject { put("type", "text"); put("text", text) })))
                    put("isError", bad)
                }
            }
            else -> return fail(id, -32601, "Lifora does not know $method")
        }
        send(buildJsonObject { put("jsonrpc", "2.0"); put("id", id); put("result", if (alone) JsonObject(result + mapOf("resultType" to JsonPrimitive("complete"), "_meta" to JsonObject(mapOf("io.modelcontextprotocol/serverInfo" to ME)))) else result) })
    }

    /** The same for everybody until Lifora is updated. */
    private fun kotlinx.serialization.json.JsonObjectBuilder.keep() { put("ttlMs", 3_600_000); put("cacheScope", "public") }

    private fun describe(t: AssistTool) = buildJsonObject {
        put("name", t.name); put("title", t.title); put("description", t.about); put("inputSchema", t.args)
        put("annotations", buildJsonObject { put("title", t.title); put("readOnlyHint", !t.changes); if (t.changes) { put("destructiveHint", t.need == Need.DELETE); put("idempotentHint", false) }; put("openWorldHint", false) })
    }

    private fun fail(id: JsonElement, code: Int, why: String, data: JsonObject? = null) =
        send(buildJsonObject { put("jsonrpc", "2.0"); put("id", id); put("error", buildJsonObject { put("code", code); put("message", why); if (data != null) put("data", data) }) })

    private fun send(o: JsonObject) = synchronized(out) { runCatching { out.write((o.toString() + "\n").toByteArray()); out.flush() }; Unit }

    companion object {
        const val FLAG = "--assistant"
        /** The key in what the program was started with, as one word or, since 1.9.0, as two; null when no assistant started it. */
        fun key(args: Array<String>): String? = args.firstNotNullOfOrNull { a -> a.takeIf { it.startsWith("$FLAG=") }?.substringAfter('=') } ?: args.indexOf(FLAG).takeIf { it >= 0 }?.let { args.getOrNull(it + 1).orEmpty() }
        private val NEW = listOf("2026-07-28")
        private val OLD = listOf("2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05", "2024-10-07")
        private val NONE = JsonObject(emptyMap())
        private val ME = buildJsonObject { put("name", "lifora"); put("title", "Lifora"); put("version", APP_VERSION) }
        private val CAN = buildJsonObject { put("tools", NONE) }
        private fun strings(l: List<String>) = JsonArray(l.map(::JsonPrimitive))
    }
}

/** The way from a [Bridge] into the running Lifora: a connection inside this computer only. The file [note] says where it is while assistants are on. */
object Door {
    val HERE: InetAddress get() = InetAddress.getByName("127.0.0.1")
    /** Longer than Lifora waits for the person ([Assistants.WAIT_MS]). */
    private const val PATIENCE_MS = 60_000
    const val LONGEST = 1_000_000

    fun note(dir: File) = File(dir, "assistant.door")

    /** The answer, and whether it says that it did not work. */
    fun call(dir: File, key: String, tool: String, args: JsonObject): Pair<String, Boolean> {
        val closed = "Lifora is not open, or AI assistants are off in its settings. Ask the person to open Lifora on this computer, then try again." to true
        val (port, word) = runCatching { note(dir).readText().trim().split(' ') }.getOrNull()?.takeIf { it.size == 2 } ?: return closed
        val socket = runCatching { Socket(HERE, port.toInt()) }.getOrNull() ?: return closed
        return socket.use { s ->
            runCatching {
                s.soTimeout = 5_000
                val reader = s.getInputStream().bufferedReader()
                // another program may have this port by now; the key is only for Lifora, which knows the word
                if (reader.readLine() != word) return closed
                s.soTimeout = PATIENCE_MS
                s.getOutputStream().apply { write((buildJsonObject { put("key", key); put("tool", tool); put("args", args) }.toString() + "\n").toByteArray()); flush() }
                val o = Json.parseToJsonElement(reader.readLine()) as JsonObject
                (o["text"] as JsonPrimitive).content to ((o["error"] as? JsonPrimitive)?.booleanOrNull == true)
            }.getOrElse { "Lifora did not answer. Use a list tool to see whether the change was made before you try again." to true }
        }
    }
}
