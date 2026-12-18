package com.lifora.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.lifora.app.data.Session
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.login.LoginScreen
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaColors
import com.lifora.app.ui.theme.LiforaLogo
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.Lc

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val bg = LiforaColors().bg.toArgb()
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(bg), navigationBarStyle = SystemBarStyle.dark(bg))
        super.onCreate(savedInstanceState)
        val session = session
        // a tapped notification (or shortcut) carries the web-style link it opens
        if (savedInstanceState == null) com.lifora.app.notify.OpenLinks.offer(intent)
        setContent { LiforaTheme { Root(session) } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.lifora.app.notify.OpenLinks.offer(intent)
    }
}

/** Sign-in screen or the app (src/Root.tsx). */
@Composable
fun Root(session: Session) {
    val auth by session.auth.collectAsState()
    Box(Modifier.fillMaxSize().background(Lc.bg)) {
        when (val a = auth) {
            is Session.Auth.SignedIn -> {
                val ready by a.store.ready.collectAsState()
                val err by a.store.loadError.collectAsState()
                if (ready) AppShell(session, a.user, a.store) else Splash(err, onRetry = { a.store.refresh() }, onSignOut = { session.check() })
            }
            Session.Auth.SignedOut -> LoginScreen(session)
            Session.Auth.Checking -> Splash(null)
            is Session.Auth.Failed -> Splash(a.message, onRetry = { session.check() })
        }
    }
}

@Composable
fun Splash(error: String?, onRetry: (() -> Unit)? = null, onSignOut: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Icon(LiforaLogo, null, Modifier.size(40.dp), tint = Lc.ink)
        Text("Lifora", style = MaterialTheme.typography.titleLarge)
        if (error == null) Text("Loading your data…", color = Lc.muted)
        else {
            Text(error, color = Lc.bad)
            onRetry?.let { PrimaryButton("Try again", it) }
            onSignOut?.let { GhostButton("Sign out", it) }
        }
    }
}
