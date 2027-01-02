@file:OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)

package com.lifora.app.platform

import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.lifora.app.data.GoogleAccess
import com.lifora.app.data.PhoneGoogle
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.currentLocale
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIDevice
import platform.UIKit.UIUserInterfaceIdiomPad
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/*
 * What the shared code (shared/ and phone/) needs from the device it runs on, for the iPhone. The Android and computer apps have files with the same names.
 * Add to all of them or to none (docs/ARCHITECTURE.md, "Phone and computer").
 */

const val IS_COMPUTER = false
/** What texts call this device. */
val DEVICE: String get() = if (UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad) "iPad" else "iPhone"
/** Whether the person asked the iPhone ("Reduce Motion") for less movement: then what slides, grows or bounces is there at once, and fades stay. */
fun lessMotion(): Boolean = UIAccessibilityIsReduceMotionEnabled()
val APP_VERSION: String get() = info("CFBundleShortVersionString")
/** "Lifora Test", an app of its own beside the real one. It tries out the connection with Social Link (docs/TOGETHER.md, .github/iphone/ipa.sh). */
val LAB: Boolean get() = info("LiforaLab") == "1"
/** The app Money is only on Android so far (domain/Edition.kt). */
const val MONEY_APP: Boolean = false
/** What links into this app begin with. */
val LINK_SCHEME: String get() = info("LiforaScheme").ifEmpty { "lifora" }

/** A value of the app's Info.plist. */
internal fun info(key: String): String = NSBundle.mainBundle.objectForInfoDictionaryKey(key) as? String ?: ""

/** Smallest size of something a finger touches, and the usual height of a row. */
val TOUCH: Dp = 48.dp
val ROW: Dp = 56.dp
/** Text sizes are made for a phone held in the hand. */
const val TEXT_STEP = 0

/** What only Swift can reach; the app hands it over at its start (ios/xcode/Lifora/Parts.swift). */
interface SwiftParts {
    /** The key of Google's sign-in, in the iPhone's Keychain; null takes it away. */
    fun saveKey(key: String?)
    fun readKey(): String?
    /** The folder the app and its widgets have in common; null when the app was installed without one. */
    fun widgetsFolder(): String?
    /** The home screen widgets read their file again. */
    fun reloadWidgets()
    /**
     * The focus timer in the Dynamic Island and on the lock screen; [title] null takes it away. It runs from [start] to [end] (epoch ms), or stands still at [paused].
     */
    fun focusTimer(title: String?, detail: String?, start: Long, end: Long, countsUp: Boolean, paused: String?, part: Double, colors: List<String>)
}

/** Where this app keeps its things. Tests give a folder of their own. */
class PlatformContext(val filesDir: File, val cacheDir: File = File(filesDir, "cache"), val swift: SwiftParts? = null) {
    private val open = HashMap<String, Prefs>()
    /** Android tells an app from one of its pages; here there is one of these. */
    val applicationContext: PlatformContext get() = this
    /** One object for each name, so two parts of the app never write over each other. */
    fun prefs(name: String): Prefs = open.getOrPut(name) { Prefs(File(filesDir, "settings/$name.json")) }

    companion object {
        private fun dir(which: ULong) = File(NSSearchPathForDirectoriesInDomains(which, NSUserDomainMask, true).first() as String, "Lifora").apply { mkdirs() }
        fun ofSystem(swift: SwiftParts?) = PlatformContext(dir(NSApplicationSupportDirectory), dir(NSCachesDirectory), swift)
    }
}
fun PlatformContext.prefs(name: String): Prefs = this.prefs(name)
/** A folder that the iPhone's own backup leaves out. */
val PlatformContext.deviceOnlyDir: File get() = File(filesDir, "device").apply {
    if (mkdirs()) NSURL.fileURLWithPath(path).setResourceValue(true, NSURLIsExcludedFromBackupKey, null)
}

/** Puts [from] in the place of [to] in one step; false when that did not work, then both are as they were. */
fun moveOver(from: File, to: File): Boolean = from.renameTo(to)

val LocalPlatform = staticCompositionLocalOf<PlatformContext> { error("No PlatformContext") }
val platformContext: PlatformContext @Composable get() = LocalPlatform.current

/** The size of the screen in dp and the person's text size. */
data class Screen(val screenWidthDp: Int, val screenHeightDp: Int, val fontScale: Float)
@Composable
fun screen(): Screen {
    val d = LocalDensity.current
    val s = LocalWindowInfo.current.containerSize
    return Screen((s.width / d.density).roundToInt(), (s.height / d.density).roundToInt(), d.fontScale)
}

/** The shorter side of the iPhone in points, the same when it is turned. */
@Composable
internal fun narrowSide(): Int = screen().let { minOf(it.screenWidthDp, it.screenHeightDp) }

/** Whether the person set the whole iPhone to dark. */
@Composable
fun systemDark(): Boolean = androidx.compose.foundation.isSystemInDarkTheme()

/** Whether this iPhone writes 17:30 or 5:30 pm. */
@Composable
fun uses24Hours(): Boolean = androidx.compose.runtime.remember { 'a' !in NSDateFormatter.dateFormatFromTemplate("j", 0u, NSLocale.currentLocale).orEmpty() }

/** An iPhone tells no app about its SIM card. */
fun simCountry(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext): String? = null

/** Whether the Google Calendar app is on this iPhone (project.yml names it under LSApplicationQueriesSchemes). On the main thread only. */
fun googleCalendarHere(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext): Boolean = NSURL.URLWithString("googlecalendar://")?.let { UIApplication.sharedApplication.canOpenURL(it) } == true

/** The region the iPhone is set to, as two letters. */
fun countries(ctx: PlatformContext): List<String?> = listOf(Locale.getDefault().country)

/** "#4c78a8" as an ARGB number; throws when it is not a colour. */
fun colorNumber(hex: String?): Int {
    val h = requireNotNull(hex).removePrefix("#")
    require(hex.startsWith("#") && (h.length == 6 || h.length == 8))
    val n = h.toLong(16)
    return (if (h.length == 6) n or 0xFF000000 else n).toInt()
}

/** Back on an iPhone is a swipe from the edge of the screen. */
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) = androidx.compose.ui.backhandler.BackHandler(enabled, onBack)

/** A message outside the app's own window: only Android's widgets add things there. */
fun systemToast(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext?, @Suppress("UNUSED_PARAMETER") msg: String) = Unit

fun googleAccess(ctx: PlatformContext): GoogleAccess = PhoneGoogle(ctx.swift)

/** A pop-up that lays itself out over the whole window; its content keeps clear of the status bar and the keyboard itself. */
val FULL_DIALOG = DialogProperties(usePlatformDefaultWidth = false, usePlatformInsets = false, useSoftwareKeyboardInset = false)
/** The same for a box that is [shown] only partly (0 to 1) because it is coming or going: the page behind it gets dark with it. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun fadingDialog(shown: Float) = DialogProperties(usePlatformDefaultWidth = false, usePlatformInsets = false, useSoftwareKeyboardInset = false, scrimColor = FULL_DIALOG.scrimColor.let { it.copy(alpha = it.alpha * shown) })

// ---- the iPhone's own pages ----

/** The window the app is shown in. */
internal fun window(): UIWindow? = UIApplication.sharedApplication.connectedScenes.mapNotNull { it as? UIWindowScene }.flatMap { s -> s.windows.mapNotNull { it as? UIWindow } }.let { l -> l.firstOrNull { it.isKeyWindow() } ?: l.firstOrNull() }

/** What is on top now, to show a page of the iPhone over it. */
internal fun topPage(): UIViewController? {
    var c = window()?.rootViewController ?: return null
    while (true) c = c.presentedViewController?.takeIf { !it.isBeingDismissed() } ?: return c
}

/** Lifora's page in the iPhone's Settings: notifications, microphone. */
internal fun openSettings() { NSURL.URLWithString(UIApplicationOpenSettingsURLString)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) } }
