package com.lifora.app.ui.shell

import com.lifora.app.domain.APP
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.data.ReleaseNotes
import com.lifora.app.data.VersionNews
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Guide
import com.lifora.app.platform.APP_VERSION
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassForm
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.settings.NEWS
import com.lifora.app.ui.settings.SPage
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * "What's new" once after every update, however the new version came: by the button, by hand or from a store. It is there again at the next start until the
 * person closes it. Kept for this device only, because each device is updated by itself.
 */
object WhatsNew {
    /** What the pop-up shows; empty while it is closed. */
    var open by mutableStateOf(emptyList<VersionNews>())
    /** False in tests, where every start is the first one of this version. */
    var shows = true

    /** The versions the person has not read about. */
    fun due(prefs: UiPrefs): List<VersionNews> = if (shows) ReleaseNotes.since(prefs.get(SEEN), APP_VERSION) else emptyList()
    fun seen(prefs: UiPrefs) { if (prefs.get(SEEN) != APP_VERSION) prefs.set(SEEN, APP_VERSION) }
    /** Lifora is new on this device, so nothing in it is "new". */
    fun firstStart(prefs: UiPrefs) { if (prefs.get(SEEN) == null) seen(prefs) }

    /** The version whose notes were closed last. */
    const val SEEN = "news.seen"
}

@Composable
fun WhatsNewHost() {
    val app = LocalApp.current
    if (!app.inApp) return
    LaunchedEffect(app) {
        WhatsNew.open = emptyList()
        app.store.ready.first { it }
        if (Guide.shouldShowGuide(app.state)) WhatsNew.firstStart(app.prefs)
        val news = WhatsNew.due(app.prefs)
        if (news.isEmpty()) { if (WhatsNew.shows) WhatsNew.seen(app.prefs); return@LaunchedEffect }
        // the page comes first, and so does what the person opened Lifora for
        delay(700)
        snapshotFlow { !AppLock.locked && Updates.forms == 0 && app.add == null && app.modal == null }.first { it }
        WhatsNew.open = news
    }
    if (WhatsNew.open.isNotEmpty()) WhatsNewSheet(WhatsNew.open, onAll = { app.go(Tab.SETTINGS, "${SPage.ABOUT.key}:$NEWS") }) { WhatsNew.open = emptyList(); WhatsNew.seen(app.prefs) }
}

/** "Version 3.12.0, 26 Dec 2026" */
internal fun title(n: VersionNews) = "${if (n.test) "Test version" else "Version"} ${n.version}, ${Dates.nice(n.date, withYear = true)}"

@Composable
internal fun WhatsNewSheet(news: List<VersionNews>, onAll: () -> Unit, onClose: () -> Unit) = GlassForm(
    "What's new in $APP", onClose, inline = LocalInlineSheets.current, subtitle = news.singleOrNull()?.let(::title) ?: "Since your last update", maxWidth = 480,
    footer = { GhostButton("All versions", { onClose(); onAll() }); PrimaryButton("Got it", onClose) },
) {
    for (n in news) key(n.version) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
            if (news.size > 1) CardTitle(title(n))
            for (t in n.things) Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(t.name, style = MaterialTheme.typography.bodyLarge, color = Lc.ink)
                if (t.about != null) Text(t.about, style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            }
        }
    }
}
