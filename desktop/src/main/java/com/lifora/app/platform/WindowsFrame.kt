package com.lifora.app.platform

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.lifora.app.ui.theme.LiforaColors
import com.sun.jna.CallbackReference
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.awt.Window

/**
 * Takes the title bar off a normal Windows window without taking away what Windows does with it. The window keeps its style (so its shadow, its
 * animations, snapping, Win+arrows and the layouts over the maximise button stay), but says that its content reaches to the top edge, and which part of
 * that content is the title and the buttons. Windows Terminal and other programs do the same.
 *
 * Two kinds of windows are listened to: the frame, and the canvas in it that Compose draws on. The canvas lies over the frame, so it must let the
 * mouse through where the title and the buttons are.
 */
internal class WindowsFrame private constructor(private val hwnd: Pointer, private val frame: WindowFrame) {
    // Windows holds only an address: these must live as long as the window
    private val frameProc = Proc { h, m, w, l -> runCatching { onFrame(h, m, w, l) }.getOrElse { pass(h, m, w, l) } }
    private val childProc = Proc { h, m, w, l -> runCatching { onChild(h, m, w, l) }.getOrElse { pass(h, m, w, l) } }
    private val before = java.util.concurrent.ConcurrentHashMap<Pointer, Pointer>()

    private fun pass(h: Pointer, m: Int, w: Long, l: Long): Long = before[h]?.let { U.CallWindowProcW(it, h, m, w, l) } ?: U.DefWindowProcW(h, m, w, l)

    private fun listen(h: Pointer, proc: Proc) {
        if (before.containsKey(h)) return
        val mine = CallbackReference.getFunctionPointer(proc)
        // known before the first message comes in
        before[h] = U.GetWindowLongPtrW(h, GWLP_WNDPROC)
        before[h] = U.SetWindowLongPtrW(h, GWLP_WNDPROC, mine)
    }

    private fun listenToChildren() { U.EnumChildWindows(hwnd, EnumProc { h, _ -> listen(h, childProc); true }, null) }

    private fun scale() = U.GetDpiForWindow(hwnd).coerceAtLeast(96) / 96f
    /** The border Windows keeps around a window for resizing; on a maximised one it lies outside the screen. */
    private fun border() = U.GetDpiForWindow(hwnd).coerceAtLeast(96).let { U.GetSystemMetricsForDpi(SM_CYSIZEFRAME, it) + U.GetSystemMetricsForDpi(SM_CXPADDEDBORDER, it) }

    /** What Windows should take the point at [l] (on the screen, in pixels) for. */
    private fun partAt(l: Long): Int {
        val r = Rect(); U.GetWindowRect(hwnd, r)
        val x = l.toShort().toInt(); val y = (l shr 16).toShort().toInt()
        val zoomed = U.IsZoomed(hwnd)
        val b = border(); val s = scale()
        val top = y - r.top - if (zoomed) b else 0
        val fromRight = r.right - b - x
        if (top >= WindowFrame.HEIGHT.value * s || x < r.left + (if (zoomed) b else 0) || fromRight < 0) return HTCLIENT
        val beside = fromRight - 3 * WindowFrame.BUTTON.value * s
        if (beside >= 0 && beside < frame.extra && top >= (3 * s).toInt()) return HTCLIENT
        val n = (fromRight / (WindowFrame.BUTTON.value * s)).toInt()
        val edge = if (zoomed) 0 else if (n < 3) (3 * s).toInt() else (6 * s).toInt()
        if (top < edge) return if (x < r.left + 2 * b) HTTOPLEFT else if (fromRight < b) HTTOPRIGHT else HTTOP
        return when (n) { 0 -> HTCLOSE; 1 -> HTMAXBUTTON; 2 -> HTMINBUTTON; else -> HTCAPTION }
    }

    private fun onChild(h: Pointer, m: Int, w: Long, l: Long): Long = if (m == WM_NCHITTEST && partAt(l) != HTCLIENT) HTTRANSPARENT else pass(h, m, w, l)

    private fun onFrame(h: Pointer, m: Int, w: Long, l: Long): Long {
        when (m) {
            WM_NCCALCSIZE -> if (w != 0L) {
                val r = Pointer(l)
                val top = r.getInt(4)
                val back = pass(h, m, w, l)
                r.setInt(4, top + if (U.IsZoomed(h)) border() else 0)
                if (U.IsZoomed(h)) leaveRoomForHiddenTaskbar(r)
                return back
            }
            WM_NCHITTEST -> { val at = pass(h, m, w, l); return if (at == HTCLIENT.toLong()) partAt(l).toLong() else at }
            WM_NCMOUSEMOVE -> {
                val b = button(w)
                if (frame.over != b) { frame.over = b; if (b == null) frame.pressed = null }
                if (b != null) U.TrackMouseEvent(TrackMouse(h))
            }
            WM_NCMOUSELEAVE -> { frame.over = null; frame.pressed = null }
            // Windows would draw its old buttons here
            WM_NCLBUTTONDOWN, WM_NCLBUTTONDBLCLK -> {
                button(w)?.let { frame.pressed = it; return 0 }
                if (m == WM_NCLBUTTONDBLCLK && w.toInt() == HTCAPTION) { U.PostMessageW(h, WM_SYSCOMMAND, if (U.IsZoomed(h)) SC_RESTORE else SC_MAXIMIZE, 0); return 0 }
            }
            WM_NCRBUTTONUP -> if (w.toInt() == HTCAPTION) { systemMenu(h, l.toShort().toInt(), (l shr 16).toShort().toInt()); return 0 }
            WM_SHOWWINDOW -> { frame.over = null; frame.pressed = null }
            // Windows sends no new size for a maximised window, and Java would go on with the one of the old scale
            WM_DPICHANGED -> { val back = pass(h, m, w, l); if (U.IsZoomed(h)) pass(h, WM_SIZE, SIZE_MAXIMIZED, 0); return back }
            WM_NCLBUTTONUP -> button(w)?.let {
                if (frame.pressed == it) U.PostMessageW(h, WM_SYSCOMMAND, when (it) { FrameButton.CLOSE -> SC_CLOSE; FrameButton.MINIMISE -> SC_MINIMIZE; else -> if (U.IsZoomed(h)) SC_RESTORE else SC_MAXIMIZE }, 0)
                frame.pressed = null
                return 0
            }
            // Alt let go after Alt+wheel would open the hidden window menu, and the next key would go there (Alt+Space still opens it)
            WM_SYSCOMMAND -> if (w and 0xFFF0L == SC_KEYMENU && l == 0L) return 0
            WM_SIZE -> { val back = pass(h, m, w, l); if (w != SIZE_MINIMIZED) frame.maximised = w == SIZE_MAXIMIZED; frame.over = null; return back }
            // a new canvas (after a change of the graphics card, for example) is listened to once it is ready
            WM_PARENTNOTIFY -> if (w.toInt() and 0xFFFF == WM_CREATE) U.PostMessageW(h, WM_NEW_CHILD, 0, 0)
            WM_NEW_CHILD -> { listenToChildren(); return 0 }
        }
        return pass(h, m, w, l)
    }

    private fun button(w: Long) = when (w.toInt()) { HTCLOSE -> FrameButton.CLOSE; HTMAXBUTTON -> FrameButton.MAXIMISE; HTMINBUTTON -> FrameButton.MINIMISE; else -> null }

    /** Move, size, close: the menu every window has on a right click at its top. */
    private fun systemMenu(h: Pointer, x: Int, y: Int) {
        val menu = U.GetSystemMenu(h, false) ?: return
        val zoomed = U.IsZoomed(h)
        fun on(id: Long, yes: Boolean) { U.EnableMenuItem(menu, id.toInt(), if (yes) 0 else 1) }
        on(SC_RESTORE, zoomed); on(SC_MOVE, !zoomed); on(SC_SIZE, !zoomed); on(SC_MINIMIZE, true); on(SC_MAXIMIZE, !zoomed); on(SC_CLOSE, true)
        U.SetMenuDefaultItem(menu, SC_CLOSE.toInt(), 0)
        val chosen = U.TrackPopupMenu(menu, TPM_RETURNCMD, x, y, 0, h, null)
        if (chosen != 0) U.PostMessageW(h, WM_SYSCOMMAND, chosen.toLong(), 0)
    }

    /** A taskbar that hides itself comes back only when the mouse reaches the edge of the screen, so a line of it must stay free. */
    private fun leaveRoomForHiddenTaskbar(r: Pointer) {
        val bar = AppBar()
        if (S.SHAppBarMessage(ABM_GETSTATE, bar) and ABS_AUTOHIDE == 0L) return
        bar.uEdge = 0
        for (edge in 0..3) { bar.uEdge = edge; if (S.SHAppBarMessage(ABM_GETAUTOHIDEBAR, bar) != 0L) { val at = edge * 4L; r.setInt(at, r.getInt(at) + if (edge < 2) 1 else -1) } }
    }

    fun release() { for ((h, old) in before) U.SetWindowLongPtrW(h, GWLP_WNDPROC, old) }

    companion object {
        /** Null when it did not work: the window then keeps the title bar of the system. */
        fun fuse(window: Window, frame: WindowFrame): WindowsFrame? = runCatching {
            val h = Native.getWindowPointer(window)
            // fails on a Windows too old for this, before anything is changed
            U.GetSystemMetricsForDpi(SM_CYSIZEFRAME, U.GetDpiForWindow(h).coerceAtLeast(96))
            WindowsFrame(h, frame).apply {
                frame.maximised = U.IsZoomed(h)
                listen(h, frameProc)
                listenToChildren()
                // Windows asks again how large the content is
                U.SetWindowPos(h, null, 0, 0, 0, 0, SWP_FRAMECHANGED or SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOACTIVATE)
            }
        }.onFailure { System.err.println("Lifora keeps the title bar of Windows: $it") }.getOrNull()

        /** The border in the colours of the look, and the title bar too should the system's stay. */
        fun paint(window: Window, c: LiforaColors) = runCatching {
            val h = Native.getWindowPointer(window)
            D.DwmSetWindowAttribute(h, 20, IntByReference(if (c.light) 0 else 1), 4)
            D.DwmSetWindowAttribute(h, 34, IntByReference(bgr(c.wash(if (c.light) .2f else .13f).compositeOver(c.bg))), 4)
            D.DwmSetWindowAttribute(h, 35, IntByReference(bgr(c.bg)), 4)
        }
        /** Windows writes a colour as blue, green, red. */
        internal fun bgr(c: Color): Int = c.toArgb().let { (it and 0xFF shl 16) or (it and 0xFF00) or (it shr 16 and 0xFF) }

        private val U: User by lazy { Native.load("user32", User::class.java, W32APIOptions.DEFAULT_OPTIONS) }
        private val D: Dwm by lazy { Native.load("dwmapi", Dwm::class.java) }
        private val S: Shell by lazy { Native.load("shell32", Shell::class.java) }

        private const val GWLP_WNDPROC = -4
        private const val WM_CREATE = 0x1; private const val WM_SIZE = 0x5; private const val WM_NCCALCSIZE = 0x83; private const val WM_NCHITTEST = 0x84
        private const val WM_NCMOUSEMOVE = 0xA0; private const val WM_NCLBUTTONDOWN = 0xA1; private const val WM_NCLBUTTONUP = 0xA2; private const val WM_NCLBUTTONDBLCLK = 0xA3
        private const val WM_NCMOUSELEAVE = 0x2A2; private const val WM_SYSCOMMAND = 0x112; private const val WM_PARENTNOTIFY = 0x210; private const val WM_NEW_CHILD = 0x8000 + 77
        private const val WM_NCRBUTTONUP = 0xA5; private const val WM_SHOWWINDOW = 0x18; private const val WM_DPICHANGED = 0x2E0
        private const val SC_KEYMENU = 0xF100L; private const val SC_SIZE = 0xF000L; private const val SC_MOVE = 0xF010L; private const val TPM_RETURNCMD = 0x100
        private const val SC_MINIMIZE = 0xF020L; private const val SC_MAXIMIZE = 0xF030L; private const val SC_CLOSE = 0xF060L; private const val SC_RESTORE = 0xF120L
        private const val SIZE_MINIMIZED = 1L; private const val SIZE_MAXIMIZED = 2L
        private const val HTTRANSPARENT = -1L
        private const val HTCLIENT = 1; private const val HTCAPTION = 2; private const val HTMINBUTTON = 8; private const val HTMAXBUTTON = 9
        private const val HTTOP = 12; private const val HTTOPLEFT = 13; private const val HTTOPRIGHT = 14; private const val HTCLOSE = 20
        private const val SM_CYSIZEFRAME = 33; private const val SM_CXPADDEDBORDER = 92
        private const val SWP_NOSIZE = 1; private const val SWP_NOMOVE = 2; private const val SWP_NOZORDER = 4; private const val SWP_NOACTIVATE = 0x10; private const val SWP_FRAMECHANGED = 0x20
        private const val ABM_GETSTATE = 4; private const val ABM_GETAUTOHIDEBAR = 7; private const val ABS_AUTOHIDE = 1L
    }

    fun interface Proc : StdCallLibrary.StdCallCallback { fun callback(h: Pointer, m: Int, w: Long, l: Long): Long }
    fun interface EnumProc : StdCallLibrary.StdCallCallback { fun callback(h: Pointer, data: Pointer?): Boolean }

    @Structure.FieldOrder("left", "top", "right", "bottom")
    class Rect : Structure() { @JvmField var left = 0; @JvmField var top = 0; @JvmField var right = 0; @JvmField var bottom = 0 }

    @Structure.FieldOrder("cbSize", "dwFlags", "hwndTrack", "dwHoverTime")
    class TrackMouse(h: Pointer? = null) : Structure() {
        @JvmField var cbSize = 0; @JvmField var dwFlags = 0x12; @JvmField var hwndTrack: Pointer? = h; @JvmField var dwHoverTime = 0
        init { cbSize = size() }
    }

    @Structure.FieldOrder("cbSize", "hWnd", "uCallbackMessage", "uEdge", "left", "top", "right", "bottom", "lParam")
    class AppBar : Structure() {
        @JvmField var cbSize = 0; @JvmField var hWnd: Pointer? = null; @JvmField var uCallbackMessage = 0; @JvmField var uEdge = 0
        @JvmField var left = 0; @JvmField var top = 0; @JvmField var right = 0; @JvmField var bottom = 0; @JvmField var lParam = 0L
        init { cbSize = size() }
    }

    @Suppress("FunctionName")
    interface User : StdCallLibrary {
        fun GetWindowLongPtrW(h: Pointer, i: Int): Pointer
        fun SetWindowLongPtrW(h: Pointer, i: Int, p: Pointer): Pointer
        fun CallWindowProcW(old: Pointer, h: Pointer, m: Int, w: Long, l: Long): Long
        fun DefWindowProcW(h: Pointer, m: Int, w: Long, l: Long): Long
        fun PostMessageW(h: Pointer, m: Int, w: Long, l: Long): Boolean
        fun EnumChildWindows(h: Pointer, f: EnumProc, data: Pointer?): Boolean
        fun GetWindowRect(h: Pointer, r: Rect): Boolean
        fun IsZoomed(h: Pointer): Boolean
        fun GetDpiForWindow(h: Pointer): Int
        fun GetSystemMetricsForDpi(i: Int, dpi: Int): Int
        fun SetWindowPos(h: Pointer, after: Pointer?, x: Int, y: Int, w: Int, t: Int, flags: Int): Boolean
        fun TrackMouseEvent(t: TrackMouse): Boolean
        fun GetSystemMenu(h: Pointer, revert: Boolean): Pointer?
        fun EnableMenuItem(menu: Pointer, id: Int, flags: Int): Int
        fun SetMenuDefaultItem(menu: Pointer, id: Int, byPosition: Int): Boolean
        fun TrackPopupMenu(menu: Pointer, flags: Int, x: Int, y: Int, reserved: Int, h: Pointer, r: Pointer?): Int
    }
    @Suppress("FunctionName")
    interface Dwm : StdCallLibrary { fun DwmSetWindowAttribute(h: Pointer, what: Int, value: IntByReference, size: Int): Int }
    @Suppress("FunctionName")
    interface Shell : StdCallLibrary { fun SHAppBarMessage(m: Int, data: AppBar): Long }
}
