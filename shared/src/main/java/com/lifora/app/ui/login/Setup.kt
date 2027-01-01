package com.lifora.app.ui.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lifora.app.data.Session
import com.lifora.app.data.StateStore
import com.lifora.app.domain.Guide
import com.lifora.app.domain.Use
import com.lifora.app.model.Choice
import com.lifora.app.model.State
import com.lifora.app.ui.guide.ASK_REMINDERS
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.WhatsNew
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.Look

/**
 * The first start of a new installation. It starts flat, dark and white, asks for the data (LoginScreen: Google, a backup file, or nothing yet), then for the features and the look, one question on a page
 * (SetupPages.kt), and opens the app. A device that had Lifora before sees none of this and keeps its look, also after signing out.
 */
object Setup {
    private const val KEY = "setup"
    /** Something is still to be chosen: the app waits behind those pages, also when it was closed there. */
    var waiting by mutableStateOf(false); private set

    /** The person uses Social Link as well: the page to connect it opens after the last question (ui/together). */
    var social by mutableStateOf(false)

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

    /** Where the person was when Lifora was closed in between, and what they had picked. */
    internal fun step(prefs: UiPrefs): SetupStep? = SetupStep.shown.find { it.name == prefs.get(STEP) }
    internal fun picked(prefs: UiPrefs): Set<Use> = prefs.get(PICKED)?.split(",")?.let { ids -> Use.entries.filter { it.id in ids } }?.toSet() ?: Use.entries.filter { it.first }.toSet()
    internal fun keep(prefs: UiPrefs, step: SetupStep, picked: Set<Use>) { prefs.set(STEP, step.name); prefs.set(PICKED, picked.joinToString(",") { it.id }) }

    /**
     * All is chosen. In data that was there before, [picked] was not asked, and the person's other devices keep their look: what they never chose is noted as such, or this new choice would go to them.
     * [sample]: a new account starts with the sample data.
     */
    internal fun finish(prefs: UiPrefs, store: StateStore, picked: Set<Use> = emptySet(), sample: Boolean = false) {
        val s = store.state.value
        if (used(s)) {
            val open = Appearance.KEYS.filter { k -> s.choices.none { it.id == k } }
            if (open.isNotEmpty()) store.update { st -> st.copy(choices = st.choices + open.map { Choice(it, "") }) }
        } else store.update { if (used(it)) it else if (sample) Guide.sample(it) else Guide.start(it, picked) }
        prefs.set(KEY, "done"); prefs.set(STEP, null); prefs.set(PICKED, null); prefs.set(ASK_REMINDERS, ASK); asked()
    }

    /** Also for tests, which open the page without a new installation. */
    internal fun ask() { waiting = true }
    internal fun asked() { waiting = false }

    internal fun used(s: State) = s.settings.guideDone == true || s.settings.guideStep != null || s.settings.onboarded || !Guide.isEmptyAccount(s)

    private const val ASK = "ask"
    private const val STEP = "setup.step"
    private const val PICKED = "setup.picked"
}
