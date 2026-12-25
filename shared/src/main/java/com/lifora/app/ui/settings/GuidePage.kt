package com.lifora.app.ui.settings

import androidx.compose.runtime.Composable
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.guide.GuideLauncher
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.icon

/** What the pages in the bar are for. The others say it themselves ([Place.about]). */
private val MAIN = mapOf(
    Tab.HOME to "What matters today", Tab.CALENDAR to "Your day, week and month",
    Tab.TASKS to "Things to do, with dates and reminders", Tab.MONEY to "Expenses, bills, budgets, income and accounts",
)

/** Settings > How to use Lifora: the short guide, what every page is for, and what is easily missed. Each row opens what it speaks of. */
@Composable
internal fun GuidePage() {
    val app = LocalApp.current
    SCard {
        SRow("Quick guide", desc = "Four short steps to set up Lifora") {
            SecondaryButton("Show guide", {
                app.update { it.copy(settings = it.settings.copy(guideDone = false, guideStep = 0)) }
                GuideLauncher.open()
            })
        }
    }
    SHead(if (IS_COMPUTER) "In the menu at the left" else "In the bar")
    SCard { for (t in Tab.PHONE_MAIN) ActionRow(t.label, { app.go(t) }, desc = MAIN[t], icon = t.icon) }
    SHead(if (IS_COMPUTER) "Also in the menu" else "Under More")
    SCard { for (p in Place.TILES) ActionRow(p.label, { app.open(p) }, desc = p.about, icon = p.icon) }
    SHead("Good to know")
    SCard {
        ActionRow("Add in plain words", { app.modal = ShellModal.Quick("") }, desc = "Type Petrol 500 or Gym 6am daily, and Lifora fills in the rest")
        if (!IS_COMPUTER) ActionRow("Add by speaking", { app.modal = ShellModal.Voice() }, desc = "Say it in English or Tamil")
        ActionRow("Search everything", { app.modal = ShellModal.Search }, desc = "Tasks, money, habits and settings in one place")
        ActionRow("Plan my tasks for me", { app.modal = ShellModal.AutoPlan() }, desc = "Lifora finds a free time for each task")
        if (IS_COMPUTER) ActionRow("Ask an AI assistant", { app.go(Tab.SETTINGS, SPage.ASSISTANTS.key) }, desc = "Connect Claude, ChatGPT, Gemini or Grok Bot and ask about your day")
    }
}
