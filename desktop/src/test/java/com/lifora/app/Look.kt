package com.lifora.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull

/** What stands on the screen of a [Shot], read the way a screen reader does: the page, then each box over it. */
class Look(private val s: Shot) {
    private fun field(o: Any, name: String): Any {
        var c: Class<*>? = o.javaClass
        while (c != null) { val f = c.declaredFields.find { it.name == name }; if (f != null) return f.apply { isAccessible = true }.get(o); c = c.superclass }
        error("$name is not in ${o.javaClass}")
    }

    // ImageComposeScene keeps them to itself
    private fun owners(): List<SemanticsOwner> {
        val scene = field(s.scene, "scene")
        val all = listOf(field(scene, "mainOwner")) + (field(scene, "layers") as List<*>).map { field(it!!, "owner") }
        return all.map { o -> o.javaClass.methods.first { it.name.startsWith("getSemanticsOwner") }.apply { isAccessible = true }.invoke(o) as SemanticsOwner }
    }

    /** One thing that can be pressed. */
    data class Button(val name: String, val box: Rect, val layer: Int, val enabled: Boolean, val field: Boolean, val chosen: Boolean)

    private fun walk(n: SemanticsNode, f: (SemanticsNode) -> Unit) { f(n); n.children.forEach { walk(it, f) } }

    val layers: Int get() = s.onUi { owners().size - 1 }

    private fun nameOf(n: SemanticsNode): String {
        val c = n.config
        val own = c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty().ifEmpty { c.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty() }
        if (own.isNotEmpty()) return own
        return n.children.map(::nameOf).filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun buttons(): List<Button> = s.onUi {
        owners().flatMapIndexed { i, o ->
            val out = mutableListOf<Button>()
            walk(o.rootSemanticsNode) { n ->
                val c = n.config
                if (SemanticsActions.OnClick in c) out += Button(nameOf(n), n.boundsInWindow.let { Rect(it.left / s.scale, it.top / s.scale, it.right / s.scale, it.bottom / s.scale) }, i, SemanticsProperties.Disabled !in c, SemanticsActions.SetText in c, c.getOrNull(SemanticsProperties.Selected) == true)
            }
            out
        }
    }

    /** Every piece of what is in front, each word on its own; [f] runs on the app's thread. */
    fun pieces(f: (SemanticsNode) -> Unit) = s.onUi { walk(owners().last().unmergedRootSemanticsNode, f) }

    /** Everything in front that can be pressed or typed in, as a screen reader groups it. */
    fun controls(f: (SemanticsNode, String) -> Unit) = s.onUi { walk(owners().last().rootSemanticsNode) { n -> if (SemanticsActions.OnClick in n.config || SemanticsActions.SetText in n.config) f(n, nameOf(n)) } }

    /** Where [text] stands, the first time it is on the screen. */
    fun find(text: String): Rect? = s.onUi {
        var at: Rect? = null
        for (o in owners()) walk(o.rootSemanticsNode) { n -> if (at == null && n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }) at = n.boundsInWindow.let { Rect(it.left / s.scale, it.top / s.scale, it.right / s.scale, it.bottom / s.scale) } }
        at
    }

    /** Writes [text] into the field that has the keyboard; false when none has. */
    fun type(text: String): Boolean = s.onUi {
        var done = false
        for (o in owners()) walk(o.rootSemanticsNode) { n -> if (n.config.getOrNull(SemanticsProperties.Focused) == true) n.config.getOrNull(SemanticsActions.SetText)?.action?.let { done = it(androidx.compose.ui.text.AnnotatedString(text)) } }
        done
    }

    /** Every word on the screen, with what is chosen, ticked and open. */
    fun words(): List<String> = s.onUi {
        owners().flatMapIndexed { i, o ->
            val out = mutableListOf<String>()
            walk(o.rootSemanticsNode) { n ->
                val c = n.config
                for (t in c.getOrNull(SemanticsProperties.Text).orEmpty()) out += "$i ${t.text}"
                for (t in c.getOrNull(SemanticsProperties.ContentDescription).orEmpty()) out += "$i $t"
                listOfNotNull(c.getOrNull(SemanticsProperties.StateDescription), c.getOrNull(SemanticsProperties.Selected), c.getOrNull(SemanticsProperties.ToggleableState), c.getOrNull(SemanticsProperties.EditableText)?.text, c.getOrNull(SemanticsProperties.Focused)?.takeIf { it }?.let { "focus" }).forEach { out += "$i $it" }
            }
            out
        }
    }
}
