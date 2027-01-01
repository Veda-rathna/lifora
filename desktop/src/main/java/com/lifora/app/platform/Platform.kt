package com.lifora.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.data.DesktopGoogle
import com.lifora.app.data.GoogleAccess
import com.lifora.app.notify.SystemNotes
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.Properties

/*
 * What the shared code (shared/) needs from the device it runs on. The phone app has a file with the same names:
 * app/src/main/java/com/lifora/app/platform/Platform.kt. Add to both or neither (docs/ARCHITECTURE.md, "Phone and computer").
 */

const val IS_COMPUTER = true
/** What texts call this device. */
const val DEVICE = "computer"

/** Written by the build: the version and the Google client (desktop/build.gradle.kts). */
internal val BUILD = Properties().apply { Prefs::class.java.getResourceAsStream("/lifora.properties")?.use { load(it) } }
/** Always false: only the iPhone tells its apps to move less. */
fun lessMotion(): Boolean = false
val APP_VERSION: String get() = BUILD.getProperty("version", "")
/** "Lifora Test" (LIFORA_LAB=1): a program of its own beside the real one, with its own folder, key and autostart. It tries out the connection with Social Link (docs/TOGETHER.md). */
val LAB: Boolean = BUILD.getProperty("lab") == "true"
/** The app Money is only on Android so far (domain/Edition.kt). */
const val MONEY_APP: Boolean = false
val APP_NAME: String = if (LAB) "Lifora Test" else "Lifora"
/** What links into this app begin with. */
const val LINK_SCHEME: String = "lifora"

/** A mouse is exact, so rows are lower than on a phone and more fits in the window. */
val TOUCH: Dp = 36.dp
val ROW: Dp = 44.dp
/** Text is one step smaller than on a phone. */
const val TEXT_STEP = 1

val IS_WINDOWS = System.getProperty("os.name").orEmpty().startsWith("Windows")
val IS_MAC = System.getProperty("os.name").orEmpty().startsWith("Mac")

/** Where this app keeps its things. Tests give a folder of their own. */
class PlatformContext(val filesDir: File, val cacheDir: File = File(filesDir, "cache")) {
    private val open = HashMap<String, Prefs>()
    /** One object for each name, so two parts of the app never write over each other. */
    fun prefs(name: String): Prefs = synchronized(open) { open.getOrPut(name) { Prefs(File(filesDir, "settings/$name.json")) } }

    companion object {
        /** The usual place for an app's data on this system. */
        fun ofSystem(lab: Boolean = LAB): PlatformContext {
            val name = if (lab) "Lifora Test" else "Lifora"; val low = if (lab) "lifora-test" else "lifora"
            val home = System.getProperty("user.home")
            fun env(k: String) = System.getenv(k)?.takeIf { it.isNotBlank() }
            return if (IS_WINDOWS) File(env("LOCALAPPDATA") ?: "$home\\AppData\\Local", if (lab) "LiforaTestData" else "LiforaData").let { PlatformContext(it) }
            else if (IS_MAC) PlatformContext(File("$home/Library/Application Support/$name"), File("$home/Library/Caches/$name"))
            else PlatformContext(File(env("XDG_DATA_HOME") ?: "$home/.local/share", low), File(env("XDG_CACHE_HOME") ?: "$home/.cache", low))
        }
    }
}
fun PlatformContext.prefs(name: String): Prefs = this.prefs(name)
val PlatformContext.deviceOnlyDir: File get() = filesDir.apply { mkdirs() }

/**
 * Puts [from] in the place of [to] in one step; false when that did not work, then both are as they were. Never File.renameTo: on Windows it refuses
 * when [to] exists. A virus scanner can hold a file for a moment, so it tries a few times.
 */
fun moveOver(from: File, to: File): Boolean {
    repeat(4) { n ->
        if (n > 0) Thread.sleep(15L * n)
        if (runCatching { Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING) }.isSuccess) return true
    }
    return false
}

val LocalPlatform = staticCompositionLocalOf<PlatformContext> { error("No PlatformContext") }
val platformContext: PlatformContext @Composable get() = LocalPlatform.current

/** The size a page has: the window without the side bar, in dp. */
data class Screen(val screenWidthDp: Int, val screenHeightDp: Int, val fontScale: Float)
val LocalScreen = compositionLocalOf { Screen(1100, 760, 1f) }
@Composable
fun screen(): Screen = LocalScreen.current
/** Only phones ask: a computer has [Zoom]. */
@Composable
internal fun narrowSide(): Int = minOf(screen().screenWidthDp, screen().screenHeightDp)

/** Whether this system writes 17:30 or 5:30 pm. */
private val clock24 by lazy {
    val p = (java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, Locale.getDefault(Locale.Category.FORMAT)) as? java.text.SimpleDateFormat)?.toPattern().orEmpty()
    'a' !in p
}
/** Whether the person set the whole computer to dark. */
@Composable
fun systemDark(): Boolean = SystemShade.dark

@Composable
fun uses24Hours(): Boolean = clock24

fun simCountry(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext): String? = null

/** On a computer Google Calendar is a page in a browser, and reminds only while that is open. */
fun googleCalendarHere(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext): Boolean = false

/** The countries this computer is set to, as two letters. Windows asks for one when it is set up, and Linux has one for money; both say more than the language does. */
fun countries(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext): List<String?> = listOf(
    if (IS_WINDOWS) runCatching { Advapi32Util.registryGetStringValue(WinReg.HKEY_CURRENT_USER, "Control Panel\\International\\Geo", "Name") }.getOrNull() else null,
    if (IS_WINDOWS || IS_MAC) null else (System.getenv("LC_ALL")?.ifEmpty { null } ?: System.getenv("LC_MONETARY"))?.let(::localeCountry),
    Locale.getDefault(Locale.Category.FORMAT).country, Locale.getDefault().country,
)
/** "en_IN.UTF-8" -> "IN" */
internal fun localeCountry(l: String): String? = l.substringBefore('.').substringBefore('@').substringAfter('_', "").ifEmpty { null }

/** "#4c78a8" as an ARGB number; throws when it is not a colour. */
fun colorNumber(hex: String?): Int {
    val h = requireNotNull(hex).removePrefix("#")
    require(hex.startsWith("#") && (h.length == 6 || h.length == 8))
    val n = h.toLong(16)
    return (if (h.length == 6) n or 0xFF000000 else n).toInt()
}

/** Pages that can go back, the newest last. Esc and Alt+Left use it (ui/shell/Shortcuts.kt). */
class BackStack {
    private val handlers = mutableListOf<() -> Unit>()
    fun add(h: () -> Unit): () -> Unit { handlers += h; return { handlers -= h } }
    fun back(): Boolean { handlers.lastOrNull()?.invoke() ?: return false; return true }
}
val LocalBack = staticCompositionLocalOf { BackStack() }

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val stack = LocalBack.current
    val now = androidx.compose.runtime.rememberUpdatedState(onBack)
    if (enabled) androidx.compose.runtime.DisposableEffect(stack) { val off = stack.add { now.value() }; onDispose(off) }
}

fun systemToast(ctx: PlatformContext?, msg: String) = SystemNotes.show(APP_NAME, msg)

fun googleAccess(ctx: PlatformContext): GoogleAccess = DesktopGoogle(ctx)

// ---- files ----

/** A file the person picked. [bytes] reads it; call that away from the main thread. */
class Picked(val name: String, val type: String, val size: Long, val bytes: () -> ByteArray)

fun pickedFile(f: File) = Picked(f.name, runCatching { Files.probeContentType(f.toPath()) }.getOrNull() ?: "application/octet-stream", f.length()) { f.readBytes() }

/** The window the system's own file boxes belong to. */
var mainFrame: Frame? = null

private fun ask(title: String, mode: Int, several: Boolean = false, name: String? = null): List<File> {
    val d = FileDialog(mainFrame, title, mode)
    d.isMultipleMode = several
    if (name != null) d.file = name
    d.isVisible = true
    return d.files.orEmpty().toList()
}

@Composable
fun rememberFilePicker(types: List<String> = emptyList(), several: Boolean = false, onPicked: (List<Picked>) -> Unit): () -> Unit {
    val now = androidx.compose.runtime.rememberUpdatedState(onPicked)
    return remember(several) { { now.value(ask(if (several) "Choose files" else "Choose a file", FileDialog.LOAD, several).map(::pickedFile)) } }
}

/** Asks where to save, then hands over where to write, or null when the person changed their mind. Writing throws when it fails. */
@Composable
fun rememberFileSave(mime: String): (name: String, onPlace: (((ByteArray) -> Unit)?) -> Unit) -> Unit = remember(mime) {
    { name, onPlace ->
        val f = ask("Save", FileDialog.SAVE, name = name).firstOrNull()
        // a name typed without its ending gets the one it needs
        val end = name.substringAfterLast('.', "")
        val to = f?.let { if (it.extension.isEmpty() && end.isNotEmpty()) File(it.path + "." + end) else it }
        onPlace(to?.let { t -> { bytes -> t.writeBytes(bytes) } })
    }
}

/** A folder for copies that other apps are asked to show. */
fun openDir(ctx: PlatformContext): File = File(ctx.cacheDir, "open")

/** Shows [file] in the program this computer uses for it; false when there is none. */
fun showFile(ctx: PlatformContext, file: File, type: String): Boolean = openOutside(file.absolutePath) || runCatching { Desktop.getDesktop().open(file) }.isSuccess

/** Opens a web page or a file with the system's own command. */
fun openOutside(target: String): Boolean = try {
    if (IS_WINDOWS) { if ("://" in target) Desktop.getDesktop().browse(java.net.URI(target)) else Desktop.getDesktop().open(File(target)); true }
    else ProcessBuilder(if (IS_MAC) "open" else "xdg-open", target).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().let { p -> !p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS) || p.exitValue() == 0 }
} catch (_: Exception) { false }

/** A pop-up that lays itself out over the whole window. */
val FULL_DIALOG = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
/** The same for a box that is [shown] only partly (0 to 1) because it is coming or going: the page behind it gets dark with it. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun fadingDialog(shown: Float) = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, scrimColor = FULL_DIALOG.scrimColor.let { it.copy(alpha = it.alpha * shown) })
