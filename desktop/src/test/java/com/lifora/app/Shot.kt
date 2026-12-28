package com.lifora.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import com.lifora.app.data.Session
import com.lifora.app.domain.Sample
import com.lifora.app.model.State
import com.lifora.app.platform.BackStack
import com.lifora.app.platform.LocalBack
import com.lifora.app.platform.LocalFrame
import com.lifora.app.platform.WindowFrame
import com.lifora.app.platform.LocalPlatform
import com.lifora.app.platform.PlatformContext
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.ShellHandle
import org.jetbrains.skia.EncodedImageFormat
import java.awt.EventQueue
import java.io.File
import java.nio.file.Files

/** The whole app drawn without a window, so tests can click through it and take pictures (build/shots). The menu at the left is open unless [menu] is false; in the real app it starts closed. [news]: the release notes come up after an update. */
class Shot(val width: Int = 1240, val height: Int = 820, val scale: Float = 1f, state: State? = Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true)) }, val ctx: PlatformContext = PlatformContext(Files.createTempDirectory("lifora").toFile()), session: Session? = null, val frame: WindowFrame = WindowFrame(WindowFrame.Kind.WINDOWS), menu: Boolean = true, news: Boolean = false) : AutoCloseable {
    val session: Session = onUi { session ?: Session(ctx) }
    val handle = ShellHandle()
    val back = BackStack()
    val app: AppController get() = handle.app!!
    /** what a real window gives its content */
    private val owner = object : androidx.lifecycle.LifecycleOwner, androidx.lifecycle.ViewModelStoreOwner {
        override val lifecycle = androidx.lifecycle.LifecycleRegistry(this)
        override val viewModelStore = androidx.lifecycle.ViewModelStore()
    }.also { o -> onUi { o.lifecycle.currentState = androidx.lifecycle.Lifecycle.State.RESUMED } }
    private var clock = 0L
    val scene: ImageComposeScene

    init {
        com.lifora.app.platform.SystemUnlock.looked = true
        com.lifora.app.ui.shell.WhatsNew.shows = news
        com.lifora.app.data.RateBook.asks = false
        if (menu) com.lifora.app.ui.shell.UiPrefs(ctx).set("desktop.menu", "open")
        // the pictures of the README show what a new installation starts with
        if (System.getenv("LIFORA_CLEAN_SHOTS") == "1") onUi { com.lifora.app.ui.theme.Appearance.set(com.lifora.app.ui.shell.UiPrefs(ctx), com.lifora.app.ui.theme.Look.FLAT) }
        if (state != null) onUi { this.session.startOnPhone(); (this.session.auth.value as Session.Auth.SignedIn).store.update { state } }
        // all of its work on the app's thread, as in a real window: else what waited for another thread (a PIN being checked) goes on there while the page is drawn
        scene = onUi { ImageComposeScene((width * scale).toInt(), (height * scale).toInt(), Density(scale), coroutineContext = kotlinx.coroutines.Dispatchers.Main) { CompositionLocalProvider(LocalPlatform provides ctx, LocalBack provides back, LocalFrame provides frame, androidx.lifecycle.compose.LocalLifecycleOwner provides owner, androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner provides owner) { LiforaApp(this.session, handle) } } }
        settle()
    }

    fun <T> onUi(f: () -> T): T {
        if (EventQueue.isDispatchThread()) return f()
        var r: Result<T>? = null
        EventQueue.invokeAndWait { r = runCatching(f) }
        return r!!.getOrThrow()
    }

    /** Lets animations end and waiting work run. */
    fun settle(frames: Int = 45) = repeat(frames) { onUi { clock += 16_000_000; scene.render(clock).close() }; Thread.sleep(1) }

    /** [settle] in long steps, for tests that press hundreds of buttons. */
    fun quick(frames: Int = 14) = repeat(frames) { onUi { clock += 64_000_000; scene.render(clock).close() }; Thread.sleep(1) }

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun click(x: Int, y: Int, right: Boolean = false, frames: Int = 45) {
        val at = androidx.compose.ui.geometry.Offset(x * scale, y * scale)
        val b = if (right) androidx.compose.ui.input.pointer.PointerButton.Secondary else androidx.compose.ui.input.pointer.PointerButton.Primary
        val none = androidx.compose.ui.input.pointer.PointerButtons()
        val held = androidx.compose.ui.input.pointer.PointerButtons(isPrimaryPressed = !right, isSecondaryPressed = right)
        onUi { scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, at, buttons = none) }; settle(2)
        onUi { scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, at, buttons = held, button = b) }; settle(2)
        onUi { scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, at, buttons = none, button = b) }; settle(frames)
    }

    /** Presses at the first point, moves to the last in steps and lets go, unless [hold]. */
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun drag(x: Int, from: Int, to: Int, hold: Boolean = false) = drag(x, from, x, to, hold)

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun drag(x: Int, y: Int, toX: Int, toY: Int, hold: Boolean = false) {
        val b = androidx.compose.ui.input.pointer.PointerButton.Primary
        val held = androidx.compose.ui.input.pointer.PointerButtons(isPrimaryPressed = true)
        fun at(part: Float) = androidx.compose.ui.geometry.Offset((x + (toX - x) * part) * scale, (y + (toY - y) * part) * scale)
        move(x, y)
        onUi { scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, at(0f), buttons = held, button = b) }; settle(2)
        for (i in 1..12) { onUi { scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, at(i / 12f), buttons = held) }; settle(1) }
        if (hold) return
        onUi { scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, at(1f), buttons = androidx.compose.ui.input.pointer.PointerButtons(), button = b) }; settle()
    }

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun move(x: Int, y: Int) { onUi { scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, androidx.compose.ui.geometry.Offset(x * scale, y * scale)) }; settle(2) }

    /** [notches] of the wheel, down counting as more, as the system sends them. */
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun wheel(x: Int, y: Int, notches: Float) {
        move(x, y)
        onUi { scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Scroll, androidx.compose.ui.geometry.Offset(x * scale, y * scale), scrollDelta = androidx.compose.ui.geometry.Offset(0f, notches)) }; settle(12)
    }

    /** The wheel or a touchpad to the side: [x] and [y] as the system sends them, [alt] held or not. */
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun sideways(atX: Int, atY: Int, x: Float, y: Float = 0f, alt: Boolean = false, frames: Int = 1) {
        onUi { scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Scroll, androidx.compose.ui.geometry.Offset(atX * scale, atY * scale), scrollDelta = androidx.compose.ui.geometry.Offset(x, y), timeMillis = clock / 1_000_000,
            keyboardModifiers = androidx.compose.ui.input.pointer.PointerKeyboardModifiers(isAltPressed = alt)) }
        settle(frames)
    }

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    fun key(code: Int) = onUi {
        for (type in listOf(androidx.compose.ui.input.key.KeyEventType.KeyDown, androidx.compose.ui.input.key.KeyEventType.KeyUp)) scene.sendKeyEvent(androidx.compose.ui.input.key.KeyEvent(androidx.compose.ui.input.key.Key(code), type))
    }

    fun save(name: String) {
        val png = onUi { clock += 16_000_000; scene.render(clock).use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes } }
        File("build/shots").apply { mkdirs() }.let { File(it, "$name.png").writeBytes(png) }
    }

    /** What is on the screen now, for measuring colours. */
    fun picture(): androidx.compose.ui.graphics.PixelMap = onUi { clock += 16_000_000; scene.render(clock).use { it.toComposeImageBitmap() } }.toPixelMap()

    override fun close() { onUi { scene.close() } }
}
