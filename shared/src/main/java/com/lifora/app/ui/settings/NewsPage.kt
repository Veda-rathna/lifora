package com.lifora.app.ui.settings

import com.lifora.app.domain.APP
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.lifora.app.data.ReleaseNotes
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.title
import com.lifora.app.ui.theme.Space

private const val RELEASES = "https://github.com/Veda-rathna/lifora/releases"
/** Versions that are open at first; the rest is one press away. */
private const val FIRST = 3

/** The last part of Settings > About and updates: the notes of every version of this app, the newest at the top. */
@Composable
internal fun News() {
    val web = LocalUriHandler.current
    val all = ReleaseNotes.of()
    var older by rememberSaveable { mutableStateOf(false) }
    SHead(NEWS)
    for ((i, n) in (if (older) all else all.take(FIRST)).withIndex()) key(n.version) {
        CardTitle(title(n), Modifier.padding(top = if (i == 0) 0.dp else Space.lg, bottom = Space.sm))
        SCard { for (t in n.things) SRow(t.name, desc = t.about) }
    }
    if (!older && all.size > FIRST) SecondaryButton("Show older versions", { older = true }, Modifier.padding(top = Space.lg))
    SHead("Every version with its files")
    // openUri throws where there is no browser
    SCard { ActionRow("Open on GitHub", { runCatching { web.openUri(RELEASES) } }, desc = "Where $APP is published") }
}
