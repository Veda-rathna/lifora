package com.lifora.app.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuOpen
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.savedstate.read
import com.lifora.app.assist.Assistants
import com.lifora.app.data.Session
import com.lifora.app.data.StateStore
import com.lifora.app.domain.Offline
import com.lifora.app.model.User
import com.lifora.app.domain.Use
import com.lifora.app.domain.Uses
import com.lifora.app.platform.BackHandler
import com.lifora.app.platform.LocalBack
import com.lifora.app.platform.LocalFrame
import com.lifora.app.platform.LocalScreen
import com.lifora.app.platform.Screen
import com.lifora.app.platform.ScrollBar
import com.lifora.app.platform.WindowFrame
import com.lifora.app.platform.Zoom
import com.lifora.app.platform.platformContext
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.runtime.saveable.rememberSaveable
import com.lifora.app.ui.components.NOT_USED
import com.lifora.app.ui.components.GlassAsk
import com.lifora.app.ui.components.LocalBottomBar
import com.lifora.app.ui.components.LocalMessages
import com.lifora.app.ui.components.LocalOwnLight
import com.lifora.app.ui.components.ambient
import com.lifora.app.ui.components.move
import com.lifora.app.ui.components.pageEnter
import com.lifora.app.ui.components.pageExit
import com.lifora.app.ui.screens.ScreenRegistry
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaLogo

/** Below this window width the open menu lies over the page instead of beside it. */
private const val SMALL_WINDOW = 980
private val SIDE = 236.dp
private val SIDE_SMALL = 64.dp
private val ICON = 19.dp
private const val MENU_MS = 220
/** How much further Lifora's sign reaches than the other icons, on each side. */
private val LOGO_MORE = 1.5.dp

/** What the window needs from the running app: its shortcuts and closing. */
class ShellHandle {
    var app: AppController? by androidx.compose.runtime.mutableStateOf(null)
    /** [app] for what a person asks of it from outside its pages (keys, menus, the tray): nothing happens while it is locked. */
    val open: AppController? get() = app.takeIf { !AppLock.locked }
}

/** The menu at the left. Closed, it opens over the page while the mouse is on it. In a wide window the person's choice is kept; in a small one it opens over the page and closes again after a click. */
object SideMenu {
    private const val KEY = "desktop.menu"
    var open by mutableStateOf(false)
        private set
    var over by mutableStateOf(false)
    internal var small by mutableStateOf(false)
    /** The person's own choice, by a click or Ctrl+B. */
    val shown: Boolean get() = if (small) over else open
    /** The mouse is on the bar. */
    private var mouse by mutableStateOf(false)
    /** Closed by hand while the mouse is on it: it stays closed until the mouse has been away. */
    internal var rests by mutableStateOf(false)
        private set
    /** Open over the page only as long as the mouse is on it. */
    val peeks: Boolean get() = mouse && !rests && !shown

    internal fun mouse(on: Boolean) { mouse = on; if (!on) rests = false }

    fun load(prefs: UiPrefs) { open = prefs.get(KEY) == "open"; over = false; mouse = false; rests = false }
    /** On a new installation, so the names of the pages are seen before their signs are known. */
    fun startOpen(prefs: UiPrefs) = prefs.set(KEY, "open")
    fun toggle(prefs: UiPrefs) { if (small) over = !over else { open = !open; prefs.set(KEY, if (open) "open" else null) }; rests = mouse && !shown }
}

/**
 * Lifora's window on a computer: a side bar with every page in reach of one click, and the open page beside it. The phone's shell (bottom bar, More) is
 * in app/. Both draw the same pages.
 */
@Composable
fun AppShell(session: Session, user: User, store: StateStore, handle: ShellHandle = remember { ShellHandle() }, startRoute: String = Tab.HOME.route) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = platformContext
    val app = remember(user.id) { AppController(session, user, store, nav, snackbar, scope, context).also { SideMenu.load(it.prefs) } }
    SideEffect { if (app.user != user) app.user = user }
    DisposableEffect(app) { handle.app = app; Assistants.attach(app, context.filesDir); onDispose { Assistants.detach(app); if (handle.app === app) handle.app = null } }
    val entry by nav.currentBackStackEntryAsState()
    val tab = Tab.of(entry?.destination?.route) ?: Tab.HOME
    SideEffect { app.tab = tab }

    CompositionLocalProvider(LocalApp provides app, LocalMessages provides { SnackbarHost(snackbar) { d -> MessagePill(d) } }) {
        BoxWithConstraints(Modifier.fillMaxSize().noticesTouch(app.calm).ambient(Lc)) {
            val small = maxWidth < SMALL_WINDOW.dp
            // on a Mac the three round buttons of the window stand over the side bar
            val mac = LocalFrame.current.kind == WindowFrame.Kind.MAC
            val top = LocalFrame.current.room
            val rail = if (mac) maxOf(SIDE_SMALL, 74.dp / Zoom.percent * 100) else SIDE_SMALL
            SideEffect { if (SideMenu.small != small) { SideMenu.small = small; SideMenu.over = false } }
            LaunchedEffect(tab, app.showing) { SideMenu.over = false }
            // how much of the page's width the menu has, and how far it is open: under the mouse it opens over the page, which stays where it is
            val kept by animateFloatAsState(if (!small && SideMenu.open) 1f else 0f, tween(MENU_MS), label = "room for the menu")
            // the short wait: a mouse that only passes does not open it, and one that slips off for a moment does not close it
            val wait = if (SideMenu.shown || SideMenu.rests) 0 else if (SideMenu.peeks) 90 else 160
            val t by animateFloatAsState(if (SideMenu.shown || SideMenu.peeks) 1f else 0f, move(tween(MENU_MS, wait)), label = "menu")
            val window = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
            // what the page has once the menu stands still
            val side = if (!small && SideMenu.open) SIDE else rail
            val screen = Screen((maxWidth - side).value.toInt(), (maxHeight - top).value.toInt(), androidx.compose.ui.platform.LocalDensity.current.fontScale)
            CompositionLocalProvider(LocalScreen provides screen, LocalOwnLight provides false, LocalBottomBar provides 24.dp) {
                Row(Modifier.fillMaxSize().underCalm(app.calm)) {
                    Spacer(Modifier.width(lerp(rail, SIDE, kept)))
                    Box(Modifier.weight(1f).fillMaxHeight().padding(top = top)) {
                        NavHost(nav, startDestination = "$startRoute?focus={focus}", enterTransition = { pageEnter }, exitTransition = { pageExit }) {
                            for (t in Tab.entries) composable("${t.route}?focus={focus}", listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { e ->
                                // starts as the route's focus; AppController.go changes it while the page stays open
                                val sent by remember(e) { e.savedStateHandle.getStateFlow<String?>("go", null) }.collectAsState()
                                val at = FocusSent.of(sent, e.arguments?.read { getStringOrNull("focus") })
                                CompositionLocalProvider(LocalFocusNo provides at.no) { ScreenRegistry.Screen(t, at.focus) }
                            }
                        }
                        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            val pending by app.store.pending.collectAsState()
                            val message = snackbar.currentSnackbarData != null
                            val note = syncNote(app, message)
                            // saving and saved stand above the message about the edit; "Offline" waits until the message is gone
                            AnimatedContent(if (message && note == Offline.Bar.OFFLINE) Offline.Bar.NONE else note, transitionSpec = { fadeIn() togetherWith fadeOut() }, contentAlignment = Alignment.BottomCenter, label = "sync") {
                                Box(Modifier.padding(bottom = if (message && it != Offline.Bar.NONE) 8.dp else 0.dp)) { SyncPill(it, pending) }
                            }
                            SnackbarHost(snackbar) { d -> MessagePill(d) }
                        }
                    }
                }
                val behind by animateFloatAsState(if (small && SideMenu.over) .6f else 0f, tween(MENU_MS), label = "page behind the menu")
                if (small && behind > 0f) Box(Modifier.fillMaxSize().background(Lc.bg.copy(alpha = behind)).pointerInput(Unit) { detectTapGestures { SideMenu.over = false } })
                BackHandler(small && SideMenu.over) { SideMenu.over = false }
                SideBar(app, tab, t, rail, if (t > kept) window else null, Modifier.underCalm(app.calm).width(lerp(rail, SIDE, maxOf(t, kept))))
                // a box of its own: without it Compose put the timer, when it came, into the side bar beside it (FocusCalmTest)
                Box(Modifier.fillMaxSize()) { FocusCalm(app) }
                ScreenRegistry.GlobalSheets()
                ShellHooks()
                ShareChoices(app)
                com.lifora.app.notify.NotifyHooks(app)
                app.asking?.let { q -> GlassAsk(q.title, q.body, q.ok, q.cancel, q.danger, onOk = { q.answer.complete(true) }, onCancel = { q.answer.complete(false) }) }
            }
        }
    }
}

/**
 * Everything one click away: add and search on top, the pages, and at the bottom where the data is, notifications and settings. Closed it shows icons
 * only; [t] goes from 0 (closed) to 1 (open). The icons stay where they are on the way, the names come in beside them. [over]: it lies over the page of this window.
 */
@Composable
private fun SideBar(app: AppController, tab: Tab, t: Float, rail: Dp, over: Size?, modifier: Modifier) {
    val c = Lc
    val state = appState()
    val frame = LocalFrame.current
    val unread = state.notifications.count { !it.read && (it.snoozedUntil == null || it.snoozedUntil <= com.lifora.app.domain.Dates.today()) }
    // the top strip of the window moves it and takes every click there, so the menu button stands below it, on the line of the page's title
    val top = when (frame.kind) { WindowFrame.Kind.SYSTEM -> 14.dp; WindowFrame.Kind.MAC -> frame.room + 6.dp; else -> frame.room + 2.dp }
    val side = lerp(10.dp, 12.dp, t)
    // in the middle of the closed bar, which has a line at its right edge
    val start = lerp((rail - 1.dp - 20.dp - ICON) / 2, 10.dp, t)
    fun pick(f: () -> Unit) { SideMenu.over = false; f() }
    val mouse = remember { MutableInteractionSource() }
    val on by mouse.collectIsHoveredAsState()
    LaunchedEffect(on) { SideMenu.mouse(on) }
    DisposableEffect(Unit) { onDispose { SideMenu.mouse(false) } }
    // over the page it must not let the page shine through; it shows the light of the window that stands there without it
    Row(modifier.fillMaxHeight().hoverable(mouse).clipToBounds().then(if (over != null) Modifier.ambient(c, over).pointerInput(Unit) { detectTapGestures { } } else Modifier).background(c.side)) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = side).padding(top = top, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            MenuButton(t, start) { SideMenu.toggle(app.prefs) }
            Spacer(Modifier.height(10.dp))
            SideItem(Icons.Outlined.Add, "Add", t, start, keys = keyText("Ctrl+N"), filled = true) { pick { app.add = AddKind.MENU } }
            SideItem(Icons.Outlined.Search, "Search", t, start, keys = keyText("Ctrl+K")) { pick { app.modal = ShellModal.Search } }
            Spacer(Modifier.height(10.dp))
            val pages = rememberScrollState()
            Box(Modifier.weight(1f)) { Box(Modifier.matchParentSize().offset(x = 10.dp)) { ScrollBar(pages) }; Column(Modifier.fillMaxSize().verticalScroll(pages), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (x in Tab.main(state.settings)) SideItem(x.icon, x.label, t, start, on = tab == x) { pick { app.go(x) } }
                Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp).height(1.dp).background(c.line))
                for (p in Place.used(state.settings)) SideItem(p.icon, p.label, t, start, on = tab == p.tab && app.showing == p) { pick { app.open(p) } }
                val rest = Place.unused(state.settings)
                val money = Uses.used(state.settings, Use.MONEY)
                var more by rememberSaveable { mutableStateOf(false) }
                if (rest.isNotEmpty() || !money) SideItem(if (more) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, NOT_USED, t, start, quiet = true) { more = !more }
                if (more && !money) SideItem(Tab.MONEY.icon, Tab.MONEY.label, t, start, quiet = true) { pick { app.go(Tab.MONEY) } }
                if (more) for (p in rest) SideItem(p.icon, p.label, t, start, on = tab == p.tab && app.showing == p, quiet = true) { pick { app.open(p) } }
            } }
            DriveLine(app, t, start) { pick { app.open(Place.SETTINGS) } }
            SideItem(Icons.Outlined.Notifications, "Notifications", t, start, on = tab == Tab.NOTIFICATIONS, count = unread) { pick { app.go(Tab.NOTIFICATIONS) } }
            SideItem(Icons.Outlined.Settings, "Settings", t, start, on = tab == Tab.SETTINGS) { pick { app.open(Place.SETTINGS) } }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.line))
    }
}

/** Lifora's own sign opens and closes the menu. Under the mouse, and when reached with the keyboard, it turns into the usual three lines, so it is clear what a click does. */
@Composable
private fun MenuButton(t: Float, start: Dp, onClick: () -> Unit) {
    val c = Lc
    val mouse = remember { MutableInteractionSource() }
    val over by mouse.collectIsHoveredAsState()
    val focused by mouse.collectIsFocusedAsState()
    val name = if (SideMenu.shown) "Close the menu" else "Open the menu"
    Tip("$name  ${keyText("Ctrl+B")}", t == 0f) {
        Row(
            Modifier.fillMaxWidth().height(36.dp).clip(Corners.Pill).clickable(mouse, LocalIndication.current, role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = name }
                .padding(start = start - LOGO_MORE, end = 10.dp * t),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Crossfade((over || focused) && !SideMenu.shown, animationSpec = tween(140), label = "menu sign") { lines -> Icon(if (lines) Icons.Outlined.Menu else LiforaLogo, null, Modifier.size(ICON + LOGO_MORE * 2), tint = c.ink) }
            if (t > 0f) {
                Text("Lifora", Modifier.weight(1f).padding(start = 10.dp).alpha(t), style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
                Icon(Icons.AutoMirrored.Outlined.MenuOpen, null, Modifier.size(18.dp).alpha(t), tint = c.muted)
            }
        }
    }
}

/** Where the data is and whether it is safe there; a click opens Settings. */
@Composable
private fun DriveLine(app: AppController, t: Float, start: Dp, onClick: () -> Unit) {
    val s = saveState(app)
    SideItem(s.icon, s.text, t, start, quiet = true, tint = if (s.trouble) Lc.warn else Lc.muted, onClick = onClick)
}

@Composable
private fun SideItem(icon: ImageVector, label: String, t: Float, start: Dp, on: Boolean = false, keys: String? = null, count: Int = 0, filled: Boolean = false, quiet: Boolean = false, tint: Color? = null, onClick: () -> Unit) {
    val c = Lc
    val shape = Corners.Pill
    val fg = tint ?: if (on || filled) c.ink else c.muted
    Tip(label + (keys?.let { "  $it" } ?: ""), t == 0f) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 36.dp).clip(shape)
                .then(if (on) Modifier.background(c.pill) else if (filled) Modifier.background(c.glass).border(1.dp, c.line2, shape) else Modifier)
                .clickable(role = Role.Tab, onClick = onClick).semantics(mergeDescendants = true) { selected = on; contentDescription = if (count > 0) "$label, $count unread" else label }
                .padding(start = start, end = 10.dp * t),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box { Icon(icon, null, Modifier.size(ICON), tint = fg); if (t < 1f && count > 0) Box(Modifier.align(Alignment.TopEnd).alpha(1 - t).size(7.dp).background(c.ink, Corners.Pill)) }
            if (t > 0f) Row(Modifier.weight(1f).padding(start = 11.dp).alpha(t), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Text(label, Modifier.weight(1f), style = if (quiet) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, softWrap = false, overflow = if (t < 1f) TextOverflow.Clip else TextOverflow.Ellipsis)
                if (keys != null) Text(keys, style = MaterialTheme.typography.labelSmall, color = c.quiet, maxLines = 1, softWrap = false)
                if (count > 0) Text(if (count > 99) "99+" else "$count", Modifier.background(c.pill, Corners.Pill).padding(horizontal = 7.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall, color = c.ink)
            }
        }
    }
}

/** The name of an icon while the mouse rests on it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tip(text: String, on: Boolean = true, content: @Composable () -> Unit) {
    // the same thing with and without its name, so it keeps the mouse and the keyboard when this changes
    val now by rememberUpdatedState(content)
    val body = remember { movableContentOf { now() } }
    if (!on) return body()
    TooltipArea(
        tooltip = { Text(text, Modifier.background(Lc.panel3, Corners.Pill).border(1.dp, Lc.line2, Corners.Pill).padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = Lc.ink) },
        delayMillis = 400, tooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(12.dp, 12.dp)), content = body,
    )
}
