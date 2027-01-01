package com.lifora.app.ui.login

import com.lifora.app.domain.APP
import com.lifora.app.domain.Edition
import com.lifora.app.platform.DEVICE
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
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
import com.lifora.app.platform.rememberFilePicker
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassPanel
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.ambient
import com.lifora.app.ui.components.isWide
import com.lifora.app.ui.components.rise
import com.lifora.app.ui.settings.BackupError
import com.lifora.app.ui.settings.BackupFile
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.WhatsNew
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The first screen: what Lifora is, and where the data is or shall be: in the person's own Google Drive, on this phone only, or in a backup file. There is no Lifora account. */
@Composable
fun LoginScreen(session: Session, problem: String? = null) {
    var error by rememberSaveable { mutableStateOf(problem) }
    // a new device: what the data brings along later is not a sign that Lifora was updated here
    val ctx = platformContext
    LaunchedEffect(Unit) { WhatsNew.firstStart(UiPrefs(ctx)) }
    val google = rememberGoogleConnect(session) { e -> error = e?.takeIf { it.status != ApiError.CANCELLED }?.message }
    val scope = rememberCoroutineScope()
    val pick = rememberFilePicker(listOf("application/json", "text/plain", "application/octet-stream")) { files ->
        files.firstOrNull()?.let { f ->
            scope.launch {
                try {
                    val text = withContext(Dispatchers.IO) { runCatching { f.bytes().toString(Charsets.UTF_8) }.getOrNull() } ?: throw BackupError("The file could not be read.")
                    session.startFromBackup(BackupFile.readRaw(text))
                } catch (e: BackupError) { error = e.message }
            }
        }
    }
    val choices: @Composable () -> Unit = {
        if (!Edition.google) Column(Modifier.fillMaxWidth().rise(3), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            PrimaryButton("Start", { session.startOnPhone() }, Modifier.fillMaxWidth())
            Text("Your data stays on this $DEVICE only. Keeping it in Google Drive comes later.", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = TextAlign.Center)
            Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
            Column(Modifier.fillMaxWidth().rise(6), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text("Have a backup file? One from Lifora works too: only the money in it is taken, and Lifora itself is not changed.", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = TextAlign.Center)
                error?.let { Text(it, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, color = Lc.bad, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
                GhostButton("Open backup file", { error = null; pick() }, Modifier.fillMaxWidth())
            }
        } else Column(Modifier.fillMaxWidth().rise(3), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            Text("Keep your data in your Google Drive", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(
                "Only this app can open it. Sign in with the same Google account on another device and everything is there.",
                style = MaterialTheme.typography.bodyMedium, color = Lc.muted,
            )
            error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Lc.bad, style = MaterialTheme.typography.bodyMedium) }
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                PrimaryButton(if (google.busy) "Please wait" else "Continue with Google", { error = null; google.start() }, Modifier.fillMaxWidth(), enabled = !google.busy)
                SecondaryButton("Use without Google", { session.startOnPhone() }, Modifier.fillMaxWidth(), enabled = !google.busy)
            }
            Text("Without Google, your data stays on this $DEVICE only. You can connect later in Settings.", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = TextAlign.Center)
            Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
            Column(Modifier.fillMaxWidth().rise(6), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text("Used Lifora before? Continue with Google and your data comes back, or open a backup file you saved.", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = Lc.muted, textAlign = TextAlign.Center)
                GhostButton("Open backup file", { error = null; pick() }, Modifier.fillMaxWidth(), enabled = !google.busy)
            }
        }
    }
    Box(Modifier.fillMaxSize().ambient(Lc)) {
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Bloom(72.dp)
            Text(if (com.lifora.app.domain.Together.test) "Lifora Test" else APP, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = Space.md).rise(1))
            // before anything is asked: what this is
            Text(if (Edition.money) "What you earn, spend, save and owe in one place." else "Your tasks, bills, habits and money in one place.", Modifier.padding(top = Space.xs, bottom = Space.xxl).rise(2), style = MaterialTheme.typography.bodyLarge.copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading), color = Lc.quiet, textAlign = TextAlign.Center)
            // a panel only where there is room around it
            Box(Modifier.widthIn(max = 420.dp).fillMaxWidth()) { if (isWide()) GlassPanel { Box(Modifier.padding(Space.xl)) { choices() } } else choices() }
        }
    }
}
