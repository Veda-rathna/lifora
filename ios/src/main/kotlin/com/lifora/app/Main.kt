package com.lifora.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import com.lifora.app.data.Session
import com.lifora.app.notify.FocusIsland
import com.lifora.app.notify.OpenLinks
import com.lifora.app.notify.PhoneNotes
import com.lifora.app.platform.LocalPlatform
import com.lifora.app.platform.LockWatch
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.SwiftParts
import com.lifora.app.platform.window
import com.lifora.app.ui.components.blurredByPopups
import com.lifora.app.ui.login.LoginScreen
import com.lifora.app.ui.login.Setup
import com.lifora.app.ui.login.SetupGate
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.LockGate
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.widget.PhoneWidgets
import com.lifora.app.ui.theme.Shade
import kotlinx.coroutines.delay
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController

/** The app, made once. Swift gets it through ios/kit. */
class LiforaMain(swift: SwiftParts?, private val ctx: PlatformContext = PlatformContext.ofSystem(swift)) {
    private val session = Session(ctx)

    init {
        val prefs = UiPrefs(ctx)
        Appearance.load(prefs)
        Setup.begin(prefs, session)
        AppLock.load(prefs)
        LockWatch.start()
        PhoneNotes.start(ctx, session)
        PhoneWidgets.start(ctx, session)
    }

    /** The page that is the whole app. */
    fun page(): UIViewController = ComposeUIViewController {
        CompositionLocalProvider(LocalPlatform provides ctx) { LiforaTheme { Dressed(); Root(session) } }
    }

    /** A button in the Dynamic Island or on the lock screen: pause or go on, or end. [done] comes when it has happened: Lifora may be asleep behind other apps, and only stays awake until then. */
    fun focusButton(end: Boolean, done: () -> Unit) = PhoneNotes.look { if (end) FocusIsland.end(ctx, session) else FocusIsland.toggle(ctx, session); done() }

    /** A widget was tapped: "lifora://open?tab=tasks". */
    fun open(url: String) = OpenLinks.offer("/?" + url.substringAfter('?', ""))
}

/** What belongs to the iPhone follows the look too: the signs of its clock and battery, its keyboard, its own pages. */
@Composable
private fun Dressed() {
    val shade = Appearance.shade
    LaunchedEffect(shade) {
        // the window may be a moment later than its first page
        while (window() == null) delay(16)
        window()?.overrideUserInterfaceStyle = when (shade) {
            Shade.DARK -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
            Shade.LIGHT -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
            Shade.AUTO -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
        }
    }
}

/** The first screen, or the app once there is data on this phone. */
@Composable
fun Root(session: Session) {
    val auth by session.auth.collectAsState()
    Box(Modifier.fillMaxSize().blurredByPopups().background(Lc.bg)) {
        when (val a = auth) {
            is Session.Auth.SignedIn -> LockGate(session) { SetupGate(a.store) { AppShell(session, a.user, a.store) } }
            Session.Auth.SignedOut -> LoginScreen(session)
        }
    }
}
