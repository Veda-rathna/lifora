package com.lifora.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import com.lifora.app.data.Session
import com.lifora.app.notify.SystemNotes
import com.lifora.app.platform.BackStack
import com.lifora.app.platform.IS_WINDOWS
import com.lifora.app.platform.LinuxFrame
import com.lifora.app.platform.LocalBack
import com.lifora.app.platform.LocalFrame
import com.lifora.app.platform.MouseMove
import com.lifora.app.platform.WindowFrame
import com.lifora.app.platform.WindowsFrame
import com.lifora.app.platform.Zoom
import com.lifora.app.platform.IS_MAC
import com.lifora.app.platform.LocalPlatform
import com.lifora.app.platform.LocalScreen
import com.lifora.app.platform.OneCopy
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.Screen
import com.lifora.app.platform.Startup
import com.lifora.app.platform.mainFrame
import com.lifora.app.platform.prefs
import com.lifora.app.ui.login.LoginScreen
import com.lifora.app.ui.settings.KEEP_RUNNING
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.ShellHandle
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.handleShortcut
import com.lifora.app.ui.theme.LiforaTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Dimension

/** Whether this desktop has a place for a tray icon (Windows does; some Linux desktops do not). */
val hasTray: Boolean by lazy { runCatching { isTraySupported }.getOrDefault(false) }

private var onShow: () -> Unit = {}
/** Brings the window to the front, also from the tray. */
fun showWindow() = onShow()

fun main(args: Array<String>) {
    val ctx = PlatformContext.ofSystem()
    // two copies writing the same data would undo each other: a second start only shows the window of the first
    val only = OneCopy.claim(ctx.filesDir) { java.awt.EventQueue.invokeLater { showWindow() } } ?: return
    if (!IS_WINDOWS && !IS_MAC) nameWindows()
    application(exitProcessOnExit = true) {
        val session = remember { Session(ctx) }
        val prefs = remember { UiPrefs(ctx).also { Zoom.load(it) } }
        val scope = rememberCoroutineScope()
        val handle = remember { ShellHandle() }
        val back = remember { BackStack() }
        val icon = painterResource("lifora.png")
        var visible by remember { mutableStateOf(!(Startup.QUIET in args && hasTray)) }
        val window = remember { WindowMemory.load(prefs) }

        fun quit(end: () -> Unit = ::exitApplication) {
            visible = false
            scope.launch {
                // what was just changed is safe on this computer already; give Drive a moment too
                withTimeoutOrNull(4_000) { runCatching { session.sync() } }
                WindowMemory.save(prefs, window); only.close(); end()
            }
        }
        fun close() {
            WindowMemory.save(prefs, window)
            if (!hasTray && !IS_MAC || prefs.get(KEEP_RUNNING) == "0" || session.auth.value !is Session.Auth.SignedIn) return quit()
            visible = false
            if (prefs.get(TOLD) == null) { prefs.set(TOLD, "1"); SystemNotes.show("Lifora is still running", "It stays here so your reminders come. Settings, General can change this.") }
        }

        if (IS_MAC) DisposableEffect(Unit) {
            MacApp.connect(onQuit = { end -> quit(end) }, onOpen = { showWindow() }, onSettings = { showWindow(); handle.app?.open(com.lifora.app.ui.shell.Place.SETTINGS) })
            onDispose { }
        }
        if (hasTray) LiforaTray(icon, onOpen = { showWindow() }, onAdd = { showWindow(); handle.app?.add = AddKind.MENU }, onQuit = { quit() })

        val frame = remember { WindowFrame(WindowFrame.ofSystem) }
        // when Windows does not let go of its title bar, the app starts below it
        var fused by remember { mutableStateOf(true) }
        Window(onCloseRequest = ::close, state = window, visible = visible, title = "Lifora", icon = icon, undecorated = frame.kind == WindowFrame.Kind.LINUX, onKeyEvent = { e -> handle.app?.let { handleShortcut(e, it, back) } == true }) {
            DisposableEffect(Unit) {
                mainFrame = this@Window.window
                this@Window.window.minimumSize = Dimension(720, 520)
                this@Window.window.background = java.awt.Color(0x15, 0x15, 0x17)
                val native = this@Window.window
                frame.onMinimise = { window.isMinimized = true }
                frame.onMaximise = { window.placement = if (window.placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized }
                frame.onClose = ::close
                frame.onMove = { frame.kind == WindowFrame.Kind.LINUX && LinuxFrame.move(native) || MouseMove.start(native) }
                if (frame.kind == WindowFrame.Kind.MAC) for (k in listOf("apple.awt.fullWindowContent", "apple.awt.transparentTitleBar")) native.rootPane.putClientProperty(k, true)
                if (frame.kind == WindowFrame.Kind.MAC) native.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                val windows = if (frame.kind == WindowFrame.Kind.WINDOWS) WindowsFrame.fuse(native, frame) else null
                if (frame.kind == WindowFrame.Kind.WINDOWS) fused = windows != null
                onShow = { visible = true; window.isMinimized = false; this@Window.window.toFront(); this@Window.window.requestFocus() }
                onDispose { mainFrame = null; onShow = {}; windows?.release() }
            }
            if (IS_MAC) MacMenu(handle, onClose = ::close)
            if (frame.kind != WindowFrame.Kind.WINDOWS) LaunchedEffect(window.placement) { frame.maximised = window.placement == WindowPlacement.Maximized }
            CompositionLocalProvider(LocalPlatform provides ctx, LocalBack provides back, LocalFrame provides if (fused) frame else remember { WindowFrame(WindowFrame.Kind.SYSTEM) }) { LiforaApp(session, handle) }
        }
    }
}

/** Linux finds a window's icon by the name of its menu entry (lifora-Lifora.desktop); Java would use the name of this class. */
private fun nameWindows() {
    runCatching { java.awt.Toolkit.getDefaultToolkit().let { t -> t.javaClass.getDeclaredField("awtAppClassName").apply { isAccessible = true }.set(t, "lifora-Lifora") } }
}

private const val TOLD = "desktop.toldAboutTray"

/** The content of the window: the first screen, or the app. */
@Composable
fun LiforaApp(session: Session, handle: ShellHandle = remember { ShellHandle() }) {
    val real = androidx.compose.ui.platform.LocalDensity.current
    // the window's buttons keep the size of the system; the app itself follows the person's choice
    val bar = Density(real.density * Zoom.system, real.fontScale)
    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides Density(bar.density * Zoom.percent / 100f, bar.fontScale)) { LiforaTheme {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalScreen provides Screen(maxWidth.value.toInt(), maxHeight.value.toInt(), androidx.compose.ui.platform.LocalDensity.current.fontScale)) {
                val auth by session.auth.collectAsState()
                when (val a = auth) {
                    is Session.Auth.SignedOut -> LoginScreen(session)
                    is Session.Auth.SignedIn -> androidx.compose.runtime.key(a.user.id) { AppShell(session, a.user, a.store, handle) }
                }
                CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides bar) { com.lifora.app.ui.shell.WindowBar(Modifier.align(Alignment.TopCenter)) }
            }
        }
    } }
}

@Composable
private fun androidx.compose.ui.window.ApplicationScope.LiforaTray(icon: Painter, onOpen: () -> Unit, onAdd: () -> Unit, onQuit: () -> Unit) {
    val tray = rememberTrayState()
    DisposableEffect(tray) {
        SystemNotes.fromTray = { title, body -> tray.sendNotification(Notification(title, body)) }
        onDispose { SystemNotes.fromTray = null }
    }
    // a click on a Windows notification counts as a click on the icon, so it opens the window too
    Tray(icon, tray, "Lifora", onAction = onOpen) {
        Item("Open Lifora", onClick = onOpen)
        Item("Add something", onClick = onAdd)
        Separator()
        Item("Quit", onClick = onQuit)
    }
}

/** Opens the window where and as large as it was. */
internal object WindowMemory {
    private const val KEY = "desktop.window"
    fun load(prefs: UiPrefs): WindowState {
        val n = prefs.get(KEY)?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 5 }
        val size = if (n == null) DpSize(1240.dp, 820.dp) else DpSize(n[2].dp.coerceAtLeast(720.dp), n[3].dp.coerceAtLeast(520.dp))
        // a screen that is not connected any more must not swallow the window
        val seen = n != null && runCatching { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { it.defaultConfiguration.bounds.contains(n[0].toInt() + 60, n[1].toInt() + 20) } }.getOrDefault(false)
        return WindowState(if (n != null && n[4] == 1f) WindowPlacement.Maximized else WindowPlacement.Floating, position = if (seen) WindowPosition(n!![0].dp, n[1].dp) else WindowPosition(Alignment.Center), size = size)
    }
    fun save(prefs: UiPrefs, w: WindowState) {
        val max = w.placement == WindowPlacement.Maximized
        // the size of a maximised window is the screen's: keep the one from before
        val old = prefs.get(KEY)?.split(',')?.takeIf { it.size == 5 }
        if (max && old != null) prefs.set(KEY, (old.take(4) + "1").joinToString(","))
        else if (w.position is WindowPosition.Absolute) prefs.set(KEY, listOf(w.position.x.value, w.position.y.value, w.size.width.value, w.size.height.value, if (max) 1f else 0f).joinToString(","))
    }
}
