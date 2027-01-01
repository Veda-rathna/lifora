package com.lifora.app.platform

import com.lifora.app.domain.APP
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.IntentCompat
import com.lifora.app.BuildConfig
import com.lifora.app.MainActivity
import com.lifora.app.data.Download
import com.lifora.app.data.NewVersion
import com.lifora.app.data.Releases
import com.lifora.app.data.UpdateStopped
import com.lifora.app.notify.Notifier
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.UpdateAsk
import com.lifora.app.ui.shell.Updates
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * New versions on Android. The person allows Lifora once to install apps ("Install unknown apps"). From Android 12 on it then replaces itself without a
 * question; before that Android asks "Update this app?" each time. Android itself refuses a file that is not signed with the key of the Lifora that is there.
 */
object Updater {
    const val TAGS = "v"
    const val feed = Releases.HOME
    /** Not in the Play Store's version, nor in one that is only for trying things out: those have another key or name. */
    val on: Boolean get() = shown ?: BuildConfig.SELF_UPDATE
    /** Tests set it. */
    var shown: Boolean? = null

    fun file(names: List<String>): String? = names.firstOrNull { it.endsWith(".apk") }

    fun canInstall(ctx: Context, v: NewVersion): Boolean = v.file != null && ctx.packageManager.canRequestPackageInstalls()

    fun ask(v: NewVersion): UpdateAsk = if (v.file == null) UpdateAsk("$APP ${v.version} is ready", "This version has to be downloaded from its page.", "Open the page")
    else UpdateAsk("Allow $APP to update itself", "Android asks for this once. Turn on \"Allow from this source\" on the page that opens, then come back: $APP ${v.version} is installed by itself. Your data and settings stay.", "Continue")

    fun goOn(ctx: Context, v: NewVersion) {
        AppLock.errand()
        val page = if (v.file == null) Intent(Intent.ACTION_VIEW, Uri.parse(v.page)) else Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
        runCatching { ctx.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { AppLock.errandOver(); Updates.said = "This $DEVICE has no page for that." }
    }

    private fun folder(ctx: Context) = File(ctx.cacheDir, "update")
    fun clean(ctx: Context) { folder(ctx).deleteRecursively(); NotificationManagerCompat.from(ctx).cancel(Notifier.UPDATED, 1) }

    /** How the installation went, told by [UpdateReceiver]: null when it is done. */
    internal var answer = CompletableDeferred<UpdateStopped?>()

    /** Downloads, waits for [ready] and hands the file to Android, which ends Lifora when it replaces it. */
    suspend fun install(ctx: Context, v: NewVersion, onPercent: (Int) -> Unit, ready: suspend () -> Unit) {
        val apk = Download.get(v.file!!, folder(ctx), onPercent = onPercent)
        ready()
        answer = CompletableDeferred()
        try { withContext(Dispatchers.IO) { handOver(ctx.applicationContext, apk) } } catch (e: Exception) {
            if (e is IOException || e is SecurityException || e is IllegalStateException) throw UpdateStopped("Android could not take the update. Try again.") else throw e
        }
        answer.await()?.let { throw it }
    }

    private fun handOver(ctx: Context, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        // what an earlier try left behind
        for (s in installer.mySessions) runCatching { installer.abandonSession(s.sessionId) }
        val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        p.setAppPackageName(ctx.packageName)
        p.setSize(apk.length())
        p.setInstallReason(PackageManager.INSTALL_REASON_USER)
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(p)
        installer.openSession(id).use { s ->
            s.openWrite("lifora.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            // Android writes its answer into the intent, so it must be able to change it; it names our own receiver, which no other app can call
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            s.commit(PendingIntent.getBroadcast(ctx, id, Intent(ctx, UpdateReceiver::class.java), flags).intentSender)
        }
    }

    /** This is the first moment of the new version, still without a page: Android closed the old one. Says so, or opens Lifora where that is allowed. */
    fun replaced(ctx: Context) {
        if (UiPrefs(ctx).get(Updates.WENT) != APP_VERSION) return
        Notifier.updated(ctx)
        // only an app that may draw over others may also open itself
        if (Settings.canDrawOverlays(ctx)) runCatching { ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** Android's answers about the installation. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                AppLock.errand()
                val question = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (question == null || runCatching { context.startActivity(question) }.isFailure) Updater.answer.complete(UpdateStopped("Android could not ask about the update. Try again."))
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.answer.complete(null)
            PackageInstaller.STATUS_FAILURE_ABORTED -> Updater.answer.complete(UpdateStopped(null))
            PackageInstaller.STATUS_FAILURE_STORAGE -> Updater.answer.complete(UpdateStopped("There is not enough free space for the update."))
            PackageInstaller.STATUS_FAILURE_BLOCKED -> Updater.answer.complete(UpdateStopped("This $DEVICE does not allow the update."))
            else -> Updater.answer.complete(UpdateStopped("Android did not install the update. Try again."))
        }
    }
}
