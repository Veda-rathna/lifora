package com.lifora.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import com.lifora.app.data.Session
import com.lifora.app.ui.login.LoginScreen
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaColors
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.Lc

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val bg = LiforaColors().bg.toArgb()
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(bg), navigationBarStyle = SystemBarStyle.dark(bg))
        super.onCreate(savedInstanceState)
        val session = session
        if (savedInstanceState == null) launchInbox?.postIntent(intent)
        setContent { LiforaTheme { Root(session) } }
    }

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
            is Session.Auth.SignedIn -> AppShell(session, a.user, a.store)
            Session.Auth.SignedOut -> LoginScreen(session)
        }
    }
}
