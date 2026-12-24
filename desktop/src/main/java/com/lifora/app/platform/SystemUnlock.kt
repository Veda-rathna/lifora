package com.lifora.app.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.Guid
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** The computer's own way to ask who is there: Windows Hello (face, fingerprint or its PIN), or Touch ID and the password on a Mac. Linux has none for apps. */
object SystemUnlock {
    /** Its name for texts; null when this computer has none, or none that is set up. Known a moment after [look]. */
    var name: String? by mutableStateOf(null)
        internal set
    /** Tests set it, so that no question of the real computer opens. */
    internal var looked = false

    /** Asks the system once, away from the window: Windows takes a moment. */
    fun look() {
        if (looked || !IS_WINDOWS && !IS_MAC) return
        looked = true
        kotlin.concurrent.thread(isDaemon = true, name = "unlock") { name = runCatching { if (IS_WINDOWS) WindowsHello.name() else TouchId.name() }.getOrNull() }
    }

    /** Shows the system's question; [why] is what it is for. False also when it cannot be shown. */
    suspend fun ask(why: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { if (IS_WINDOWS) WindowsHello.ask(why) else if (IS_MAC) TouchId.ask(why) else false }.getOrDefault(false)
    }
}

/**
 * Windows.Security.Credentials.UI.UserConsentVerifier, called through its COM interfaces because Java has no other way to it. Each object is a pointer to a
 * table of functions; the numbers below are places in that table (0 to 2 are IUnknown, 3 to 5 IInspectable).
 */
internal object WindowsHello {
    private const val CLASS = "Windows.Security.Credentials.UI.UserConsentVerifier"
    private const val STATICS = "{AF4F3F91-564C-4DDC-B8B5-973447627C65}"
    private const val INTEROP = "{39E050C3-4E74-441A-8DC0-B81104DF949C}"
    private const val ASYNC_RESULT = "{FD596FFD-2318-558F-9DBE-D21DF43764A5}"
    private const val ASYNC_INFO = "{00000036-0000-0000-C000-000000000046}"

    @Suppress("FunctionName")
    private interface Combase : Library {
        fun RoInitialize(type: Int): Int
        fun RoUninitialize()
        fun RoGetActivationFactory(name: Pointer, iid: Pointer, out: PointerByReference): Int
        fun WindowsCreateString(s: WString, length: Int, out: PointerByReference): Int
        fun WindowsDeleteString(s: Pointer): Int
    }
    private val lib by lazy { Native.load("combase", Combase::class.java) }

    private fun ok(hr: Int) = check(hr >= 0) { "0x${hr.toString(16)}" }
    private fun Pointer.call(place: Int, vararg args: Any?): Int = Function.getFunction(getPointer(0).getPointer(place.toLong() * Native.POINTER_SIZE), Function.ALT_CONVENTION).invokeInt(arrayOf(this, *args))
    private fun Pointer.release() { call(2) }
    private fun iid(s: String): Pointer = Guid.GUID.fromString(s).apply { write() }.pointer.let { p -> Memory(16).apply { write(0, p.getByteArray(0, 16), 0, 16) } }

    private fun <T> text(s: String, use: (Pointer) -> T): T {
        val p = PointerByReference(); ok(lib.WindowsCreateString(WString(s), s.length, p))
        try { return use(p.value) } finally { lib.WindowsDeleteString(p.value) }
    }

    private fun <T> factory(iid: String, use: (Pointer) -> T): T {
        // 1 = many threads: nothing here needs a message loop
        val started = lib.RoInitialize(1) >= 0
        try {
            val out = PointerByReference()
            text(CLASS) { ok(lib.RoGetActivationFactory(it, iid(iid), out)) }
            try { return use(out.value) } finally { out.value.release() }
        } finally { if (started) lib.RoUninitialize() }
    }

    /** Waits for an IAsyncOperation whose answer is a number. */
    private fun answer(op: Pointer, seconds: Int): Int {
        val info = PointerByReference(); ok(op.call(0, iid(ASYNC_INFO), info))
        try {
            val status = IntByReference()
            val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds.toLong())
            while (true) {
                ok(info.value.call(7, status)) // get_Status: 0 = still going on, 1 = done
                if (status.value != 0) break
                if (System.nanoTime() > until) { info.value.call(9); error("no answer") }
                Thread.sleep(50)
            }
            check(status.value == 1)
            val result = IntByReference(); ok(op.call(8, result)) // GetResults
            return result.value
        } finally { info.value.release(); op.release() }
    }

    /** What Windows says about it: 0 = ready, others = no camera or reader and no PIN, not set up, turned off. */
    fun state(): Int = factory(STATICS) { f -> val op = PointerByReference(); ok(f.call(6, op)); answer(op.value, 10) }

    fun name(): String? = if (state() == 0) "Windows Hello" else null

    fun ask(why: String): Boolean = factory(INTEROP) { f ->
        val window = mainFrame?.let { Native.getWindowPointer(it) }
        val op = PointerByReference()
        text(why) { ok(f.call(6, window, it, iid(ASYNC_RESULT), op)) }
        answer(op.value, 300) == 0
    }
}

/** Apple's LocalAuthentication, called through the Objective-C runtime. It offers the Mac's password where there is no Touch ID. */
internal object TouchId {
    private const val OWNER = 2L // LAPolicyDeviceOwnerAuthentication
    private val objc by lazy { NativeLibrary.getInstance("objc") }
    private val send by lazy { objc.getFunction("objc_msgSend") }
    private fun cls(n: String): Pointer { NativeLibrary.getInstance("/System/Library/Frameworks/LocalAuthentication.framework/LocalAuthentication"); return objc.getFunction("objc_getClass").invokePointer(arrayOf(n)) }
    private fun sel(n: String): Pointer = objc.getFunction("sel_registerName").invokePointer(arrayOf(n))
    private fun Pointer.ptr(n: String, vararg a: Any?): Pointer? = send.invoke(Pointer::class.java, arrayOf(this, sel(n), *a)) as Pointer?
    private fun context(): Pointer = cls("LAContext").ptr("alloc")!!.ptr("init")!!
    private fun Pointer.can(): Boolean = (send.invoke(Byte::class.javaObjectType, arrayOf(this, sel("canEvaluatePolicy:error:"), OWNER, null)) as Byte).toInt() != 0

    fun name(): String? {
        val c = context()
        try {
            if (!c.can()) return null
            return if ((send.invoke(Long::class.javaObjectType, arrayOf(c, sel("biometryType"))) as Long) == 1L) "Touch ID" else "your Mac password"
        } finally { c.ptr("release") }
    }

    @Suppress("unused")
    private fun interface Reply : Callback { fun invoke(block: Pointer, ok: Byte, error: Pointer?) }

    fun ask(why: String): Boolean {
        val c = context()
        val done = CompletableFuture<Boolean>()
        val reply = Reply { _, ok, _ -> done.complete(ok.toInt() != 0) }
        try {
            // a block, as Apple's compiler lays it out: its kind, flags, the function to call, and a description with the size
            val about = Memory(16).apply { setLong(0, 0); setLong(8, 32) }
            val block = Memory(32).apply {
                setPointer(0, NativeLibrary.getInstance("System").getGlobalVariableAddress("_NSConcreteGlobalBlock"))
                setInt(8, 1 shl 28); setInt(12, 0)
                setPointer(16, com.sun.jna.CallbackReference.getFunctionPointer(reply)); setPointer(24, about)
            }
            val text = Memory(why.toByteArray().size + 1L).apply { setString(0, why, "UTF-8") }
            val said = cls("NSString").ptr("stringWithUTF8String:", text)
            c.ptr("evaluatePolicy:localizedReason:reply:", OWNER, said, block)
            val ok = runCatching { done.get(5, TimeUnit.MINUTES) }.getOrElse { c.ptr("invalidate"); false }
            // the system may still be reading them for a moment
            java.lang.ref.Reference.reachabilityFence(block); java.lang.ref.Reference.reachabilityFence(reply)
            return ok
        } finally { c.ptr("release") }
    }
}
