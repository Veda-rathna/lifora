package com.lifora.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import com.lifora.app.data.Session
import com.lifora.app.notify.OpenLinks
import com.lifora.app.notify.PhoneNotes
import com.lifora.app.platform.LocalPlatform
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.SwiftParts
import com.lifora.app.ui.components.blurredByPopups
import com.lifora.app.ui.login.LoginScreen
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.widget.PhoneWidgets
import platform.UIKit.UIViewController

/** The app, for Swift (iosApp/Lifora/LiforaApp.swift). Made once, before the first page: notifications tapped to start the app are waiting for it. */
class LiforaPhone(swift: SwiftParts?, private val ctx: PlatformContext = PlatformContext.ofSystem(swift)) {
    private val session = Session(ctx)

    init {
        PhoneNotes.start(ctx, session)
        PhoneWidgets.start(ctx, session)
    }

    /** The page that is the whole app. */
    fun page(): UIViewController = ComposeUIViewController {
        CompositionLocalProvider(LocalPlatform provides ctx) { LiforaTheme { Root(session) } }
    }

    /** A widget was tapped: "lifora://open?tab=tasks". */
    fun open(url: String) = OpenLinks.offer("/?" + url.substringAfter('?', ""))
}

/** The first screen, or the app once there is data on this phone. */
@Composable
fun Root(session: Session) {
    val auth by session.auth.collectAsState()
    Box(Modifier.fillMaxSize().blurredByPopups().background(Lc.bg)) {
        when (val a = auth) {
            is Session.Auth.SignedIn -> AppShell(session, a.user, a.store)
            Session.Auth.SignedOut -> LoginScreen(session)
        }
    }
}
