package com.lifora.app.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Snackbar
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.lifora.app.ui.components.GlassAsk
import com.lifora.app.ui.components.GlassSheet
import com.lifora.app.ui.components.GlassTravel
import com.lifora.app.ui.components.LocalBottomBar
import com.lifora.app.ui.components.LocalGlassBackdrop
import com.lifora.app.ui.components.TabSpot
import com.lifora.app.ui.components.liquidGlass
import com.lifora.app.ui.components.swell
import com.lifora.app.ui.theme.LiforaColors
import com.lifora.app.ui.theme.glassRim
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
import com.lifora.app.ui.theme.glass
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement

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
        // the page fills the whole screen and the glass bar floats over it, bending the rows that pass underneath
        val page = rememberLayerBackdrop(onDraw = remember { { drawRect(LiforaColors().bg); drawContent() } })
        val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val showBar = !wide && !typing
        Box(Modifier.fillMaxSize().background(Lc.bg)) {
            Row(Modifier.fillMaxSize().then(if (wide) Modifier else Modifier.layerBackdrop(page))) {
                if (wide) SideRail(tab, short, onGo = { app.go(it) }, onMore = { moreOpen = true })
                Box(Modifier.weight(1f)) {
                    CompositionLocalProvider(LocalBottomBar provides if (showBar) navInset + TAB_BAR else navInset) {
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
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                SnackbarHost(snackbar) { d ->
                    Snackbar(d, Modifier.padding(horizontal = 14.dp).widthIn(max = 480.dp).border(1.dp, glassRim(Lc), RoundedCornerShape(24.dp)), shape = RoundedCornerShape(24.dp), containerColor = Lc.sheet, contentColor = Lc.ink, actionColor = Lc.ink)
                }
                if (showBar) CompositionLocalProvider(LocalGlassBackdrop provides page) { TabPill(tab, onGo = { app.go(it) }, onMore = { moreOpen = true }) }
                else Spacer(Modifier.navigationBarsPadding().height(8.dp))
            }
        }

        if (moreOpen) GlassSheet({ moreOpen = false }) {
            Column(Modifier.navigationBarsPadding()) {
                Text("More", style = androidx.compose.material3.MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                for (t in Tab.MORE) ListItem(
                    headlineContent = { Text(t.label) }, supportingContent = { Text(MORE_HINT[t].orEmpty(), color = Lc.muted) },
                    leadingContent = { Icon(t.icon, null) },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    modifier = Modifier.padding(horizontal = 8.dp).clickable { moreOpen = false; app.go(t) },
                )
            }
        }

        ScreenRegistry.GlobalSheets()
        ShellHooks()
        com.lifora.app.notify.NotifyHooks(app)

        app.asking?.let { q ->
            GlassAsk(q.title, q.body, q.ok, q.cancel, q.danger, onOk = { q.answer.complete(true) }, onCancel = { q.answer.complete(false) })
        }
    }
}

private val MORE_HINT = mapOf(Tab.TRACK to "Habits, goals, focus timer and week review", Tab.ASSETS to "Bike, car, appliances and renewals", Tab.SETTINGS to "Account, alerts, categories and backups")

/** Height of the floating tab bar with the gaps around it. */
private val TAB_BAR = 82.dp

/** Tablets and phones turned sideways: a floating glass column of tabs. A short screen shows the four main tabs and More, icons only. */
@Composable
private fun SideRail(tab: Tab, short: Boolean, onGo: (Tab) -> Unit, onMore: () -> Unit) {
    val items = if (short) Tab.PHONE_MAIN else Tab.NAV
    Box(Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)).padding(start = 12.dp, top = 8.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.glass(Lc, RoundedCornerShape(34.dp), Lc.glassBar).padding(6.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (t in items) RailItem(t.icon, t.label, tab == t, !short) { onGo(t) }
            if (short) { val inMore = tab in Tab.MORE; RailItem(if (inMore) tab.icon else Icons.Outlined.Menu, "More", inMore, false, onMore) }
        }
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, on: Boolean, showLabel: Boolean, onClick: () -> Unit) {
    val c = Lc
    val fg = if (on) c.onAccent else c.muted
    Column(
        Modifier.width(if (showLabel) 84.dp else 56.dp).heightIn(min = if (showLabel) 64.dp else 52.dp).clip(RoundedCornerShape(28.dp)).background(if (on) c.accent else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick).semantics(mergeDescendants = true) { selected = on; contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = fg)
        if (showLabel) NavLabel(label, fg)
    }
}

/** Tab label: follows the phone's text size up to 1.15x, so "Calendar" still fits under its icon with large text. */
@Composable
private fun NavLabel(text: String, color: androidx.compose.ui.graphics.Color) {
    val scale = LocalDensity.current.fontScale
    val size = 12f * minOf(scale, 1.15f) / scale
    Text(text, color = color, maxLines = 1, softWrap = false, fontSize = androidx.compose.ui.unit.TextUnit(size, androidx.compose.ui.unit.TextUnitType.Sp))
}

/**
 * The phone tab bar: a floating pill of clear glass over the page. The current tab sits under a white pill that travels
 * like the reference tabs (it becomes a lens on the way); right after a tap it widens to show the tab's name for a moment.
 */
@Composable
private fun TabPill(tab: Tab, onGo: (Tab) -> Unit, onMore: () -> Unit) {
    val c = Lc
    val inMore = tab in Tab.MORE
    var say by remember { mutableStateOf<Tab?>(null) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(tab) {
        if (first) { first = false; return@LaunchedEffect }
        say = tab; kotlinx.coroutines.delay(1700); say = null
    }
    val items = Tab.PHONE_MAIN.map { Triple(it, it.icon, it.label) } + Triple(if (inMore) tab else null, if (inMore) tab.icon else Icons.Outlined.Menu, if (inMore) tab.label else "More")
    val spots = remember { mutableStateMapOf<Int, TabSpot>() }
    val current = if (inMore) items.lastIndex else Tab.PHONE_MAIN.indexOf(tab)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = 400.dp).fillMaxWidth().liquidGlass(CircleShape, blur = 7.dp, bend = 22.dp).padding(6.dp)) {
            GlassTravel(current, { spots[current] }, 52.dp, pill = c.accent) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    for ((i, item) in items.withIndex()) {
                        val (t, icon, label) = item
                        val isMore = i == items.lastIndex
                        val on = i == current
                        val saying = on && say != null && say == tab
                        val weight by animateFloatAsState(if (saying) 2.4f else 1f, spring(dampingRatio = .8f, stiffness = 300f), label = "w")
                        val fg by animateColorAsState(if (on) c.onAccent else c.ink.copy(alpha = .78f), label = "fg")
                        val press = remember { MutableInteractionSource() }
                        Row(
                            Modifier.weight(weight).height(52.dp).onPlaced { spots[i] = TabSpot(it.positionInParent().x.toInt(), it.size.width) }.swell(press, .08f)
                                .clickable(role = Role.Tab, interactionSource = press, indication = null) { if (isMore) onMore() else onGo(t!!) }
                                .semantics(mergeDescendants = true) { contentDescription = label; selected = on },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
                            AnimatedVisibility(saying, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                                val fsz = with(LocalDensity.current) { 14.dp.toSp() }
                                Text(label, color = fg, fontSize = fsz, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
