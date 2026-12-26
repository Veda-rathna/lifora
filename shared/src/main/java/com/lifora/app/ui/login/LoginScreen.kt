package com.lifora.app.ui.login

import com.lifora.app.platform.DEVICE
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lifora.app.data.ApiError
import com.lifora.app.data.Session
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassPanel
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.ambient
import com.lifora.app.ui.components.isWide
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.WhatsNew
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaLogo
import com.lifora.app.ui.theme.Space

/** The first screen: keep the data in the person's own Google Drive, or on this phone only. There is no Lifora account. */
@Composable
fun LoginScreen(session: Session, problem: String? = null) {
    var error by rememberSaveable { mutableStateOf(problem) }
    // a new device: what the data brings along later is not a sign that Lifora was updated here
    val ctx = platformContext
    LaunchedEffect(Unit) { WhatsNew.firstStart(UiPrefs(ctx)) }
    val google = rememberGoogleConnect(session) { e -> error = e?.takeIf { it.status != ApiError.CANCELLED }?.message }
    val choices: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            Text("Keep your data in your Google Drive", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(
                "It is saved in a private Lifora folder that only this app can open. Sign in with the same Google account on another device and everything is there.",
                style = MaterialTheme.typography.bodyMedium, color = Lc.muted,
            )
            error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Lc.bad, style = MaterialTheme.typography.bodyMedium) }
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                PrimaryButton(if (google.busy) "Please wait" else "Continue with Google", { error = null; google.start() }, Modifier.fillMaxWidth(), enabled = !google.busy)
                GhostButton("Use without Google", { session.startOnPhone() }, Modifier.fillMaxWidth(), enabled = !google.busy)
            }
            Text("Without Google, your data stays on this $DEVICE only. You can connect later in Settings.", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = TextAlign.Center)
        }
    }
    Box(Modifier.fillMaxSize().ambient(Lc)) {
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(LiforaLogo, null, Modifier.size(56.dp), tint = Lc.ink)
            Text("Lifora", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = Space.md, bottom = Space.xxl))
            // a panel only where there is room around it
            Box(Modifier.widthIn(max = 420.dp).fillMaxWidth()) { if (isWide()) GlassPanel { Box(Modifier.padding(Space.xl)) { choices() } } else choices() }
        }
    }
}
