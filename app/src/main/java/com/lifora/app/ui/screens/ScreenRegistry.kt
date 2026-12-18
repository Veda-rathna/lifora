package com.lifora.app.ui.screens

import androidx.compose.runtime.Composable
import com.lifora.app.ui.components.NotPortedYet
import com.lifora.app.ui.shell.Tab

/**
 * Which composable draws each tab, and the sheets that can open over any screen.
 * Each feature package (ui/home, ui/tasks, ...) replaces its placeholder line here.
 */
object ScreenRegistry {
    @Composable
    fun Screen(tab: Tab, focus: String?) {
        when (tab) {
            Tab.HOME -> com.lifora.app.ui.home.HomeScreen(focus)
            Tab.CALENDAR -> com.lifora.app.ui.calendar.CalendarScreen(focus)
            Tab.TASKS -> com.lifora.app.ui.tasks.TasksScreen(focus)
            Tab.MONEY -> NotPortedYet("Money")
            Tab.TRACK -> NotPortedYet("Track")
            Tab.ASSETS -> NotPortedYet("Assets")
            Tab.SETTINGS -> NotPortedYet("Settings")
            Tab.NOTIFICATIONS -> NotPortedYet("Notifications")
        }
    }

    /** Add menu and forms (LocalApp.add), search / today / quick / auto-plan (LocalApp.modal). */
    @Composable
    fun GlobalSheets() {
        com.lifora.app.ui.add.AddHost()
        com.lifora.app.ui.sheets.ModalHost()
    }
}
