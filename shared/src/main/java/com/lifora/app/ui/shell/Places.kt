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
import com.lifora.app.domain.Use
import com.lifora.app.domain.Uses
import com.lifora.app.model.Settings

/** What "More" opens. Each is one page about one thing; [tab] and [focus] are the route behind it, the same ones links and widgets use. */
enum class Place(val label: String, val icon: ImageVector, val tab: Tab, val focus: String?, val use: Use? = null) {
    HABITS("Habits", Icons.Outlined.CheckCircle, Tab.TRACK, "habits", Use.HABITS),
    GOALS("Goals", Icons.Outlined.Flag, Tab.TRACK, "goals", Use.GOALS),
    FOCUS("Focus", Icons.Outlined.Timer, Tab.TRACK, "timer", Use.FOCUS),
    PROGRESS("Progress", Icons.Outlined.Insights, Tab.TRACK, "review"),
    ASSETS("Vehicles and home", Icons.Outlined.Inventory2, Tab.ASSETS, "assets", Use.ASSETS),
    RENEWALS("Renewals", Icons.Outlined.Autorenew, Tab.ASSETS, "renewals", Use.RENEWALS),
    SETTINGS("Settings", Icons.Outlined.Settings, Tab.SETTINGS, null);

    companion object {
        val TILES = entries - SETTINGS
        /** What stands in More, and what under "Not used yet" there. */
        fun used(s: Settings) = TILES.filter { p -> p.use?.let { Uses.used(s, it) } != false }
        fun unused(s: Settings) = TILES.filter { p -> p.use?.let { Uses.used(s, it) } == false }
    }
}
