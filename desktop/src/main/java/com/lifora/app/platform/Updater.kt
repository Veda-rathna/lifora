package com.lifora.app.platform

import com.lifora.app.data.Download
import com.lifora.app.data.FileComesLater
import com.lifora.app.data.NewVersion
import com.lifora.app.data.Releases
import com.lifora.app.data.UpdateStopped
import com.lifora.app.quitLifora
import com.lifora.app.ui.shell.UpdateAsk
import com.lifora.app.ui.shell.Updates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * New versions on a computer, installed the way this one was: the setup on Windows, the new program in the place of the old one on a Mac, the package on
 * Linux. Lifora fetches the file itself, so Windows and macOS do not show the warning they have for files from a browser.
 */
object Updater {
    const val TAGS = "computer-"
    /** The tests on GitHub's machines give an address on the same computer; no other is taken. */
    val feed: String = System.getenv("LIFORA_UPDATE_FEED")?.takeIf { it.startsWith("http://127.0.0.1:") } ?: Releases.HOME
    /** Only an installed Lifora; not one that runs from its source code or in a test. */
    /** Nor the test version: the official one must never take its place. */
    val on: Boolean get() = shown ?: (!TOGETHER_BUILD && System.getProperty("jpackage.app-path") != null)
    /** Tests set it. */
    var shown: Boolean? = null

    /** What a Linux package is made for, or null when Lifora came some other way. */
    private val kind: String? by lazy {
        val p = Startup.program ?: return@lazy null
        if (!has("pkexec")) null else if (done("dpkg", "-S", p)) "deb" else if (done("rpm", "-qf", p)) "rpm" else null
    }

    fun file(names: List<String>): String? {
        val end = when {
            Startup.program == null -> return null
            IS_WINDOWS -> "Windows.exe"
            IS_MAC -> if (System.getProperty("os.arch") == "aarch64") "Mac-Apple-chip.dmg" else "Mac-Intel.dmg"
            else -> "Linux." + (kind ?: return null)
        }
        return names.firstOrNull { it.endsWith(end) } ?: if (IS_MAC) throw FileComesLater() else null
    }

    fun canInstall(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext, v: NewVersion): Boolean = v.file != null

    fun ask(v: NewVersion): UpdateAsk = UpdateAsk(
        "Lifora ${v.version} is ready",
        if (IS_MAC && Startup.program == null) "Lifora runs from the opened download, so it cannot replace itself. Drag it to Applications first, or get the new version from its page." else "This Lifora did not come with one of its installers, so it cannot replace itself. Get the new version from its page. Your data stays.",
        "Open the page",
    )

    fun goOn(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext, v: NewVersion) { if (!openOutside(v.page)) Updates.said = "No browser opened. The page is ${v.page}" }

    private fun folder(ctx: PlatformContext) = File(ctx.cacheDir, "update")
    fun clean(ctx: PlatformContext) { folder(ctx).deleteRecursively() }

    /** Downloads, waits for [ready] and installs. Lifora ends on the way and is opened again by what it started. */
    suspend fun install(ctx: PlatformContext, v: NewVersion, onPercent: (Int) -> Unit, ready: suspend () -> Unit) {
        val file = Download.get(v.file!!, folder(ctx), onPercent = onPercent)
        val program = File(Startup.program ?: throw UpdateStopped("Lifora does not know where it is installed."))
        try {
            // everything slow on a Mac comes before Lifora closes
            val app = if (IS_MAC) withContext(Dispatchers.IO) { unpack(file, folder(ctx)) } else null
            ready()
            if (IS_WINDOWS) windows(file) else if (app != null) mac(program, app, file) else linux(program, file)
        } catch (_: IOException) { throw UpdateStopped("The update could not be started. Try again.") }
    }

    /** The setup asks this Lifora to save and end, replaces it and opens it again (desktop/installer/lifora.iss). It shows only how far it is. */
    private suspend fun windows(setup: File) {
        val p = ProcessBuilder(setup.path, "/SILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/NOCANCEL", "/OPEN=1").start()
        withContext(Dispatchers.IO) { p.waitFor() }
        // still here, so it did not get as far as closing Lifora
        throw UpdateStopped("Windows did not install the update. Try again.")
    }

    /** The system asks for the password: only an administrator may change what is installed. Then Lifora starts anew. */
    private suspend fun linux(program: File, pack: File) {
        val by = when {
            pack.extension == "deb" -> if (has("apt-get")) listOf("apt-get", "install", "-y", pack.path) else listOf("dpkg", "-i", pack.path)
            else -> listOf("rpm", "-U", "--replacepkgs", pack.path)
        }
        val p = ProcessBuilder(listOf("pkexec") + by).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        when (withContext(Dispatchers.IO) { p.waitFor() }) {
            0 -> {}
            // the question for the password was closed, or nothing could ask it
            126 -> throw UpdateStopped(null)
            127 -> throw UpdateStopped("The system did not allow the update. An administrator can install it.")
            else -> throw UpdateStopped("The update could not be installed. Try again.")
        }
        after("exec \"$1\"", program.path)
        quitLifora()
        delay(60_000)
    }

    /** The new Lifora.app out of the .dmg, with its signature checked, ready to be moved. */
    private fun unpack(dmg: File, to: File): File {
        val disk = File(to, "disk"); val app = File(to, "Lifora.app")
        app.deleteRecursively(); disk.mkdirs()
        val damaged = UpdateStopped("The new version could not be unpacked. Try again.")
        if (!done("/usr/bin/hdiutil", "attach", dmg.path, "-nobrowse", "-readonly", "-mountpoint", disk.path)) throw damaged
        try { if (!done("/usr/bin/ditto", File(disk, "Lifora.app").path, app.path)) throw damaged } finally { done("/usr/bin/hdiutil", "detach", disk.path, "-force") }
        if (!done("/usr/bin/codesign", "--verify", "--deep", "--strict", app.path)) throw damaged
        return app
    }

    /** Moves the old one aside and the new one in its place. When macOS does not allow that, the old one stays and the opened .dmg shows what to drag. */
    private suspend fun mac(program: File, app: File, dmg: File) {
        // Lifora.app/Contents/MacOS/Lifora
        val here = program.parentFile.parentFile.parentFile
        if (here.extension != "app") throw UpdateStopped("Lifora does not know where it is installed.")
        after("if mv \"$1\" \"$3\"; then if mv \"$2\" \"$1\"; then rm -rf \"$3\"; else rm -rf \"$1\"; mv \"$3\" \"$1\"; open \"$4\"; fi; else open \"$4\"; fi; open \"$1\"", here.path, app.path, File(app.parentFile, "Lifora before.app").apply { deleteRecursively() }.path, dmg.path)
        quitLifora()
        delay(60_000)
    }

    /** Runs [script] with [args] once this Lifora has ended. It goes on without it. */
    private fun after(script: String, vararg args: String) {
        val wait = "while kill -0 ${ProcessHandle.current().pid()} 2>/dev/null; do sleep 0.2; done; "
        val start = if (has("setsid")) listOf("setsid") else emptyList()
        ProcessBuilder(start + listOf("/bin/sh", "-c", wait + script, "lifora-update") + args)
            // what the starter of this program left for itself; the new one has to begin without it
            .apply { environment().keys.removeAll { it.startsWith("_JPACKAGE") } }.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    }

    private fun has(program: String) = System.getenv("PATH").orEmpty().split(File.pathSeparator).any { File(it, program).canExecute() }
    private fun done(vararg command: String): Boolean = runCatching {
        val p = ProcessBuilder(*command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        if (!p.waitFor(5, TimeUnit.MINUTES)) { p.destroyForcibly(); false } else p.exitValue() == 0
    }.getOrDefault(false)
}
