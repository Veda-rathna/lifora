package com.lifora.app.assist

import com.lifora.app.platform.APP_VERSION
import com.lifora.app.platform.Startup
import com.lifora.app.platform.moveOver
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes the connection to Lifora where each assistant looks for it. Claude gets a file to open, because it asks the person itself; the two others read a
 * settings file, of which only Lifora's own part is touched.
 */
class AssistApps(private val dir: File, private val home: File = File(System.getProperty("user.home")), private val program: String? = Startup.program, private val codexHome: String? = System.getenv("CODEX_HOME")) {
    /** Only an installed Lifora can be started by an assistant. */
    val possible get() = program != null

    /** Where Claude's file is. It holds the key, so it goes once Claude has used it ([tidy]). */
    val claudeFile = File(File(dir, "assistants"), "Lifora.mcpb")
    private val codex = File(codexHome?.takeIf { it.isNotBlank() }?.let(::File) ?: File(home, ".codex"), "config.toml")
    private val antigravity = File(home, ".gemini/config/mcp_config.json")

    /** Throws [AssistError] with words for the person when the other app's settings cannot be changed. */
    fun connect(a: Assistant, key: String) {
        val program = program ?: throw AssistError("Install Lifora first; this copy runs without being installed.")
        try {
            when (a) {
                Assistant.CLAUDE -> { claudeFile.parentFile.mkdirs(); claudeFile.writeBytes(bundle(program, key)) }
                Assistant.CHATGPT -> save(codex, toml(codex.textOr(""), program, key))
                Assistant.GEMINI -> save(antigravity, json(antigravity.textOr(""), program, key))
            }
        } catch (e: java.io.IOException) { throw AssistError("Lifora could not write the settings of ${a.label}: ${e.message}") }
    }

    fun remove(a: Assistant) {
        when (a) {
            Assistant.CLAUDE -> tidy()
            Assistant.CHATGPT -> if (codex.exists()) codex.readText().let { t -> cut(t).let { if (it != t) save(codex, it) } }
            Assistant.GEMINI -> if (antigravity.exists()) antigravity.readText().let { t -> json(t, null, null).let { if (it != t) save(antigravity, it) } }
        }
    }

    fun tidy() { claudeFile.delete() }

    private fun File.textOr(other: String) = if (exists()) readText() else other

    /** In one step, with the text of before beside it. A link to a file elsewhere stays a link. */
    private fun save(to: File, text: String) {
        val f = to.canonicalFile
        f.parentFile.mkdirs()
        if (f.exists()) f.copyTo(File(f.parentFile, f.name + ".before-lifora"), overwrite = true)
        val t = File(f.parentFile, f.name + ".lifora-new"); t.writeText(text)
        if (!moveOver(t, f)) { t.delete(); throw java.io.IOException("the file is in use") }
    }

    companion object {
        private val HEAD = Regex("""^\s*\[{1,2}\s*([^\]]+?)\s*]{1,2}\s*(#.*)?$""")
        private val OURS = Regex("""mcp_servers\s*\.\s*["']?lifora["']?(\s*\..*)?""")
        private val pretty = Json { prettyPrint = true }

        /** [t] without the part Lifora wrote. */
        internal fun cut(t: String): String {
            var ours = false
            val left = t.split("\n").filter { line -> HEAD.find(line)?.let { ours = OURS.matches(it.groupValues[1]) }; !ours }
            return if (left.size == t.split("\n").size) t else left.joinToString("\n").trimEnd().let { if (it.isEmpty()) "" else it + "\n" }
        }

        internal fun toml(old: String, program: String, key: String): String {
            // written the short way, which cannot stand beside a part of its own
            if (Regex("""(?m)^\s*(mcp_servers\s*=|mcp_servers\s*\.\s*["']?lifora["']?\s*(=|\.)|["']?lifora["']?\s*=)""").containsMatchIn(old)) throw AssistError("ChatGPT's settings are written in a way Lifora does not change. Add Lifora there by hand, or take out its old entry first.")
            fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
            val rest = cut(old).trimEnd()
            return (if (rest.isEmpty()) "" else rest + "\n\n") + "[mcp_servers.lifora]\ncommand = ${q(program)}\nargs = [${q(Bridge.FLAG)}, ${q(key)}]\n# asks before Lifora is changed\ndefault_tools_approval_mode = \"writes\"\n"
        }

        /** With [program] null the entry is taken out. */
        internal fun json(old: String, program: String?, key: String?): String {
            val bad = AssistError("Antigravity's settings file cannot be read, so Lifora left it as it is.")
            val o = if (old.isBlank()) JsonObject(emptyMap()) else runCatching { Json.parseToJsonElement(old) }.getOrNull() as? JsonObject ?: throw bad
            val servers = when (val s = o["mcpServers"]) { null -> JsonObject(emptyMap()); is JsonObject -> s; else -> throw bad }
            if (program == null && "lifora" !in servers) return old
            val next = if (program == null) servers - "lifora" else servers + ("lifora" to buildJsonObject { put("command", program); put("args", JsonArray(listOf(JsonPrimitive(Bridge.FLAG), JsonPrimitive(key)))) })
            return pretty.encodeToString(JsonObject.serializer(), JsonObject(o + ("mcpServers" to JsonObject(next)))) + "\n"
        }

        /** Claude's extension file: a zip with a manifest. It holds no program; it says which one to start. */
        internal fun bundle(program: String, key: String): ByteArray {
            val manifest = buildJsonObject {
                put("manifest_version", "0.3"); put("name", "lifora"); put("display_name", "Lifora"); put("version", APP_VERSION)
                put("description", "Your tasks, calendar, habits and goals from Lifora on this computer. Money only if you allow it in Lifora.")
                put("author", buildJsonObject { put("name", "Lifora") }); put("icon", "icon.png")
                put("server", buildJsonObject {
                    put("type", "binary"); put("entry_point", "about.txt")
                    put("mcp_config", buildJsonObject { put("command", program); put("args", JsonArray(listOf(JsonPrimitive(Bridge.FLAG), JsonPrimitive(key)))); put("env", JsonObject(emptyMap())) })
                })
                put("tools", JsonArray(AssistTools.ALL.map { t -> buildJsonObject { put("name", t.name); put("description", t.about) } }))
                put("compatibility", buildJsonObject { put("platforms", JsonArray(listOf("darwin", "win32", "linux").map(::JsonPrimitive))) })
            }
            val out = java.io.ByteArrayOutputStream()
            ZipOutputStream(out).use { z ->
                fun add(name: String, b: ByteArray) { z.putNextEntry(ZipEntry(name)); z.write(b); z.closeEntry() }
                add("manifest.json", pretty.encodeToString(JsonObject.serializer(), manifest).toByteArray())
                add("about.txt", "This connects Claude to Lifora on this computer. The key inside is yours: do not give this file to anyone.\n".toByteArray())
                AssistApps::class.java.getResourceAsStream("/lifora.png")?.use { add("icon.png", it.readBytes()) }
            }
            return out.toByteArray()
        }
    }
}
