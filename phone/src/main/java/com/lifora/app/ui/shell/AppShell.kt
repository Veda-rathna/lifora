package com.lifora.app.ui.shell

import com.lifora.app.ui.money.moneyIcon
import com.lifora.app.ui.money.MONEY_VIEWS
import com.lifora.app.ui.money.MONEY_BAR
import com.lifora.app.domain.Edition
import com.lifora.app.ui.components.move
import com.lifora.app.ui.components.pageExit
import com.lifora.app.ui.components.pageEnter
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import com.lifora.app.ui.components.glassPill
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.lifora.app.ui.components.GlassAsk
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.NotUsed
import com.lifora.app.ui.components.NotUsedPage
import com.lifora.app.ui.components.Tile
import com.lifora.app.ui.components.TileSheet
import com.lifora.app.ui.components.LocalBottomBar
import com.lifora.app.ui.components.LocalTopRoom
import com.lifora.app.ui.components.LocalGlassBackdrop
import com.lifora.app.ui.components.LocalOwnLight
import com.lifora.app.ui.components.FADE
import com.lifora.app.ui.components.ambient
import com.lifora.app.ui.components.liquidGlass
import com.lifora.app.ui.components.swell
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
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import com.lifora.app.domain.Offline
import com.lifora.app.ui.components.LocalMessages
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.savedstate.read
import com.lifora.app.platform.platformContext
import com.lifora.app.platform.screen
import com.lifora.app.data.Session
import com.lifora.app.model.User
import com.lifora.app.domain.Use
import com.lifora.app.domain.Uses
import com.lifora.app.data.StateStore
import com.lifora.app.ui.screens.ScreenRegistry
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.glass
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import com.lifora.app.ui.theme.Corners

/**
 * The signed-in app: bottom bar on phones (Home, Calendar, Tasks, Money, More), a side rail on wider
 * screens and phones turned sideways. More opens the [Place]s.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell(session: Session, user: User, store: StateStore, startRoute: String = Tab.START.route) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = platformContext
    val app = remember(user.id) { AppController(session, user, store, nav, snackbar, scope, context.applicationContext) }
    androidx.compose.runtime.SideEffect { if (app.user != user) app.user = user }
    val entry by nav.currentBackStackEntryAsState()
    val tab = Tab.of(entry?.destination?.route) ?: Tab.START
    androidx.compose.runtime.SideEffect { app.tab = tab }
    val config = screen()
    val wide = config.screenWidthDp >= 600
    val short = config.screenHeightDp < 500
    val spot = remember(app) { FocusSpot(app) }
    val topRoom by animateDpAsState(if (spot.docked) ISLAND else 0.dp, move(tween(220)), label = "room for the timer")
    var moreOpen by remember { mutableStateOf(false) }

    LeaveOnBack(app, atStart = tab == Tab.START && nav.previousBackStackEntry == null)

    androidx.compose.runtime.CompositionLocalProvider(LocalApp provides app, LocalMessages provides { SnackbarHost(snackbar) { d -> CompositionLocalProvider(LocalGlassBackdrop provides null) { MessagePill(d) } } }) {
        // the page fills the whole screen and the glass bar floats over it, bending the rows that pass underneath
        val bg = Lc.bg
        val page = rememberLayerBackdrop(onDraw = remember(bg) { { drawRect(bg); drawContent() } })
        val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val showBar = !wide && !typing
        Box(Modifier.fillMaxSize().noticesTouch(app.calm).then(if (wide) Modifier.ambient(Lc) else Modifier.background(Lc.bg))) {
            Box(Modifier.fillMaxSize().underCalm(app.calm)) {
            // Some phones give the focus to the first thing that takes it when a page opens or a box closes. On Tasks that is the search box, and the
            // keyboard came up. This empty spot stands before it; with keys instead of a finger it is not there.
            val keys = LocalInputModeManager.current
            Spacer(Modifier.size(1.dp).clearAndSetSemantics { }.focusProperties { canFocus = keys.inputMode == InputMode.Touch }.focusable())
            Row(Modifier.fillMaxSize().then(if (wide) Modifier else Modifier.layerBackdrop(page))) {
                if (wide) SideRail(app, tab, short) { moreOpen = true }
                Box(Modifier.weight(1f)) {
                    CompositionLocalProvider(LocalBottomBar provides if (showBar) navInset + TAB_BAR else navInset, LocalOwnLight provides !wide, LocalTopRoom provides topRoom) {
                        NavHost(nav, startDestination = "$startRoute?focus={focus}", enterTransition = { pageEnter }, exitTransition = { pageExit }) {
                                for (t in Tab.entries) composable(
                                    route = "${t.route}?focus={focus}",
                                    arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null }),
                                ) { e ->
                                    // starts as the route's focus; AppController.go changes it while the tab stays open
                                    val sent by remember(e) { e.savedStateHandle.getStateFlow<String?>("go", null) }.collectAsState()
                                    val at = FocusSent.of(sent, e.arguments?.read { getStringOrNull("focus") })
                                    CompositionLocalProvider(LocalFocusNo provides at.no) { ScreenRegistry.Screen(t, at.focus) }
                                }
                            }
                    }
                }
            }
            val clear = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal).asPaddingValues()
            val dir = androidx.compose.ui.platform.LocalLayoutDirection.current
            CompositionLocalProvider(LocalGlassBackdrop provides if (wide) null else page) {
                FocusFloat(app, spot, androidx.compose.foundation.layout.PaddingValues(clear.calculateLeftPadding(dir) + 14.dp, clear.calculateTopPadding() + 2.dp, clear.calculateRightPadding(dir) + 14.dp, navInset + if (wide) 14.dp else TAB_BAR), message = snackbar.currentSnackbarData != null) {
                    if (LocalGlassBackdrop.current != null) Modifier.liquidGlass(Corners.Window, blur = 14.dp, tint = Lc.glassMessage) else Modifier.glass(Lc, Corners.Window, Lc.glassBar)
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val pending by app.store.pending.collectAsState()
                val note = syncNote(app)
                // one note at a time: a message with Undo goes first
                AnimatedContent(if (snackbar.currentSnackbarData != null) Offline.Bar.NONE else note, transitionSpec = { fadeIn() togetherWith fadeOut() }, contentAlignment = Alignment.BottomCenter, label = "sync") { n ->
                    CompositionLocalProvider(LocalGlassBackdrop provides if (wide) null else page) { SyncPill(n, pending) }
                }
                SnackbarHost(snackbar) { d -> CompositionLocalProvider(LocalGlassBackdrop provides if (wide) null else page) { MessagePill(d) } }
                if (showBar) CompositionLocalProvider(LocalGlassBackdrop provides page) { TabPill(app, tab) { moreOpen = true } }
                else Spacer(Modifier.navigationBarsPadding().height(8.dp))
            }
            }
            FocusCalm(app)
        }

        if (moreOpen) {
            fun open(p: Place) { moreOpen = false; app.open(p) }
            // the app Money has its pages in the bar and here, in place of those of Lifora
            fun open(view: String) { moreOpen = false; app.go(Tab.MONEY, view) }
            val s = app.state.settings
            val tiles = if (Edition.money) MONEY_VIEWS.filter { (id, _) -> id !in MONEY_BAR && Uses.money(id)?.let { Uses.used(s, it) } != false }.map { (id, name) -> Tile(name, moneyIcon(id)) { open(id) } }
                else Place.used(s).map { p -> Tile(p.label, p.icon) { open(p) } }
            TileSheet("more", "More", tiles, { moreOpen = false }) {
                val saved = saveState(app)
                ListRow(Place.SETTINGS.label, meta = saved.text, metaColor = if (saved.trouble) Lc.warn else androidx.compose.ui.graphics.Color.Unspecified, onClick = { open(Place.SETTINGS) }, leading = { Icon(Place.SETTINGS.icon, null, Modifier.size(24.dp), tint = Lc.ink) })
                if (Edition.money) NotUsed(Uses.unused(s, inMoney = true).map { u -> NotUsedPage(u.label, u.about, moneyIcon(u.id)) { open(u.id) } })
                else NotUsed(Place.unused(app.state.settings).map { p -> NotUsedPage(p.label, p.use!!.about, p.icon) { open(p) } } +
                    (if (Uses.used(app.state.settings, Use.MONEY)) emptyList() else listOf(NotUsedPage(Use.MONEY.label, Use.MONEY.about, Tab.MONEY.icon) { moreOpen = false; app.go(Tab.MONEY) })))
            }
        }

        ScreenRegistry.GlobalSheets()
        ShellHooks()
        ShareChoices(app)
        com.lifora.app.notify.NotifyHooks(app)

        app.asking?.let { q ->
            GlassAsk(q.title, q.body, q.ok, q.cancel, q.danger, onOk = { q.answer.complete(true) }, onCancel = { q.answer.complete(false) })
        }
    }
}

/** Height of the floating tab bar with the gaps around it. */
private val TAB_BAR = 82.dp

/** One place in the bar. */
private class BarItem(val label: String, val icon: ImageVector, val on: Boolean, val open: () -> Unit)

/** What the bar has, with More at the end: in Lifora its main tabs, in the app Money the pages people open most. */
@Composable
private fun barItems(app: AppController, tab: Tab, onMore: () -> Unit): List<BarItem> {
    val s = appState().settings
    val main = if (Edition.money) MONEY_VIEWS.filter { (id, _) -> id in MONEY_BAR && Uses.money(id)?.let { Uses.used(s, it) } != false }.map { (id, name) -> BarItem(name, moneyIcon(id), tab == Tab.MONEY && app.moneyView == id) { app.go(Tab.MONEY, id) } }
        else Tab.main(s).map { t -> BarItem(t.label, t.icon, tab == t) { app.go(t) } }
    return main + BarItem("More", Icons.Outlined.Menu, tab in Tab.MORE || tab == Tab.MONEY && main.none { it.on }, onMore)
}

/** Tablets and phones turned sideways: a floating glass column of tabs. The same five as on phones; a short screen shows icons only. */
@Composable
private fun SideRail(app: AppController, tab: Tab, short: Boolean, onMore: () -> Unit) {
        Box(Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)).padding(start = 12.dp, top = 8.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.glass(Lc, RoundedCornerShape(34.dp), Lc.glassBar).padding(6.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (b in barItems(app, tab, onMore)) RailItem(b.icon, b.label, b.on, !short, b.open)
        }
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, on: Boolean, showLabel: Boolean, onClick: () -> Unit) {
    val c = Lc
    val fg = if (on) c.ink else c.muted
    Column(
        Modifier.width(if (showLabel) 84.dp else 56.dp).heightIn(min = if (showLabel) 64.dp else 52.dp).clip(Corners.Pill).then(if (on) Modifier.glass(c, Corners.Pill, c.pill) else Modifier)
            .clickable(role = Role.Tab, onClick = onClick).semantics(mergeDescendants = true) { selected = on; contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = fg)
        if (showLabel) NavLabel(label, fg)
    }
}

/** Tab label: follows the phone's text size up to 1.15x, so "Calendar" still fits under its icon with large text. */
@Composable
private fun NavLabel(text: String, color: androidx.compose.ui.graphics.Color, base: Float = 12f) {
    val scale = LocalDensity.current.fontScale
    val size = base * minOf(scale, 1.15f) / scale
    val sp = androidx.compose.ui.unit.TextUnitType.Sp
    Text(text, color = color, maxLines = 1, softWrap = false, fontSize = androidx.compose.ui.unit.TextUnit(size, sp), lineHeight = androidx.compose.ui.unit.TextUnit(size * 1.3f, sp))
}

/** The phone tab bar: a floating pill of clear glass over the page, each icon with its name under it. A glass pill glides to the open tab. */
@Composable
private fun TabPill(app: AppController, tab: Tab, onMore: () -> Unit) {
    val c = Lc
    val items = barItems(app, tab, onMore)
    val current = items.indexOfFirst { it.on }
    val pos = animateFloatAsState(current.toFloat(), move(spring(dampingRatio = .9f, stiffness = 380f)), label = "pos")
    fun near(i: Int) = (1f - kotlin.math.abs(i - pos.value)).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = 400.dp).fillMaxWidth().liquidGlass(CircleShape, bend = 12.dp).padding(6.dp).drawBehind {
            val w = size.width / items.size
            glassPill(c, w * pos.value.coerceIn(0f, items.size - 1f), w, size.height)
        }) {
            for ((i, item) in items.withIndex()) {
                val press = remember(i) { MutableInteractionSource() }
                Column(
                    Modifier.weight(1f).height(52.dp).clickable(role = Role.Tab, interactionSource = press, indication = null) { item.open() }
                        .semantics(mergeDescendants = true) { contentDescription = item.label; selected = i == current }
                        .graphicsLayer { compositingStrategy = FADE; alpha = .72f + .28f * near(i) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                ) {
                    Icon(item.icon, null, tint = c.ink, modifier = Modifier.size(22.dp).swell(press, .1f))
                    Box(Modifier.clearAndSetSemantics {}) { NavLabel(item.label, c.ink, 11f) }
                }
            }
        }
    }
}
