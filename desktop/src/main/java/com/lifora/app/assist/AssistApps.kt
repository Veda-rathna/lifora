package com.lifora.app.assist

import com.lifora.app.platform.IS_MAC
import com.lifora.app.platform.IS_WINDOWS
import com.lifora.app.platform.Startup
import com.lifora.app.platform.moveOver
import com.lifora.app.platform.openOutside
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

/**
 * Writes the connection to Lifora where each assistant looks for it. Of its settings only Lifora's own part is touched. Grok Bot reads no such file: there
 * the person copies two lines into the app ([command] and [argument]).
 */
class AssistApps(
    private val dir: File, private val home: File = File(System.getProperty("user.home")), val program: String? = Startup.program,
    private val env: (String) -> String? = System::getenv, private val claude: OtherApp = ClaudeApp,
) {
    /** Only an installed Lifora can be started by an assistant. */
    val possible get() = program != null

    private fun env(k: String, other: File) = env(k)?.takeIf { it.isNotBlank() }?.let(::File) ?: other
    private val codex get() = File(env("CODEX_HOME", File(home, ".codex")), "config.toml")
    private val antigravity get() = File(home, ".gemini/config/mcp_config.json")
    private val packages get() = File(env("LOCALAPPDATA", File(home, "AppData/Local")), "Packages")
    private fun packaged(start: String) = packages.listFiles { f -> f.isDirectory && f.name.startsWith(start) }.orEmpty().toList()

    /** Claude's folders on this computer. From the Windows Store it has one of its own and does not look into the usual one; which is in use cannot be seen from outside, so each gets the connection. */
    private fun claudeDirs(): List<File> {
        val usual = when { IS_WINDOWS -> File(env("APPDATA", File(home, "AppData/Roaming")), "Claude"); IS_MAC -> File(home, "Library/Application Support/Claude"); else -> File(env("XDG_CONFIG_HOME", File(home, ".config")), "Claude") }
        return packaged("Claude_").map { File(it, "LocalCache/Roaming/Claude") } + listOf(usual).filter { it.isDirectory }
    }
    private fun claudeFiles() = claudeDirs().map { File(it, "claude_desktop_config.json") }

    /** Whether the app of [a] seems to be on this computer; null when Lifora cannot tell. */
    fun found(a: Assistant): Boolean? = when (a) {
        Assistant.CLAUDE -> claudeDirs().isNotEmpty()
        Assistant.CHATGPT -> codex.parentFile.isDirectory || packaged("OpenAI.").isNotEmpty()
        Assistant.GEMINI -> listOf(".gemini/antigravity", ".gemini/antigravity-ide", ".antigravity", ".antigravity-ide").any { File(home, it).isDirectory }
        Assistant.GROK -> null
    }

    /**
     * Throws [AssistError] with words for the person when the other app's settings cannot be changed. True when the app was opened with it and nothing is left to
     * do. Takes a few seconds for Claude, which reads its settings only when it starts and may write them when it ends, so it is closed first.
     */
    fun connect(a: Assistant, key: String): Boolean {
        val program = program ?: throw AssistError("Install Lifora first; this copy runs without being installed.")
        try {
            when (a) {
                Assistant.CLAUDE -> {
                    claude.stop()
                    val done = runCatching { for (f in claudeFiles().ifEmpty { throw AssistError("Lifora did not find Claude on this computer.") }) save(f, json(a, f.textOr(""), program, key)) }
                    val open = claude.start()
                    done.getOrThrow()
                    return open
                }
                Assistant.CHATGPT -> save(codex, toml(codex.textOr(""), program, key))
                Assistant.GEMINI -> save(antigravity, json(a, antigravity.textOr(""), program, key))
                Assistant.GROK -> {}
            }
        } catch (e: java.io.IOException) { throw AssistError("Lifora could not write the settings of ${a.label}: ${e.message}") }
        return false
    }

    fun remove(a: Assistant) {
        when (a) {
            Assistant.CLAUDE -> claudeFiles().forEach { out(a, it) }
            Assistant.CHATGPT -> if (codex.exists()) codex.readText().let { t -> cut(t).let { if (it != t) save(codex, it) } }
            Assistant.GEMINI -> out(a, antigravity)
            Assistant.GROK -> {}
        }
    }
    private fun out(a: Assistant, f: File) { if (f.exists()) f.readText().let { t -> json(a, t, null, null).let { if (it != t) save(f, it) } } }

    /** Lifora 1.9.0 gave Claude a file with the key in it, which is not used any more. */
    fun tidy() { File(dir, "assistants").deleteRecursively() }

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
            return (if (rest.isEmpty()) "" else rest + "\n\n") + "[mcp_servers.lifora]\ncommand = ${q(program)}\nargs = [${q(argument(key))}]\n# asks before Lifora is changed\ndefault_tools_approval_mode = \"writes\"\n"
        }

        /** With [program] null the entry is taken out. */
        internal fun json(a: Assistant, old: String, program: String?, key: String?): String {
            val bad = AssistError("The settings file of ${a.app} cannot be read, so Lifora left it as it is.")
            val o = if (old.isBlank()) JsonObject(emptyMap()) else runCatching { Json.parseToJsonElement(old) }.getOrNull() as? JsonObject ?: throw bad
            val servers = when (val s = o["mcpServers"]) { null -> JsonObject(emptyMap()); is JsonObject -> s; else -> throw bad }
            if (program == null && "lifora" !in servers) return old
            val next = if (program == null) servers - "lifora" else servers + ("lifora" to buildJsonObject { put("command", program); put("args", JsonArray(listOf(JsonPrimitive(argument(key!!))))) })
            return pretty.encodeToString(JsonObject.serializer(), JsonObject(o + ("mcpServers" to JsonObject(next)))) + "\n"
        }

        /** One word without spaces, so it stays whole however an app reads its line of arguments. */
        fun argument(key: String) = "${Bridge.FLAG}=$key"
    }
}

/** An app that is closed and opened for the person. */
interface OtherApp {
    fun stop()
    /** False when Lifora does not know how to open it here. */
    fun start(): Boolean
}

/** The Claude app itself, never Claude Code in a terminal, whose program has the same name. */
object ClaudeApp : OtherApp {
    private val OURS = Regex(if (IS_WINDOWS) """(?i).*\\(WindowsApps\\Claude_|AnthropicClaude\\).*\\claude\.exe""" else if (IS_MAC) """.*/Claude\.app/Contents/MacOS/Claude""" else """.*/claude-desktop(/.*)?""")
    internal fun isClaude(program: String) = OURS.matches(program)
    private fun running() = ProcessHandle.allProcesses().filter { p -> p.info().command().map(::isClaude).orElse(false) }.toList()

    override fun stop() {
        // a Mac app is asked, so it can save; on Windows closing its window would only hide it
        if (IS_MAC) { if (running().isNotEmpty()) runCatching { ProcessBuilder("osascript", "-e", "tell application \"Claude\" to quit").start().waitFor(8, java.util.concurrent.TimeUnit.SECONDS) } }
        else running().forEach { it.destroy() }
        for (n in 0 until 30) { if (running().isEmpty()) return; Thread.sleep(200) }
        throw AssistError("Claude did not close. Quit it yourself, then press Connect again.")
    }

    override fun start(): Boolean = runCatching {
        when {
            // the address Claude itself is opened with; without this look Windows would ask for an app
            IS_WINDOWS -> Advapi32Util.registryKeyExists(WinReg.HKEY_CLASSES_ROOT, "claude") && openOutside("claude://")
            IS_MAC -> ProcessBuilder("open", "-a", "Claude").start().waitFor() == 0
            else -> { ProcessBuilder("claude-desktop").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start(); true }
        }
    }.getOrDefault(false)
}
