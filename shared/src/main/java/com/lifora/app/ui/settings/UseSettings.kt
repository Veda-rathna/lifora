package com.lifora.app.ui.settings

import com.lifora.app.domain.Edition
import androidx.compose.runtime.Composable
import com.lifora.app.domain.Use
import com.lifora.app.domain.Uses
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.NOT_USED
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState

/** Settings > What you use: the pages one can do without (domain/Uses.kt). Nothing is deleted when one is switched off. */
@Composable
internal fun UseSettings() {
    val app = LocalApp.current
    val s = appState().settings
    SNote("What you switch off moves to \u201c$NOT_USED\u201d at the end of ${if (Edition.money) "More and of the Overview" else if (IS_COMPUTER) "the menu" else "More"}. Nothing is deleted, the search still finds it, and opening it brings it back.")
    SCard { for (u in Use.offered) SwitchRow(u.label, Uses.used(s, u), { on -> app.update { it.copy(settings = Uses.set(it.settings, u, on)) } }, desc = u.about) }
    SNote(if (Edition.money) "Expenses and Bills are always there." else "Tasks, Calendar and Progress are always there.")
}
