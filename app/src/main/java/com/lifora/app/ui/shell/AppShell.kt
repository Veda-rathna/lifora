package com.lifora.app.ui.shell

import androidx.compose.runtime.mutableIntStateOf
import com.lifora.app.ui.components.pageExit
import com.lifora.app.ui.components.pageEnter
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Layout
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
import androidx.compose.material3.SnackbarData
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.lifora.app.ui.components.GlassAsk
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.Tile
import com.lifora.app.ui.components.TileSheet
import com.lifora.app.ui.components.LocalBottomBar
import com.lifora.app.ui.components.LocalGlassBackdrop
import com.lifora.app.ui.components.LocalOwnLight
import com.lifora.app.ui.components.ambient
import com.lifora.app.ui.components.liquidGlass
import com.lifora.app.ui.components.swell
import com.lifora.app.ui.theme.LiforaColors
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import com.lifora.app.domain.Offline
import com.lifora.app.ui.components.LocalMessages
import androidx.compose.runtime.collectAsState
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
 * screens and phones turned sideways. More opens the [Place]s. Android's back button walks the screen history; on Home it asks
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
    androidx.compose.runtime.SideEffect { if (app.user != user) app.user = user }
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

    androidx.compose.runtime.CompositionLocalProvider(LocalApp provides app, LocalMessages provides { SnackbarHost(snackbar) { d -> CompositionLocalProvider(LocalGlassBackdrop provides null) { MessagePill(d) } } }) {
        // the page fills the whole screen and the glass bar floats over it, bending the rows that pass underneath
        val page = rememberLayerBackdrop(onDraw = remember { { drawRect(LiforaColors().bg); drawContent() } })
        val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val showBar = !wide && !typing
        Box(Modifier.fillMaxSize().then(if (wide) Modifier.ambient(Lc) else Modifier.background(Lc.bg))) {
            Row(Modifier.fillMaxSize().then(if (wide) Modifier else Modifier.layerBackdrop(page))) {
                if (wide) SideRail(tab, short, onGo = { app.go(it) }, onMore = { moreOpen = true })
                Box(Modifier.weight(1f)) {
                    CompositionLocalProvider(LocalBottomBar provides if (showBar) navInset + TAB_BAR else navInset, LocalOwnLight provides !wide) {
                        NavHost(nav, startDestination = "$startRoute?focus={focus}", enterTransition = { pageEnter }, exitTransition = { pageExit }) {
                                for (t in Tab.entries) composable(
                                    route = "${t.route}?focus={focus}",
                                    arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null }),
                                ) { e ->
                                    // starts as the route's focus; AppController.go changes it while the tab stays open
                                    val sent by remember(e) { e.savedStateHandle.getStateFlow<String?>("go", null) }.collectAsState()
                                    val at = FocusSent.of(sent, e.arguments?.getString("focus"))
                                    CompositionLocalProvider(LocalFocusNo provides at.no) { ScreenRegistry.Screen(t, at.focus) }
                                }
                            }
                    }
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
                if (showBar) CompositionLocalProvider(LocalGlassBackdrop provides page) { TabPill(tab, onGo = { app.go(it) }, onMore = { moreOpen = true }) }
                else Spacer(Modifier.navigationBarsPadding().height(8.dp))
            }
        }

        if (moreOpen) {
            fun open(p: Place) { moreOpen = false; app.open(p) }
            TileSheet("More", Place.TILES.map { p -> Tile(p.label, p.icon) { open(p) } }, { moreOpen = false }) {
                ListRow(Place.SETTINGS.label, onClick = { open(Place.SETTINGS) }, leading = { Icon(Place.SETTINGS.icon, null, Modifier.size(24.dp), tint = Lc.ink) })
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

/** A short message, with Undo when there is one: one pill of the same glass, width and side gaps as the tab bar under it. */
@Composable
internal fun MessagePill(d: SnackbarData) {
    val action = d.visuals.actionLabel
    MessageGlass(end = if (action != null) 6.dp else 22.dp) {
        Text(d.visuals.message, Modifier.weight(1f).padding(vertical = 12.dp), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = Lc.ink)
        if (action != null) Box(
            Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button) { d.performAction() }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center,
        ) { Text(action, style = androidx.compose.material3.MaterialTheme.typography.labelLarge, color = Lc.ink, maxLines = 1) }
    }
}

/** The glass pill of every message at the bottom. [wrap]: only as wide as its text. */
@Composable
internal fun MessageGlass(wrap: Boolean = false, end: androidx.compose.ui.unit.Dp = 22.dp, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    // on tablets there is no page to blur, so the pill is solid and the rows under it never show through
    val look = if (LocalGlassBackdrop.current != null) Modifier.liquidGlass(MessageShape, blur = 14.dp, tint = Lc.glassMessage) else Modifier.glass(Lc, MessageShape, Lc.glassBar)
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 400.dp).then(if (wrap) Modifier else Modifier.fillMaxWidth()).then(look).heightIn(min = if (wrap) 44.dp else 52.dp).padding(start = if (wrap) 16.dp else 22.dp, end = end),
            verticalAlignment = Alignment.CenterVertically, content = content,
        )
    }
}
private val MessageShape = RoundedCornerShape(26.dp)

/** Height of the floating tab bar with the gaps around it. */
private val TAB_BAR = 82.dp

/** Tablets and phones turned sideways: a floating glass column of tabs. The same five as on phones; a short screen shows icons only. */
@Composable
private fun SideRail(tab: Tab, short: Boolean, onGo: (Tab) -> Unit, onMore: () -> Unit) {
        Box(Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)).padding(start = 12.dp, top = 8.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.glass(Lc, RoundedCornerShape(34.dp), Lc.glassBar).padding(6.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (t in Tab.PHONE_MAIN) RailItem(t.icon, t.label, tab == t, !short) { onGo(t) }
            RailItem(Icons.Outlined.Menu, "More", tab in Tab.MORE, !short, onMore)
        }
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, on: Boolean, showLabel: Boolean, onClick: () -> Unit) {
    val c = Lc
    val fg = if (on) c.ink else c.muted
    Column(
        Modifier.width(if (showLabel) 84.dp else 56.dp).heightIn(min = if (showLabel) 64.dp else 52.dp).clip(RoundedCornerShape(28.dp)).then(if (on) Modifier.glass(c, RoundedCornerShape(28.dp), c.pill) else Modifier)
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

/** How much wider than the others the open tab is while it shows its name. */
private const val OPEN_TAB = 1.4f

/** Left edges of [n] tabs over [width]; the tabs near [pos] are wider by [open]. The last value is the right end. */
internal fun tabEdges(n: Int, width: Float, pos: Float, open: Float): FloatArray {
    val w = FloatArray(n) { 1f + OPEN_TAB * open * (1f - kotlin.math.abs(it - pos)).coerceAtLeast(0f) }
    val unit = width / w.sum()
    val x = FloatArray(n + 1)
    for (i in 0 until n) x[i + 1] = x[i] + w[i] * unit
    return x
}

/**
 * The phone tab bar: a floating pill of clear glass over the page. A glass pill glides to the current tab and, right after a
 * tap (also on the tab that is open already), opens for a moment to show its name. Two numbers ([pos] of the pill, how far it is [open]) place everything in one
 * go, so the pill, the icons and the name can never run apart.
 */
@Composable
private fun TabPill(tab: Tab, onGo: (Tab) -> Unit, onMore: () -> Unit) {
    val c = Lc
    val inMore = tab in Tab.MORE
    val items = Tab.PHONE_MAIN.map { Triple(it, it.icon, it.label) } + Triple(null, Icons.Outlined.Menu, "More")
    val n = items.size
    val current = if (inMore) items.lastIndex else Tab.PHONE_MAIN.indexOf(tab)
    var saying by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf(true) }
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(tab, again) {
        if (first) { first = false; return@LaunchedEffect }
        saying = true; kotlinx.coroutines.delay(1700); saying = false
    }
    val pos = animateFloatAsState(current.toFloat(), spring(dampingRatio = .9f, stiffness = 380f), label = "pos")
    val open = animateFloatAsState(if (saying) 1f else 0f, spring(dampingRatio = 1f, stiffness = 300f), label = "open")
    fun near(i: Int) = (1f - kotlin.math.abs(i - pos.value)).coerceIn(0f, 1f)
    fun edges(width: Float) = tabEdges(n, width, pos.value.coerceIn(0f, n - 1f), open.value.coerceIn(0f, 1f))
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
        Layout(
            modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth().liquidGlass(CircleShape, bend = 12.dp).padding(6.dp).drawBehind {
                val x = edges(size.width)
                val p = pos.value.coerceIn(0f, n - 1f)
                val i = p.toInt().coerceAtMost(n - 2)
                val left = x[i] + (x[i + 1] - x[i]) * (p - i)
                val right = x[i + 1] + (x[i + 2] - x[i + 1]) * (p - i)
                glassPill(c, left, right - left, size.height)
            },
            content = {
                val textSize = with(LocalDensity.current) { 14.dp.toSp() }
                for ((i, item) in items.withIndex()) {
                    val (t, icon, label) = item
                    val press = remember(i) { MutableInteractionSource() }
                    Box(
                        Modifier.fillMaxSize().clickable(role = Role.Tab, interactionSource = press, indication = null) { if (t == null) onMore() else { if (t == tab) again++; onGo(t) } }
                            .semantics { contentDescription = label; selected = i == current },
                    )
                    Icon(icon, null, tint = c.ink, modifier = Modifier.size(22.dp).swell(press, .1f).graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = .66f + .34f * near(i) })
                    Text(
                        label, color = c.ink, fontSize = textSize, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1, softWrap = false,
                        modifier = Modifier.clearAndSetSemantics {}.graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; val o = (open.value * near(i)).coerceIn(0f, 1f); alpha = ((o - .6f) / .4f).coerceIn(0f, 1f) },
                    )
                }
            },
        ) { parts, cs ->
            val h = 52.dp.roundToPx()
            val x = edges(cs.maxWidth.toFloat())
            val loose = Constraints()
            val hit = List(n) { parts[it * 3].measure(Constraints.fixed((x[it + 1] - x[it]).toInt(), h)) }
            val icon = List(n) { parts[it * 3 + 1].measure(loose) }
            val name = List(n) { parts[it * 3 + 2].measure(loose) }
            layout(cs.maxWidth, h) {
                for (i in 0 until n) {
                    val o = (open.value * near(i)).coerceIn(0f, 1f)
                    val extra = o * (8.dp.toPx() + name[i].width)
                    val start = x[i] + (x[i + 1] - x[i] - icon[i].width - extra) / 2
                    hit[i].place(x[i].toInt(), 0)
                    icon[i].place(start.roundToInt(), (h - icon[i].height) / 2)
                    name[i].place((start + icon[i].width + 8.dp.toPx()).roundToInt(), (h - name[i].height) / 2)
                }
            }
        }
    }
}
