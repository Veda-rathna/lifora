package com.lifora.app.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.data.Session
import com.lifora.app.data.StateStore
import com.lifora.app.domain.Guide
import com.lifora.app.model.Choice
import com.lifora.app.model.State
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.ambient
import com.lifora.app.ui.guide.ASK_REMINDERS
import com.lifora.app.ui.settings.LookChoices
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.WhatsNew
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Look
import com.lifora.app.ui.theme.Space

/**
 * A new installation asks three things. It starts flat, dark and white, asks for the data (LoginScreen: Google, a backup file, or nothing yet), then for the look ([SetupGate]), and
 * opens the app, which asks what the person uses (ui/guide/GuideHost.kt). A device that had Lifora before sees none of this and keeps its look, also after signing out.
 */
object Setup {
    private const val KEY = "setup"
    /** The look is still to be chosen: the app waits behind that page, also when it was closed there. */
    var waiting by mutableStateOf(false); private set

    /** At every start, after [Appearance.load] and before the first page. True on a new installation. */
    fun begin(prefs: UiPrefs, session: Session): Boolean {
        waiting = prefs.get(KEY) == ASK
        val new = session.auth.value is Session.Auth.SignedOut && prefs.get(KEY) == null && prefs.get(WhatsNew.SEEN) == null && Appearance.KEYS.all { prefs.get(it) == null }
        if (new) { Appearance.set(prefs, Look.FLAT); prefs.set(KEY, ASK); waiting = true }
        return new
    }

    /** Data that was there before this device: the look it brings is what the page starts with. */
    internal fun arrived(prefs: UiPrefs, state: State): Boolean {
        val said = state.choices.filter { it.id in Appearance.KEYS }.associate { it.id to it.value }
        if (said.isEmpty()) return false
        for (k in Appearance.KEYS) prefs.set(k, said[k]?.ifEmpty { null })
        Appearance.load(prefs)
        return true
    }

    /** The look is chosen. In data that was there before, the person's other devices keep theirs: what they never chose is noted as such, or this new choice would go to them. */
    internal fun finish(prefs: UiPrefs, store: StateStore) {
        val s = store.state.value
        if (used(s)) {
            val open = Appearance.KEYS.filter { k -> s.choices.none { it.id == k } }
            if (open.isNotEmpty()) store.update { st -> st.copy(choices = st.choices + open.map { Choice(it, "") }) }
        }
        prefs.set(KEY, "done"); prefs.set(ASK_REMINDERS, ASK); asked()
    }

    /** Also for tests, which open the page without a new installation. */
    internal fun ask() { waiting = true }
    internal fun asked() { waiting = false }

    private fun used(s: State) = s.settings.guideDone == true || s.settings.guideStep != null || s.settings.onboarded || !Guide.isEmptyAccount(s)

    private const val ASK = "ask"
}

/** The app, or before it the page that asks for the look while [Setup.waiting]. */
@Composable
fun SetupGate(store: StateStore, app: @Composable () -> Unit) {
    val ready by store.ready.collectAsState()
    if (Setup.waiting && ready) LookStep(store) else app()
}

@Composable
internal fun LookStep(store: StateStore) {
    val ctx = platformContext
    val prefs = remember { UiPrefs(ctx) }
    val brought = remember(store) { Setup.arrived(prefs, store.state.value) }
    Box(Modifier.fillMaxSize().ambient(Lc), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize().systemBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg).padding(top = Space.xxl, bottom = Space.lg)) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text("Make Lifora yours", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    Text(
                        if (brought) "This is the look you had before. Keep it or change it." else "Pick a theme and a colour. You can change them later in Settings.",
                        style = MaterialTheme.typography.bodyMedium, color = Lc.quiet,
                    )
                }
                LookChoices(prefs, first = true)
            }
            Box(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.md)) {
                PrimaryButton("Open Lifora", { Setup.finish(prefs, store) }, Modifier.fillMaxWidth())
            }
        }
    }
}
