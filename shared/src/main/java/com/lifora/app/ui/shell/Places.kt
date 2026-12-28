package com.lifora.app.ui.shell

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.ui.graphics.vector.ImageVector

/** What "More" opens. Each is one page about one thing; [tab] and [focus] are the route behind it, the same ones links and widgets use. */
enum class Place(val label: String, val icon: ImageVector, val tab: Tab, val focus: String?) {
    HABITS("Habits", Icons.Outlined.CheckCircle, Tab.TRACK, "habits"),
    GOALS("Goals", Icons.Outlined.Flag, Tab.TRACK, "goals"),
    FOCUS("Focus", Icons.Outlined.Timer, Tab.TRACK, "timer"),
    PROGRESS("Progress", Icons.Outlined.Insights, Tab.TRACK, "review"),
    ASSETS("Vehicles and home", Icons.Outlined.Inventory2, Tab.ASSETS, "assets"),
    RENEWALS("Renewals", Icons.Outlined.Autorenew, Tab.ASSETS, "renewals"),
    SETTINGS("Settings", Icons.Outlined.Settings, Tab.SETTINGS, null);

    companion object { val TILES = entries - SETTINGS }
}
