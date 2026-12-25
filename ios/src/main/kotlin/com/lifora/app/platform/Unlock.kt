@file:OptIn(ExperimentalForeignApi::class)

package com.lifora.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import com.lifora.app.ui.components.ExplainDialog
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.DeviceUnlock
import com.lifora.app.ui.theme.Appearance
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.LocalAuthentication.LABiometryTypeFaceID
import platform.LocalAuthentication.LABiometryTypeTouchID
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIColor
import platform.UIKit.UITraitCollection
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.currentTraitCollection
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

/** With a passcode set, the iPhone asks for Face ID or Touch ID and offers the passcode instead. */
private fun secured(c: LAContext = LAContext()) = c.canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, null)

/** What the lock is opened with, for texts. */
val UNLOCK_WAYS: String by lazy {
    // the iPhone tells which one it has only after it was asked whether it can be used
    val c = LAContext(); secured(c)
    when (c.biometryType) { LABiometryTypeFaceID -> "Face ID or your passcode"; LABiometryTypeTouchID -> "Touch ID or your passcode"; else -> "your passcode" }
}

@Composable
fun rememberUnlock(): DeviceUnlock {
    var explain by remember { mutableStateOf(false) }
    if (explain) ExplainDialog(
        "Set a passcode first", "Lifora opens with the Face ID, Touch ID or passcode this $DEVICE knows. It has none yet. Set one in the Settings app, then come back.",
        "Done", null, { explain = false }, { explain = false },
    )
    return remember {
        object : DeviceUnlock {
            override val ready: Boolean get() = secured()
            override suspend fun prepare(): Boolean { explain = !ready; return ready }
            override suspend fun ask(why: String): Boolean = suspendCancellableCoroutine { c ->
                val la = LAContext()
                c.invokeOnCancellation { la.invalidate() }
                la.evaluatePolicy(LAPolicyDeviceOwnerAuthentication, why) { ok, _ -> dispatch_async(dispatch_get_main_queue()) { if (c.isActive) c.resume(ok) } }
            }
        }
    }
}

/** No app closes itself on an iPhone. */
fun leaveApp(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext) = Unit

/** Follows Lifora going behind other apps and back, and covers it in the picture the iPhone keeps of it for the list of open apps. */
internal object LockWatch {
    private var cover: UIView? = null

    fun start() {
        on(UIApplicationDidEnterBackgroundNotification) { AppLock.left() }
        on(UIApplicationWillEnterForegroundNotification) { AppLock.back() }
        on(UIApplicationWillResignActiveNotification) { if (AppLock.on || AppLock.hiddenOpen) hide() }
        on(UIApplicationDidBecomeActiveNotification) { cover?.removeFromSuperview(); cover = null }
    }

    private fun on(name: String?, run: () -> Unit) { NSNotificationCenter.defaultCenter.addObserverForName(name, null, NSOperationQueue.mainQueue) { run() } }

    private fun hide() {
        val w = window() ?: return
        if (cover != null) return
        val c = Appearance.colors(UITraitCollection.currentTraitCollection.userInterfaceStyle == UIUserInterfaceStyle.UIUserInterfaceStyleDark).bg.toArgb()
        fun part(shift: Int) = (c shr shift and 0xFF) / 255.0
        cover = UIView(w.bounds).apply {
            backgroundColor = UIColor(red = part(16), green = part(8), blue = part(0), alpha = 1.0)
            autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
            w.addSubview(this)
        }
    }
}
