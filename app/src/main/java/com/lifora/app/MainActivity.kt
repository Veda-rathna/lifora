package com.lifora.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.lifora.app.data.Session
import com.lifora.app.ui.login.LoginScreen
import com.lifora.app.ui.login.SetupGate
import com.lifora.app.platform.hidePreview
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.LockGate
import com.lifora.app.ui.theme.KeepDressed
import com.lifora.app.ui.theme.dressNow
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.Lc

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        dressNow()
        super.onCreate(savedInstanceState)
        val session = session
        if (savedInstanceState == null) launchInbox?.postIntent(intent)
        setContent { LiforaTheme { KeepDressed(); val private = AppLock.on || AppLock.hiddenOpen; LaunchedEffect(private) { hidePreview(private) }; Root(session) } }
    }

    // turning the phone makes the page anew, which is not leaving it
    override fun onStop() { super.onStop(); session.finishWriting(); if (!isChangingConfigurations) AppLock.left() }
    override fun onStart() { super.onStart(); AppLock.back() }

    /** A link, launcher shortcut or notification opened the running app. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launchInbox?.postIntent(intent)
    }
}

/** The first screen, or the app once there is data on this phone. */
@Composable
fun Root(session: Session) {
    val auth by session.auth.collectAsState()
    Box(Modifier.fillMaxSize().background(Lc.bg)) {
        when (val a = auth) {
            is Session.Auth.SignedIn -> LockGate(session) { SetupGate(a.store) { AppShell(session, a.user, a.store) } }
            Session.Auth.SignedOut -> LoginScreen(session)
        }
    }
}
