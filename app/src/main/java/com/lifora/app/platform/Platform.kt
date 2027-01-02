package com.lifora.app.platform

import android.content.res.Resources
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.BuildConfig
import com.lifora.app.data.GoogleAccess
import com.lifora.app.data.PlayGoogleAccess
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

/*
 * What the shared code (shared/) needs from the device it runs on. The computer app has a file with the same names:
 * desktop/src/main/java/com/lifora/app/platform/Platform.kt. Add to both or neither (docs/ARCHITECTURE.md, "Phone and computer").
 */

const val IS_COMPUTER = false
/** What texts call this device. The rules' own tests run without Android, there it is a phone. */
val DEVICE: String get() = if (runCatching { Resources.getSystem().configuration.smallestScreenWidthDp }.getOrDefault(0) >= 600) "tablet" else "phone"
/** Always false: Android itself ends every movement at once when "Remove animations" is on. The iPhone's app has to do it. */
fun lessMotion(): Boolean = false
val APP_VERSION: String get() = BuildConfig.VERSION_NAME
/** "Lifora Test", an app of its own beside the real one (docs/TOGETHER.md). */
const val LAB: Boolean = BuildConfig.LAB

/** True in the app Money (domain/Edition.kt). */
const val MONEY_APP: Boolean = BuildConfig.MONEY
/** What links into this app begin with. */
const val LINK_SCHEME: String = BuildConfig.LINK_SCHEME

/** Smallest size of something a finger touches, and the usual height of a row. */
val TOUCH: Dp = 48.dp
val ROW: Dp = 56.dp
/** Text sizes are made for a phone held in the hand. */
const val TEXT_STEP = 0

typealias PlatformContext = Context
typealias Prefs = SharedPreferences
fun Context.prefs(name: String): Prefs = getSharedPreferences(name, Context.MODE_PRIVATE)
/** A folder that Android's own backup does not copy to another phone. */
val Context.deviceOnlyDir: File get() = noBackupFilesDir

/** Puts [from] in the place of [to] in one step; false when that did not work, then both are as they were. */
fun moveOver(from: File, to: File): Boolean = from.renameTo(to)

val platformContext: PlatformContext @Composable get() = LocalContext.current

/** The size of the screen in dp and the person's text size. */
data class Screen(val screenWidthDp: Int, val screenHeightDp: Int, val fontScale: Float)
@Composable
fun screen(): Screen = LocalConfiguration.current.let { c ->
    val fit = com.lifora.app.ui.theme.LocalFit.current ?: return@let Screen(c.screenWidthDp, c.screenHeightDp, c.fontScale)
    Screen((c.screenWidthDp / fit.scale).roundToInt(), (c.screenHeightDp / fit.scale).roundToInt(), fit.fontScale)
}

/** The shorter side of the phone in its own dp, the same when it is turned. */
@Composable
internal fun narrowSide(): Int = LocalConfiguration.current.smallestScreenWidthDp

/** Whether the person set the whole phone to dark. */
@Composable
fun systemDark(): Boolean = androidx.compose.foundation.isSystemInDarkTheme()

@Composable
fun uses24Hours(): Boolean = DateFormat.is24HourFormat(LocalContext.current)

/** The country of the SIM card as two letters. Android gives it without a permission; empty on a tablet without one. */
fun simCountry(ctx: PlatformContext): String? = runCatching { (ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager)?.simCountryIso }.getOrNull()

/** Whether the Google Calendar app is on this phone (the manifest names it under queries). */
fun googleCalendarHere(ctx: PlatformContext): Boolean = runCatching { ctx.packageManager.getApplicationInfo("com.google.android.calendar", 0).enabled }.getOrDefault(false)

/** The countries the phone is set to, as two letters: the region of each of its languages, the main one first. */
fun countries(ctx: PlatformContext): List<String?> = ctx.resources.configuration.locales.let { l -> List(l.size()) { l[it].country } }

/** "#4c78a8" as an ARGB number; throws when it is not a colour. */
fun colorNumber(hex: String?): Int = android.graphics.Color.parseColor(hex)

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)

/** A message outside the app's own window. */
fun systemToast(ctx: PlatformContext?, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

fun googleAccess(ctx: PlatformContext): GoogleAccess = PlayGoogleAccess(ctx)

// ---- files ----

/** A file the person picked. [bytes] reads it; call that away from the main thread. */
class Picked(val name: String, val type: String, val size: Long, val bytes: () -> ByteArray)

/** Asks for files; the answer is empty when the person changes their mind. [types]: MIME types, all when empty. */
@Composable
fun rememberFilePicker(types: List<String> = emptyList(), several: Boolean = false, onPicked: (List<Picked>) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val take = { uris: List<Uri> -> onPicked(uris.map { picked(ctx, it) }) }
    val many = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { take(it) }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { take(listOfNotNull(it)) }
    return { AppLock.errand(); if (several) many.launch("*/*") else one.launch(types.ifEmpty { listOf("*/*") }.toTypedArray()) }
}

private fun picked(ctx: Context, u: Uri): Picked {
    var name = "file"; var size = 0L
    runCatching {
        ctx.contentResolver.query(u, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); val si = c.getColumnIndex(OpenableColumns.SIZE)
                if (ni >= 0) name = c.getString(ni) ?: name
                if (si >= 0) size = c.getLong(si)
            }
        }
    }
    val type = runCatching { ctx.contentResolver.getType(u) }.getOrNull() ?: "application/octet-stream"
    return Picked(name, type, size) { ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } ?: throw IOException("no content") }
}

/**
 * Asks where to save, then hands over where to write, or null when the person changed their mind. The caller must stay on screen until
 * then: a dialog that closes right after asking drops the answer and leaves an empty file. Writing throws when it fails.
 */
@Composable
fun rememberFileSave(mime: String): (name: String, onPlace: (((ByteArray) -> Unit)?) -> Unit) -> Unit {
    val ctx = LocalContext.current
    val waiting = remember { arrayOfNulls<(((ByteArray) -> Unit)?) -> Unit>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        val f = waiting[0]
        waiting[0] = null
        f?.invoke(uri?.let { u -> { bytes -> (ctx.contentResolver.openOutputStream(u) ?: throw IOException("no output")).use { it.write(bytes) } } })
    }
    return { name, onPlace -> waiting[0] = onPlace; AppLock.errand(); launcher.launch(name) }
}

/** A folder for copies that other apps are asked to show. */
fun openDir(ctx: PlatformContext): File = File(ctx.cacheDir, "open")

/** Shows [file] in another app; false when there is none for it. */
fun showFile(ctx: PlatformContext, file: File, type: String): Boolean = try {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    AppLock.errand()
    ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) { false }

// ---- PDF reports ----

typealias Paint = android.graphics.Paint
typealias PaintStyle = android.graphics.Paint.Style
typealias Typeface = android.graphics.Typeface
typealias PdfDocument = android.graphics.pdf.PdfDocument
fun PdfDocument.page(w: Int, h: Int, no: Int): android.graphics.pdf.PdfDocument.Page = startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(w, h, no).create())

/** A pop-up that lays itself out over the whole window. */
val FULL_DIALOG = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
/** The same for a box that is [shown] only partly (0 to 1) because it is coming or going. Here BlurBehind makes the page behind it dark. */
fun fadingDialog(@Suppress("UNUSED_PARAMETER") shown: Float) = FULL_DIALOG
