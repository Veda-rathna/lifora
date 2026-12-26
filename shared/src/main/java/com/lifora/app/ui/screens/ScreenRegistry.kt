package com.lifora.app.ui.screens

import androidx.compose.runtime.Composable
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
            Tab.MONEY -> com.lifora.app.ui.money.MoneyScreen(focus)
            Tab.TRACK -> com.lifora.app.ui.track.TrackScreen(focus)
            Tab.ASSETS -> com.lifora.app.ui.assets.AssetsScreen(focus)
            Tab.SETTINGS -> com.lifora.app.ui.settings.SettingsScreen(focus)
            Tab.NOTIFICATIONS -> com.lifora.app.ui.notifications.NotificationsScreen(focus)
        }
    }

    /** Add menu and forms (LocalApp.add), search / today / quick / auto-plan (LocalApp.modal). */
    @Composable
    fun GlobalSheets() {
        com.lifora.app.ui.add.AddHost()
        com.lifora.app.ui.sheets.ModalHost()
        com.lifora.app.ui.guide.GuideHost()
        com.lifora.app.ui.shell.UpdateHost()
        com.lifora.app.ui.shell.WhatsNewHost()
    }
}
