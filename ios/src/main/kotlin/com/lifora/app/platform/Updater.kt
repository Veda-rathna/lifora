package com.lifora.app.platform

import com.lifora.app.data.NewVersion
import com.lifora.app.data.Releases
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.UpdateAsk
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSURL
import platform.UIKit.UIApplication

/** New versions on an iPhone. Apple lets no app outside its store replace itself, so Lifora can only say that there is one. */
@Suppress("UNUSED_PARAMETER")
object Updater {
    const val TAGS = "iphone-"
    const val feed = Releases.HOME
    /** Not on the simulator, where the tests run, and not in the test version: the official one must never take its place. */
    val on: Boolean = !TOGETHER_BUILD && NSProcessInfo.processInfo.environment["SIMULATOR_DEVICE_NAME"] == null

    fun file(names: List<String>): String? = null
    fun canInstall(ctx: PlatformContext, v: NewVersion): Boolean = false

    fun ask(v: NewVersion): UpdateAsk = UpdateAsk(
        "Lifora ${v.version} is ready", "Apple does not let Lifora install it by itself. Download the file on your computer and install it with iLoader (or the program you used before), over the Lifora you have. Do not delete Lifora first: then your data and settings stay.", "Open the page",
    )

    fun goOn(ctx: PlatformContext, v: NewVersion) {
        AppLock.errand()
        NSURL.URLWithString(v.page)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) }
    }

    fun clean(ctx: PlatformContext) {}
    suspend fun install(ctx: PlatformContext, v: NewVersion, onPercent: (Int) -> Unit, ready: suspend () -> Unit) {}
}
