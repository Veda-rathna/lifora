package com.lifora.app.ui.shell

import androidx.compose.ui.graphics.Color
import com.lifora.app.data.StateStore
import com.lifora.app.model.Choice
import com.lifora.app.ui.theme.Appearance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** The look and other choices travel with the data, and an update changes none. */
class SharedChoicesTest {
    private inner class Device(val name: String) {
        val prefs = UiPrefs(null)
        var arrived = 0
        val store = StateStore(File.createTempFile("device", ".json").apply { delete() }, CoroutineScope(Job().apply { cancel() })).apply { startEmpty() }
        val choices = SharedChoices(prefs, null, name) { arrived++ }
        fun compare(settled: Boolean = true) = repeat(2) { choices.compare(store, settled) }
        fun choose(key: String, v: String?) { prefs.set(key, v); compare() }
        fun said(id: String) = store.state.value.choices.find { it.id == id }?.value
    }
    /** What a sync does. */
    private fun sync(from: Device, to: Device) { val c = from.store.state.value.choices; to.store.update { it.copy(choices = c) }; to.compare() }

    private val a = Device("a"); private val b = Device("b")

    @Test fun `a look chosen on one device reaches the others, also back to the usual one`() {
        a.choose("look", "ocean"); a.choose("look.shade", "light"); a.choose("tiles", "home\tx\ty"); sync(a, b)
        assertEquals("ocean", b.prefs.get("look")); assertEquals("light", b.prefs.get("look.shade")); assertEquals("home\tx\ty", b.prefs.get("tiles")); assertEquals(1, b.arrived)
        b.choose("look", null); sync(b, a)
        assertNull(a.prefs.get("look")); assertEquals("light", a.prefs.get("look.shade"))
    }

    @Test fun `a colour made on the wheel reaches the others, worn and kept, and goes when it is taken away`() {
        Appearance.load(a.prefs); Appearance.keep(a.prefs, Color(0xFF00AA88)); Appearance.keep(a.prefs, Color(0xFFFF8800)); a.compare(); sync(a, b)
        Appearance.load(b.prefs); assertEquals("#ff8800", Appearance.accent?.id); assertEquals(listOf("#00aa88", "#ff8800"), Appearance.own.map { it.id })
        Appearance.remove(b.prefs, Appearance.accent!!); b.compare(); sync(b, a)
        Appearance.load(a.prefs); assertNull(Appearance.accent); assertEquals(listOf("#00aa88"), Appearance.own.map { it.id })
        Appearance.load(UiPrefs(null))
    }

    @Test fun `saved focus lengths travel although each device names them differently`() {
        a.choose(FocusStore.key("a") + ".saved", "20,45"); sync(a, b)
        assertEquals("20,45", b.prefs.get(FocusStore.key("b") + ".saved"))
    }

    @Test fun `an update changes no look that was chosen before, a later change does travel`() {
        b.prefs.set("look", "paper"); a.choose("look", "ocean"); sync(a, b)
        assertEquals("paper", b.prefs.get("look")); assertEquals("ocean", b.said("look"))
        a.choose("look", "flat"); sync(a, b)
        assertEquals("flat", b.prefs.get("look"))
        b.choose("look", "lines"); sync(b, a); assertEquals("lines", a.prefs.get("look"))
    }

    @Test fun `before Google Drive answered nothing old is sent, but a new choice is`() {
        b.prefs.set("look", "paper"); b.compare(settled = false); assertNull(b.said("look"))
        b.prefs.set("look", "lines"); b.compare(settled = false); assertEquals("lines", b.said("look"))
    }

    @Test fun `with the switch off a device has its own look, and takes the common one when it is on again`() {
        a.choose("look", "ocean"); sync(a, b)
        b.choices.join(false, b.store); b.choose("look", "paper"); assertEquals("ocean", b.said("look"))
        a.choose("look", "flat"); sync(a, b); assertEquals("paper", b.prefs.get("look"))
        b.choices.join(true, b.store); assertEquals("flat", b.prefs.get("look")); b.compare(); assertEquals("flat", b.said("look"))
    }

    @Test fun `when the data was erased or replaced the device keeps its look and says it again`() {
        a.choose("look", "ocean"); a.store.update { it.copy(choices = emptyList<Choice>()) }; a.compare()
        assertEquals("ocean", a.prefs.get("look")); assertEquals("ocean", a.said("look"))
    }
}
