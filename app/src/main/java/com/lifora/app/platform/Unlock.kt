package com.lifora.app.platform

import com.lifora.app.domain.APP
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.lifora.app.ui.components.ExplainDialog
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.DeviceUnlock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** What the lock is opened with, for texts. Android decides itself which of them it offers; some phones keep their face unlock to themselves. */
val UNLOCK_WAYS: String get() = "your fingerprint, face or screen lock"

/** Android's own question for fingerprint, face or, instead of them, the PIN, pattern or password of the phone. */
@Composable
fun rememberUnlock(): DeviceUnlock {
    val ctx = LocalContext.current
    val answer = remember { arrayOfNulls<CompletableDeferred<Boolean>>(1) }
    val page = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> answer[0]?.complete(r.resultCode == Activity.RESULT_OK) }
    var explain by remember { mutableStateOf(false) }
    if (explain) ExplainDialog(
        "Set a screen lock first", "$APP opens with the fingerprint, face or PIN this $DEVICE knows. It has none yet. Set one in the $DEVICE's settings, then come back.",
        "Phone settings", "Not now", { explain = false; runCatching { ctx.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } }, { explain = false },
    )
    return remember(ctx) {
        object : DeviceUnlock {
            private val keys = ctx.getSystemService(KeyguardManager::class.java)
            override val ready: Boolean get() = keys.isDeviceSecure
            override suspend fun prepare(): Boolean { explain = !ready; return ready }
            override suspend fun ask(why: String): Boolean {
                AppLock.errand()
                try { return question(why) } finally { AppLock.errandOver() }
            }

            private suspend fun question(why: String): Boolean {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return prompt(ctx, why)
                @Suppress("DEPRECATION") val intent = keys.createConfirmDeviceCredentialIntent(why, null) ?: return false
                val d = CompletableDeferred<Boolean>().also { answer[0] = it }
                page.launch(intent)
                return d.await()
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.Q)
private suspend fun prompt(ctx: Context, why: String): Boolean = suspendCancellableCoroutine { c ->
    val stop = CancellationSignal()
    c.invokeOnCancellation { stop.cancel() }
    val b = BiometricPrompt.Builder(ctx).setTitle(why)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) b.setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
    else @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
    b.build().authenticate(stop, ctx.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { if (c.isActive) c.resume(true) }
        override fun onAuthenticationError(code: Int, msg: CharSequence?) { if (c.isActive) c.resume(false) }
    })
}

/** Back on the lock page: Lifora goes behind the other apps. */
fun leaveApp(ctx: PlatformContext) {
    var c: Context? = ctx
    while (c is ContextWrapper && c !is Activity) c = c.baseContext
    (c as? Activity)?.moveTaskToBack(true)
}

/** Keeps what is on screen out of the list of open apps. Before Android 13 that also stops screenshots. */
fun Activity.hidePreview(hide: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!hide)
    else if (hide) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
}
