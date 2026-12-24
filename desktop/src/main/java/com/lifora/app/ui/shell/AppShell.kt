package com.lifora.app.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.savedstate.read
import com.lifora.app.data.Session
import com.lifora.app.data.StateStore
import com.lifora.app.data.SyncStatus
import com.lifora.app.domain.Offline
import com.lifora.app.model.User
import com.lifora.app.platform.LocalBack
import com.lifora.app.platform.LocalFrame
import com.lifora.app.platform.LocalScreen
import com.lifora.app.platform.ScrollBar
import com.lifora.app.platform.WindowFrame
import com.lifora.app.platform.Zoom
import com.lifora.app.platform.Screen
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.components.GlassAsk
import com.lifora.app.ui.components.LocalBottomBar
import com.lifora.app.ui.components.LocalMessages
import com.lifora.app.ui.components.LocalOwnLight
import com.lifora.app.ui.components.ambient
import com.lifora.app.ui.components.pageEnter
import com.lifora.app.ui.components.pageExit
import com.lifora.app.ui.screens.ScreenRegistry
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaLogo

/** Below this window width the side bar shows icons only. */
private const val SMALL_WINDOW = 980
private val SIDE = 236.dp
private val SIDE_SMALL = 64.dp

/** What the window needs from the running app: its shortcuts and closing. */
class ShellHandle { var app: AppController? by androidx.compose.runtime.mutableStateOf(null) }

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
    val app = remember(user.id) { AppController(session, user, store, nav, snackbar, scope, context) }
    SideEffect { if (app.user != user) app.user = user }
    DisposableEffect(app) { handle.app = app; onDispose { if (handle.app === app) handle.app = null } }
    val entry by nav.currentBackStackEntryAsState()
    val tab = Tab.of(entry?.destination?.route) ?: Tab.HOME
    SideEffect { app.tab = tab }

    CompositionLocalProvider(LocalApp provides app, LocalMessages provides { SnackbarHost(snackbar) { d -> MessagePill(d) } }) {
        BoxWithConstraints(Modifier.fillMaxSize().ambient(Lc)) {
            val small = maxWidth < SMALL_WINDOW.dp
            // on a Mac the three round buttons of the window stand over the side bar
            val mac = LocalFrame.current.kind == WindowFrame.Kind.MAC
            val top = LocalFrame.current.room
            val side = if (!small) SIDE else if (mac) maxOf(SIDE_SMALL, 74.dp / Zoom.percent * 100) else SIDE_SMALL
            val screen = Screen((maxWidth - side).value.toInt(), (maxHeight - top).value.toInt(), androidx.compose.ui.platform.LocalDensity.current.fontScale)
            CompositionLocalProvider(LocalScreen provides screen, LocalOwnLight provides false, LocalBottomBar provides 24.dp) {
                Row(Modifier.fillMaxSize()) {
                    SideBar(app, tab, small, Modifier.width(side))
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
                            val note = syncNote(app)
                            AnimatedContent(if (snackbar.currentSnackbarData != null) Offline.Bar.NONE else note, transitionSpec = { fadeIn() togetherWith fadeOut() }, contentAlignment = Alignment.BottomCenter, label = "sync") { SyncPill(it, pending) }
                            SnackbarHost(snackbar) { d -> MessagePill(d) }
                        }
                    }
                }
                ScreenRegistry.GlobalSheets()
                ShellHooks()
                com.lifora.app.notify.NotifyHooks(app)
                app.asking?.let { q -> GlassAsk(q.title, q.body, q.ok, q.cancel, q.danger, onOk = { q.answer.complete(true) }, onCancel = { q.answer.complete(false) }) }
            }
        }
    }
}

/** Everything one click away: add and search on top, the pages, and at the bottom notifications, settings and where the data is. */
@Composable
private fun SideBar(app: AppController, tab: Tab, small: Boolean, modifier: Modifier) {
    val c = Lc
    val state = appState()
    val unread = state.notifications.count { !it.read && (it.snoozedUntil == null || it.snoozedUntil <= com.lifora.app.domain.Dates.today()) }
    Row(modifier.fillMaxHeight().background(c.side)) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = if (small) 10.dp else 12.dp).padding(top = if (LocalFrame.current.kind == WindowFrame.Kind.MAC) LocalFrame.current.room + 6.dp else 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = if (small) 0.dp else 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (small) Arrangement.Center else Arrangement.spacedBy(10.dp)) {
                Icon(LiforaLogo, null, Modifier.size(22.dp), tint = c.ink)
                if (!small) Text("Lifora", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            SideItem(Icons.Outlined.Add, "Add", small, keys = keyText("Ctrl+N"), filled = true) { app.add = AddKind.MENU }
            SideItem(Icons.Outlined.Search, "Search", small, keys = keyText("Ctrl+K")) { app.modal = ShellModal.Search }
            Spacer(Modifier.height(10.dp))
            val pages = rememberScrollState()
            Box(Modifier.weight(1f)) { Box(Modifier.matchParentSize().offset(x = 10.dp)) { ScrollBar(pages) }; Column(Modifier.fillMaxSize().verticalScroll(pages), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (t in Tab.PHONE_MAIN) SideItem(t.icon, t.label, small, on = tab == t) { app.go(t) }
                Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp).height(1.dp).background(c.line))
                for (p in Place.TILES) SideItem(p.icon, p.label, small, on = tab == p.tab && app.showing == p) { app.open(p) }
            } }
            SideItem(Icons.Outlined.Notifications, "Notifications", small, on = tab == Tab.NOTIFICATIONS, count = unread) { app.go(Tab.NOTIFICATIONS) }
            SideItem(Icons.Outlined.Settings, "Settings", small, on = tab == Tab.SETTINGS) { app.open(Place.SETTINGS) }
            DriveLine(app, small)
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.line))
    }
}

/** Where the data is and whether it is safe there; a click opens Settings. */
@Composable
private fun ColumnScope.DriveLine(app: AppController, small: Boolean) {
    val status by app.store.status.collectAsState()
    val offline = isOffline(app)
    val (icon, text) = when {
        status == SyncStatus.PHONE -> Icons.Outlined.Computer to "On this computer"
        offline -> Icons.Outlined.CloudOff to "Offline"
        status == SyncStatus.SIGN_IN -> Icons.Outlined.WarningAmber to "Sign in again"
        status == SyncStatus.ERROR -> Icons.Outlined.WarningAmber to "Not saved to Drive"
        status == SyncStatus.SAVED -> Icons.Outlined.CloudDone to "Saved in Drive"
        else -> Icons.Outlined.CloudSync to "Saving to Drive"
    }
    SideItem(icon, text, small, quiet = true, tint = if (status == SyncStatus.SIGN_IN || status == SyncStatus.ERROR) Lc.warn else Lc.muted) { app.open(Place.SETTINGS) }
}

@Composable
private fun SideItem(icon: ImageVector, label: String, small: Boolean, on: Boolean = false, keys: String? = null, count: Int = 0, filled: Boolean = false, quiet: Boolean = false, tint: Color? = null, onClick: () -> Unit) {
    val c = Lc
    val shape = Corners.Pill
    val fg = tint ?: if (on || filled) c.ink else c.muted
    Tip(label + (keys?.let { "  $it" } ?: ""), small) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 36.dp).clip(shape)
                .then(if (on) Modifier.background(c.pill) else if (filled) Modifier.background(c.glass).border(1.dp, c.line2, shape) else Modifier)
                .clickable(role = Role.Tab, onClick = onClick).semantics(mergeDescendants = true) { selected = on; contentDescription = if (count > 0) "$label, $count unread" else label }
                .padding(horizontal = if (small) 0.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (small) Arrangement.Center else Arrangement.spacedBy(11.dp),
        ) {
            Box { Icon(icon, null, Modifier.size(19.dp), tint = fg); if (small && count > 0) Box(Modifier.align(Alignment.TopEnd).size(7.dp).background(c.ink, Corners.Pill)) }
            if (!small) {
                Text(label, Modifier.weight(1f), style = if (quiet) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (keys != null) Text(keys, style = MaterialTheme.typography.labelSmall, color = c.faint, maxLines = 1)
                if (count > 0) Text(if (count > 99) "99+" else "$count", Modifier.background(c.pill, Corners.Pill).padding(horizontal = 7.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall, color = c.ink)
            }
        }
    }
}

/** The name of an icon while the mouse rests on it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tip(text: String, on: Boolean = true, content: @Composable () -> Unit) {
    if (!on) return content()
    TooltipArea(
        tooltip = { Text(text, Modifier.background(Lc.panel3, Corners.Pill).border(1.dp, Lc.line2, Corners.Pill).padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = Lc.ink) },
        delayMillis = 400, tooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(12.dp, 12.dp)), content = content,
    )
}
