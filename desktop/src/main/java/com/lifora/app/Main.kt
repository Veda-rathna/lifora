package com.lifora.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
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
import com.lifora.app.assist.Bridge
import com.lifora.app.data.Session
import com.lifora.app.notify.SystemNotes
import com.lifora.app.platform.APP_NAME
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
import com.lifora.app.platform.QuickStart
import com.lifora.app.platform.LocalPlatform
import com.lifora.app.platform.LocalScreen
import com.lifora.app.platform.OneCopy
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.Screen
import com.lifora.app.platform.Startup
import com.lifora.app.platform.SystemShade
import com.lifora.app.platform.mainFrame
import com.lifora.app.platform.prefs
import com.lifora.app.ui.login.Setup
import com.lifora.app.ui.login.SetupGate
import com.lifora.app.ui.login.StartGate
import com.lifora.app.ui.settings.KEEP_RUNNING
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.shell.LockGate
import com.lifora.app.ui.shell.LockWatch
import com.lifora.app.ui.shell.ShellHandle
import com.lifora.app.ui.shell.SideMenu
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.handleShortcut
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.Shade
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Dimension

/** Whether this desktop has a place for a tray icon (Windows does; some Linux desktops do not). */
val hasTray: Boolean by lazy { runCatching { isTraySupported }.getOrDefault(false) }

/** Started with this, Lifora ends the copy that is running, and itself. */
private const val QUIT = "--quit"
private var onQuit: () -> Unit = { kotlin.system.exitProcess(0) }
private var onShow: () -> Unit = {}
/** Brings the window to the front, also from the tray. */
fun showWindow() = onShow()
/** Saves and ends, as "Quit" does. */
fun quitLifora() = onQuit()

fun main(args: Array<String>) {
    // Java should have made the classes ready and ended before it came here
    if (QuickStart.ONLY in args) return
    val ctx = PlatformContext.ofSystem()
    // an assistant started this: no window, only its questions and the answers (docs/ASSISTANTS.md)
    Bridge.key(args)?.let { key ->
        System.setProperty("java.awt.headless", "true")
        val out = java.io.FileOutputStream(java.io.FileDescriptor.out)
        // nothing else may write between the answers
        System.setOut(System.err)
        Bridge(ctx.filesDir, key, out).run(java.io.FileInputStream(java.io.FileDescriptor.`in`))
        kotlin.system.exitProcess(0)
    }
    // two copies writing the same data would undo each other: a second start only shows the window of the first
    if (QUIT in args) return OneCopy.quit(ctx.filesDir)
    val only = OneCopy.claim(ctx.filesDir, onQuit = { java.awt.EventQueue.invokeLater { onQuit() } }) { java.awt.EventQueue.invokeLater { showWindow() } } ?: return
    if (!IS_WINDOWS && !IS_MAC) nameWindows()
    kotlin.concurrent.thread(isDaemon = true, name = "quick start") { QuickStart.prepare() }
    com.lifora.app.platform.SystemUnlock.look()
    application(exitProcessOnExit = true) {
        // also when the computer is shut down with Lifora open
        val session = remember { Session(ctx).also { s -> Runtime.getRuntime().addShutdownHook(Thread { s.finishWriting() }) } }
        val prefs = remember { UiPrefs(ctx).also { Zoom.load(it); Appearance.load(it); if (Setup.begin(it, session)) SideMenu.startOpen(it); AppLock.load(it); if (Appearance.shade == Shade.AUTO) SystemShade.ask() } }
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
                session.finishWriting()
                WindowMemory.save(prefs, window); only.close(); end()
            }
        }
        fun close() {
            WindowMemory.save(prefs, window)
            if (!hasTray && !IS_MAC || prefs.get(KEEP_RUNNING) == "0" || session.auth.value !is Session.Auth.SignedIn) return quit()
            if (IS_MAC && window.placement == WindowPlacement.Fullscreen) scope.launch {
                window.placement = WindowPlacement.Floating
                // the Mac's own animation; a window hidden during it leaves a black screen behind
                kotlinx.coroutines.delay(900)
                visible = false
            } else visible = false
            if (prefs.get(TOLD) == null) { prefs.set(TOLD, "1"); SystemNotes.show("Lifora is still running", (if (IS_MAC) "It stays in the Dock" else "It stays here") + " so your reminders come. Settings, Window and shortcuts can change this.") }
        }

        DisposableEffect(Unit) { onQuit = { quit() }; onDispose { } }
        // written again, so it stays right after an update put Lifora in another folder
        if (IS_WINDOWS) DisposableEffect(Unit) { if (Startup.on) Startup.on = true; onDispose { } }
        if (IS_MAC) DisposableEffect(Unit) {
            // written again, so it stays right after Lifora was moved to another folder
            if (Startup.on) Startup.on = true
            MacApp.connect(onQuit = { end -> quit(end) }, onOpen = { showWindow() }, onSettings = { showWindow(); handle.open?.open(com.lifora.app.ui.shell.Place.SETTINGS) })
            onDispose { }
        }
        if (hasTray) LiforaTray(icon, onOpen = { showWindow() }, onAdd = { showWindow(); handle.open?.add = AddKind.MENU }, focus = { handle.app?.focus }, onQuit = { quit() })

        val frame = remember { WindowFrame(WindowFrame.ofSystem) }
        var front by remember { mutableStateOf(false) }
        // when Windows does not let go of its title bar, the app starts below it
        var fused by remember { mutableStateOf(true) }
        Window(onCloseRequest = ::close, state = window, visible = visible, title = APP_NAME, icon = icon, undecorated = frame.kind == WindowFrame.Kind.LINUX, onKeyEvent = { e -> handle.open?.let { handleShortcut(e, it, back) } == true }) {
            DisposableEffect(Unit) {
                mainFrame = this@Window.window
                this@Window.window.minimumSize = WindowMemory.least()
                val native = this@Window.window
                frame.onMinimise = { window.isMinimized = true }
                frame.onMaximise = { if (window.placement != WindowPlacement.Fullscreen) native.extendedState = if (native.full) java.awt.Frame.NORMAL else java.awt.Frame.MAXIMIZED_BOTH }
                frame.onClose = ::close
                frame.onMove = { frame.kind == WindowFrame.Kind.LINUX && LinuxFrame.move(native) || MouseMove.start(native) }
                if (frame.kind == WindowFrame.Kind.MAC) for (k in listOf("apple.awt.fullWindowContent", "apple.awt.transparentTitleBar")) native.rootPane.putClientProperty(k, true)
                if (frame.kind == WindowFrame.Kind.MAC) native.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                val windows = if (frame.kind == WindowFrame.Kind.WINDOWS) WindowsFrame.fuse(native, frame) else null
                if (frame.kind == WindowFrame.Kind.WINDOWS) fused = windows != null
                onShow = {
                    visible = true; window.isMinimized = false
                    // from the menu bar another program is in front, and a Mac brings only the whole program back
                    if (IS_MAC) runCatching { java.awt.Desktop.getDesktop().requestForeground(true) }
                    this@Window.window.toFront(); this@Window.window.requestFocus()
                }
                onDispose { mainFrame = null; onShow = {}; windows?.release() }
            }
            DisposableEffect(Unit) {
                val native = this@Window.window
                val onFocus = object : java.awt.event.WindowFocusListener {
                    override fun windowGainedFocus(e: java.awt.event.WindowEvent?) { front = true }
                    override fun windowLostFocus(e: java.awt.event.WindowEvent?) { front = false }
                }
                native.addWindowFocusListener(onFocus); front = native.isFocused
                onDispose { native.removeWindowFocusListener(onFocus) }
            }
            LockWatch(this@Window.window, visible && !window.isMinimized)
            // the colour of the window itself shows at its edges while it is made larger
            val colors = Appearance.colors(SystemShade.dark)
            LaunchedEffect(colors) {
                this@Window.window.background = java.awt.Color(colors.bg.toArgb())
                if (frame.kind == WindowFrame.Kind.WINDOWS) WindowsFrame.paint(this@Window.window, colors)
            }
            // the computer may have changed between light and dark while another program was in front
            if (Appearance.shade == Shade.AUTO) DisposableEffect(Unit) {
                val onFront = object : java.awt.event.WindowAdapter() {
                    override fun windowActivated(e: java.awt.event.WindowEvent?) { kotlin.concurrent.thread(isDaemon = true, name = "light or dark") { SystemShade.ask() } }
                }
                this@Window.window.addWindowListener(onFront)
                onDispose { this@Window.window.removeWindowListener(onFront) }
            }
            com.lifora.app.platform.Wheel.Smooth(this@Window.window) { Zoom.step(prefs, it) }
            FocusTitle(handle, this@Window.window)
            if (IS_MAC) MacMenu(handle, onClose = ::close, onMinimise = { window.isMinimized = true })
            if (frame.kind != WindowFrame.Kind.WINDOWS) DisposableEffect(Unit) {
                val native = this@Window.window
                fun follow() { frame.maximised = native.full; if (frame.kind == WindowFrame.Kind.LINUX) native.undecoratedResizerThickness = if (native.full) 0.dp else 8.dp }
                val onState = java.awt.event.WindowStateListener { follow() }
                native.addWindowStateListener(onState); follow()
                onDispose { native.removeWindowStateListener(onState) }
            }
            CompositionLocalProvider(LocalPlatform provides ctx, LocalBack provides back, LocalFrame provides if (fused) frame else remember { WindowFrame(WindowFrame.Kind.SYSTEM) }) { LiforaApp(session, handle) }
        }
        FocusWindow(handle.app, prefs, front)
    }
}

/** As large as the screen both ways: a window in one half of the screen says it is as high as the screen, which is not the same. */
private val java.awt.Frame.full get() = extendedState and java.awt.Frame.MAXIMIZED_BOTH == java.awt.Frame.MAXIMIZED_BOTH

/** Linux finds a window's icon by the name of its menu entry (lifora-Lifora.desktop); Java would use the name of this class. */
private fun nameWindows() {
    runCatching { java.awt.Toolkit.getDefaultToolkit().let { t -> t.javaClass.getDeclaredField("awtAppClassName").apply { isAccessible = true }.set(t, if (APP_NAME == "Lifora") "lifora-Lifora" else "lifora-test-Lifora-Test") } }
}

private const val TOLD = "desktop.toldAboutTray"

/** The time left in the window's title, which the task bar shows while the window is behind others. */
@Composable
private fun FocusTitle(handle: ShellHandle, window: java.awt.Frame) = LaunchedEffect(window) {
    androidx.compose.runtime.snapshotFlow { handle.app?.focus?.takeIf { it.timer.running }?.let { "${it.clock} \u00b7 $APP_NAME" } ?: APP_NAME }.collect { window.title = it }
}

/** The content of the window: the first screen, or the app. */
@Composable
fun LiforaApp(session: Session, handle: ShellHandle = remember { ShellHandle() }) {
    val real = androidx.compose.ui.platform.LocalDensity.current
    // the window's buttons keep the size of the system; the app itself follows the person's choice
    val bar = Density(real.density * Zoom.system, real.fontScale)
    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides Density(bar.density * Zoom.percent / 100f, bar.fontScale),
        // a mouse needs no 48dp around every button; with it, rows with a button would be higher than the others
        androidx.compose.material3.LocalMinimumInteractiveComponentSize provides androidx.compose.ui.unit.Dp.Unspecified) { LiforaTheme {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalScreen provides Screen(maxWidth.value.toInt(), maxHeight.value.toInt(), androidx.compose.ui.platform.LocalDensity.current.fontScale)) {
                StartGate(session) { a -> androidx.compose.runtime.key(a.user.id) { LockGate(session) { SetupGate(a.store) { AppShell(session, a.user, a.store, handle) } } } }
                CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides bar) {
                    // its signs must be seen on the black page of the always-on timer too
                    val c = if (handle.app?.calm?.shown == true) com.lifora.app.ui.theme.calmColors() else com.lifora.app.ui.theme.Lc
                    CompositionLocalProvider(com.lifora.app.ui.theme.LocalLiforaColors provides c) { com.lifora.app.ui.shell.WindowBar(Modifier.align(Alignment.TopCenter)) }
                }
            }
        }
    } }
}

@Composable
private fun androidx.compose.ui.window.ApplicationScope.LiforaTray(icon: Painter, onOpen: () -> Unit, onAdd: () -> Unit, focus: () -> com.lifora.app.ui.shell.FocusController?, onQuit: () -> Unit) {
    val tray = rememberTrayState()
    DisposableEffect(tray) {
        SystemNotes.fromTray = { title, body -> tray.sendNotification(Notification(title, body)) }
        onDispose { SystemNotes.fromTray = null }
    }
    // a click on a Windows notification counts as a click on the icon, so it opens the window too
    Tray(icon, tray, APP_NAME, onAction = onOpen) {
        Item("Open Lifora", onClick = onOpen)
        Item("Add something", onClick = onAdd)
        focus()?.let { f -> Item(if (f.timer.running) "Pause focus timer" else if (f.active) "Resume focus timer" else "Start focus timer", onClick = { if (f.timer.running) f.pause() else f.start() }) }
        Separator()
        Item("Quit", onClick = onQuit)
    }
}

/** Opens the window where and as large as it was. */
internal object WindowMemory {
    private const val KEY = "desktop.window"
    /** What the main screen has for windows, without the desktop's own bars. */
    private fun room(): java.awt.Rectangle = runCatching { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrDefault(java.awt.Rectangle(0, 0, 1240, 820))
    /** The smallest window the app fits in. Java counts in points of the screen here, which [Zoom.system] makes larger. */
    fun least(): Dimension = room().let { Dimension(minOf((720 * Zoom.system).toInt(), it.width), minOf((520 * Zoom.system).toInt(), it.height)) }
    fun load(prefs: UiPrefs): WindowState {
        val n = prefs.get(KEY)?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 5 }
        val least = least(); val room = room()
        val size = if (n == null) DpSize(minOf(1240 * Zoom.system, room.width.toFloat()).dp, minOf(820 * Zoom.system, room.height.toFloat()).dp) else DpSize(n[2].dp.coerceAtLeast(least.width.dp), n[3].dp.coerceAtLeast(least.height.dp))
        // a screen that is not connected any more must not swallow the window
        val seen = n != null && runCatching { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { it.defaultConfiguration.bounds.contains(n[0].toInt() + 60, n[1].toInt() + 20) } }.getOrDefault(false)
        return WindowState(if (n != null && n[4] == 1f) WindowPlacement.Maximized else WindowPlacement.Floating, position = if (seen) WindowPosition(n!![0].dp, n[1].dp) else WindowPosition(Alignment.Center), size = size)
    }
    fun save(prefs: UiPrefs, w: WindowState) {
        val max = w.placement != WindowPlacement.Floating
        // the size of a maximised window is the screen's: keep the one from before
        val old = prefs.get(KEY)?.split(',')?.takeIf { it.size == 5 }
        if (max && old != null) prefs.set(KEY, (old.take(4) + "1").joinToString(","))
        // never seen in its usual size: a place on no screen makes load() put it in the middle, with the usual size
        else if (max) prefs.set(KEY, "-99999,-99999,${1240 * Zoom.system},${820 * Zoom.system},1")
        else if (w.position is WindowPosition.Absolute) prefs.set(KEY, listOf(w.position.x.value, w.position.y.value, w.size.width.value, w.size.height.value, if (max) 1f else 0f).joinToString(","))
    }
}
