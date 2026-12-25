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

/** What "More" opens. Each is one page about one thing, [about] says what for (Settings > How to use Lifora); [tab] and [focus] are the route behind it, the same ones links and widgets use. */
enum class Place(val label: String, val icon: ImageVector, val tab: Tab, val focus: String?, val about: String) {
    HABITS("Habits", Icons.Outlined.CheckCircle, Tab.TRACK, "habits", "What you do again and again, day by day"),
    GOALS("Goals", Icons.Outlined.Flag, Tab.TRACK, "goals", "Something bigger, with its steps, habits and savings"),
    FOCUS("Focus", Icons.Outlined.Timer, Tab.TRACK, "timer", "A timer for one thing at a time"),
    PROGRESS("Progress", Icons.Outlined.Insights, Tab.TRACK, "review", "How your week, your life areas and your habits go"),
    ASSETS("Assets", Icons.Outlined.Inventory2, Tab.ASSETS, "assets", "Your bike, car or AC, with services and costs"),
    RENEWALS("Renewals", Icons.Outlined.Autorenew, Tab.ASSETS, "renewals", "Insurance, licences and other things that run out"),
    SETTINGS("Settings", Icons.Outlined.Settings, Tab.SETTINGS, null, "Change how Lifora works");

    companion object { val TILES = entries - SETTINGS }
}
