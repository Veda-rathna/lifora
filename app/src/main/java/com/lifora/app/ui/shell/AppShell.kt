package com.lifora.app.ui.shell

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lifora.app.data.Session
import com.lifora.app.model.User
import com.lifora.app.data.StateStore
import com.lifora.app.ui.screens.ScreenRegistry
import com.lifora.app.ui.theme.Lc

val Tab.icon: ImageVector
    get() = when (this) {
        Tab.HOME -> Icons.Outlined.Home; Tab.CALENDAR -> Icons.Outlined.CalendarMonth; Tab.TASKS -> Icons.Outlined.CheckBox
        Tab.MONEY -> Icons.Outlined.AccountBalanceWallet; Tab.TRACK -> Icons.Outlined.Timeline; Tab.ASSETS -> Icons.Outlined.Inventory2
        Tab.SETTINGS -> Icons.Outlined.Settings; Tab.NOTIFICATIONS -> Icons.Outlined.Notifications
    }

/**
 * The signed-in app: bottom bar on phones (Home, Calendar, Tasks, Money, More), a side rail on wider
 * screens and phones turned sideways. Android's back button walks the screen history; on Home it asks
 * for a second press before closing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell(session: Session, user: User, store: StateStore, startRoute: String = Tab.HOME.route) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val app = remember(user.id) { AppController(session, user, store, nav, snackbar, scope, context.applicationContext) }
    val entry by nav.currentBackStackEntryAsState()
    val tab = Tab.of(entry?.destination?.route) ?: Tab.HOME
    val config = LocalConfiguration.current
    val wide = config.screenWidthDp >= 600
    val short = config.screenHeightDp < 500
    var moreOpen by remember { mutableStateOf(false) }

    // Home with nothing open: first back press warns, a second one within 2 seconds closes the app
    val activity = LocalContext.current as? Activity
    var armed by remember { mutableLongStateOf(0L) }
    BackHandler(enabled = tab == Tab.HOME && nav.previousBackStackEntry == null) {
        if (System.currentTimeMillis() < armed) activity?.finish()
        else { armed = System.currentTimeMillis() + 2000; app.toast("Press back again to close Lifora") }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalApp provides app) {
        Scaffold(
            containerColor = Lc.bg,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (!wide) NavigationBar(containerColor = Lc.panel, tonalElevation = 0.dp) {
                    for (t in Tab.PHONE_MAIN) NavigationBarItem(
                        selected = tab == t, onClick = { app.go(t) }, icon = { Icon(t.icon, null) }, label = { NavLabel(t.label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Lc.panel3, selectedIconColor = Lc.ink, unselectedIconColor = Lc.muted, selectedTextColor = Lc.ink, unselectedTextColor = Lc.muted),
                    )
                    val inMore = tab in Tab.MORE
                    NavigationBarItem(
                        selected = inMore, onClick = { moreOpen = true },
                        icon = { Icon(if (inMore) tab.icon else Icons.Outlined.Menu, null) }, label = { NavLabel(if (inMore) tab.label else "More") },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Lc.panel3, selectedIconColor = Lc.ink, unselectedIconColor = Lc.muted, selectedTextColor = Lc.ink, unselectedTextColor = Lc.muted),
                    )
                }
            },
        ) { pad ->
            Row(Modifier.fillMaxSize().background(Lc.bg).padding(pad)) {
                if (wide) NavigationRail(containerColor = Lc.panel) {
                    // a phone turned sideways is short: the four main tabs and More, icons only
                    val items = if (short) Tab.PHONE_MAIN else Tab.NAV
                    val colors = NavigationRailItemDefaults.colors(indicatorColor = Lc.panel3, selectedIconColor = Lc.ink, unselectedIconColor = Lc.muted, selectedTextColor = Lc.ink, unselectedTextColor = Lc.muted)
                    for (t in items) NavigationRailItem(
                        selected = tab == t, onClick = { app.go(t) }, icon = { Icon(t.icon, contentDescription = if (short) t.label else null) },
                        label = if (short) null else { { Text(t.label, maxLines = 1) } }, alwaysShowLabel = !short, colors = colors,
                    )
                    if (short) {
                        val inMore = tab in Tab.MORE
                        NavigationRailItem(selected = inMore, onClick = { moreOpen = true }, icon = { Icon(if (inMore) tab.icon else Icons.Outlined.Menu, contentDescription = "More") }, label = null, alwaysShowLabel = false, colors = colors)
                    }
                }
                Box(Modifier.weight(1f)) {
                  WithOfflineBar(app) {
                    NavHost(nav, startDestination = "$startRoute?focus={focus}") {
                        for (t in Tab.entries) composable(
                            route = "${t.route}?focus={focus}",
                            arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null }),
                        ) { e -> ScreenRegistry.Screen(t, e.arguments?.getString("focus")) }
                    }
                  }
                }
            }
        }

        if (moreOpen) ModalBottomSheet(onDismissRequest = { moreOpen = false }, sheetState = rememberModalBottomSheetState(), containerColor = Lc.panel) {
            Column(Modifier.navigationBarsPadding()) {
                Text("More", style = androidx.compose.material3.MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                for (t in Tab.MORE) ListItem(
                    headlineContent = { Text(t.label) }, supportingContent = { Text(MORE_HINT[t].orEmpty(), color = Lc.muted) },
                    leadingContent = { Icon(t.icon, null) },
                    colors = ListItemDefaults.colors(containerColor = Lc.panel),
                    modifier = Modifier.padding(horizontal = 8.dp).clickable { moreOpen = false; app.go(t) },
                )
            }
        }

        ScreenRegistry.GlobalSheets()
        ShellHooks()
        com.lifora.app.notify.NotifyHooks(app)

        app.asking?.let { q ->
            AlertDialog(
                onDismissRequest = { q.answer.complete(false) },
                title = { Text(q.title) },
                text = q.body?.let { { Text(it) } },
                confirmButton = { TextButton({ q.answer.complete(true) }) { Text(q.ok, color = if (q.danger) Lc.bad else Lc.ink) } },
                dismissButton = q.cancel?.let { { TextButton({ q.answer.complete(false) }) { Text(it, color = Lc.muted) } } },
                containerColor = Lc.panel2,
            )
        }
    }
}

private val MORE_HINT = mapOf(Tab.TRACK to "Habits, goals, focus timer and week review", Tab.ASSETS to "Bike, car, appliances and renewals", Tab.SETTINGS to "Account, alerts, categories and backups")

/** Tab bar label: follows the phone's text size up to 1.15x, so "Calendar" still fits under its icon with large text. */
@Composable
private fun NavLabel(text: String) {
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val size = 12f * minOf(scale, 1.15f) / scale
    Text(text, maxLines = 1, softWrap = false, fontSize = androidx.compose.ui.unit.TextUnit(size, androidx.compose.ui.unit.TextUnitType.Sp))
}
