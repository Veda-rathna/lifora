package com.lifora.app.platform

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.NativeLongByReference
import com.sun.jna.ptr.PointerByReference
import java.awt.Window

/**
 * Lets the window manager move the window, as it does for a title bar of its own: only then the window snaps to the sides of the screen and to
 * workspaces. It is asked with _NET_WM_MOVERESIZE, over the connection Java itself has to the screen, because only that one may let go of the mouse.
 */
internal object LinuxFrame {
    private val x by lazy { Native.load("X11", X::class.java) }
    private val toolkit by lazy { Class.forName("sun.awt.X11.XToolkit") }
    private val lock by lazy { Class.forName("sun.awt.SunToolkit") }

    fun move(window: Window): Boolean = runCatching {
        val d = Pointer(toolkit.getMethod("getDisplay").invoke(null) as Long)
        lock.getMethod("awtLock").invoke(null)
        try {
            val root = x.XDefaultRootWindow(d)
            if (!managerCan(d, root)) return false
            val id = topOf(d, NativeLong(Native.getWindowID(window))) ?: return false
            val px = IntByReference(); val py = IntByReference(); val other = IntByReference(); val mask = IntByReference(); val w = NativeLongByReference()
            x.XQueryPointer(d, root, w, w, px, py, other, other, mask)
            // let go already: a window manager asked now would keep the window on the mouse until the next click
            if (mask.value and 0x100 == 0) return true
            // the press gave the mouse to Java; the window manager needs it now
            x.XUngrabPointer(d, NativeLong(0))
            // XClientMessageEvent, in an XEvent of 24 longs
            val e = Memory(24L * Native.LONG_SIZE).apply { clear() }
            val l = Native.LONG_SIZE.toLong()
            e.setInt(0, 33); e.setInt(2 * l, 1); e.setPointer(3 * l, d); e.setNativeLong(4 * l, id); e.setNativeLong(5 * l, atom(d, "_NET_WM_MOVERESIZE")); e.setInt(6 * l, 32)
            for ((i, v) in listOf(px.value, py.value, 8, 1, 1).withIndex()) e.setNativeLong((7 + i) * l, NativeLong(v.toLong()))
            x.XSendEvent(d, root, 0, NativeLong(0x180000), e) != 0 && x.XFlush(d) != 0 && true.also { release(window) }
        } finally { lock.getMethod("awtUnlock").invoke(null) }
    }.getOrDefault(false)

    /** The window manager keeps the release of the button to itself; without one, the next press would not count. */
    private fun release(window: Window) = java.awt.EventQueue.invokeLater {
        val p = java.awt.MouseInfo.getPointerInfo()?.location ?: return@invokeLater
        javax.swing.SwingUtilities.convertPointFromScreen(p, window)
        val on = javax.swing.SwingUtilities.getDeepestComponentAt(window, p.x, p.y) ?: return@invokeLater
        val at = javax.swing.SwingUtilities.convertPoint(window, p, on)
        on.dispatchEvent(java.awt.event.MouseEvent(on, java.awt.event.MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, at.x, at.y, 1, false, java.awt.event.MouseEvent.BUTTON1))
    }

    private fun atom(d: Pointer, name: String) = x.XInternAtom(d, name, 0)

    private fun managerCan(d: Pointer, root: NativeLong): Boolean {
        val want = atom(d, "_NET_WM_MOVERESIZE").toLong()
        return property(d, root, "_NET_SUPPORTED") { p, n -> (0 until n).any { p.getNativeLong(it * Native.LONG_SIZE).toLong() == want } } == true
    }

    /** The window the window manager knows: the one with a name, [id] itself or one around it. */
    private fun topOf(d: Pointer, id: NativeLong): NativeLong? {
        var at = id
        repeat(8) {
            if (property(d, at, "WM_CLASS") { _, n -> n > 0 } == true) return at
            val root = NativeLongByReference(); val parent = NativeLongByReference(); val kids = PointerByReference(); val n = IntByReference()
            if (x.XQueryTree(d, at, root, parent, kids, n) == 0) return null
            kids.value?.let { x.XFree(it) }
            if (parent.value.toLong() == 0L || parent.value == root.value) return null
            at = parent.value
        }
        return null
    }

    private fun <T> property(d: Pointer, w: NativeLong, name: String, read: (Pointer, Long) -> T): T? {
        val type = NativeLongByReference(); val format = IntByReference(); val n = NativeLongByReference(); val left = NativeLongByReference(); val data = PointerByReference()
        if (x.XGetWindowProperty(d, w, atom(d, name), NativeLong(0), NativeLong(4096), 0, NativeLong(0), type, format, n, left, data) != 0) return null
        val p = data.value ?: return null
        return try { read(p, n.value.toLong()) } finally { x.XFree(p) }
    }

    @Suppress("FunctionName")
    private interface X : Library {
        fun XDefaultRootWindow(d: Pointer): NativeLong
        fun XInternAtom(d: Pointer, name: String, onlyIfExists: Int): NativeLong
        fun XQueryPointer(d: Pointer, w: NativeLong, root: NativeLongByReference, child: NativeLongByReference, x: IntByReference, y: IntByReference, wx: IntByReference, wy: IntByReference, mask: IntByReference): Int
        fun XUngrabPointer(d: Pointer, time: NativeLong): Int
        fun XSendEvent(d: Pointer, w: NativeLong, propagate: Int, mask: NativeLong, event: Pointer): Int
        fun XFlush(d: Pointer): Int
        fun XQueryTree(d: Pointer, w: NativeLong, root: NativeLongByReference, parent: NativeLongByReference, kids: PointerByReference, n: IntByReference): Int
        fun XGetWindowProperty(d: Pointer, w: NativeLong, p: NativeLong, offset: NativeLong, length: NativeLong, delete: Int, type: NativeLong, actual: NativeLongByReference, format: IntByReference, n: NativeLongByReference, left: NativeLongByReference, data: PointerByReference): Int
        fun XFree(p: Pointer): Int
    }
}

/** Moves the window along with the mouse where the system does not do it itself. */
internal object MouseMove {
    fun start(window: Window): Boolean {
        val from = java.awt.MouseInfo.getPointerInfo()?.location ?: return false
        val at = window.location
        java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(object : java.awt.event.AWTEventListener {
            override fun eventDispatched(e: java.awt.AWTEvent) {
                if (e.id == java.awt.event.MouseEvent.MOUSE_RELEASED) java.awt.Toolkit.getDefaultToolkit().removeAWTEventListener(this)
                if (e.id == java.awt.event.MouseEvent.MOUSE_DRAGGED) java.awt.MouseInfo.getPointerInfo()?.location?.let { window.setLocation(at.x + it.x - from.x, at.y + it.y - from.y) }
            }
        }, java.awt.AWTEvent.MOUSE_EVENT_MASK or java.awt.AWTEvent.MOUSE_MOTION_EVENT_MASK)
        return true
    }
}
