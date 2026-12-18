package com.lifora.app

import android.content.Intent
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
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
import kotlinx.coroutines.launch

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

/** Sign-in screen or the app (src/Root.tsx). */
@Composable
fun Root(session: Session) {
    val auth by session.auth.collectAsState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // the browser brought back a Google sign-in (docs/GOOGLE_SIGNIN.md)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val inbox = remember { ctx.launchInbox }
    val signIn by (inbox?.signIn ?: kotlinx.coroutines.flow.MutableStateFlow(null)).collectAsState()
    LaunchedEffect(signIn) {
        val r = signIn ?: return@LaunchedEffect
        inbox?.clearSignIn()
        session.googleSignedIn(r.signInCode, r.signInError, com.lifora.app.data.GoogleAuth(ctx, session.api).takeVerifier())
    }
    Box(Modifier.fillMaxSize().background(Lc.bg)) {
        when (val a = auth) {
            is Session.Auth.SignedIn -> {
                val ready by a.store.ready.collectAsState()
                val err by a.store.loadError.collectAsState()
                if (ready) AppShell(session, a.user, a.store) else Splash(err, onRetry = { a.store.refresh() }, onSignOut = { scope.launch { session.signOut() } })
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
