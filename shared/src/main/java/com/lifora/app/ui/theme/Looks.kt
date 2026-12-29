package com.lifora.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.systemDark
import com.lifora.app.ui.shell.UiPrefs

/*
 * The looks a person can choose from (Settings > Themes and colours; the pages call them themes). A look is only a set of LiforaColors, once dark and once
 * light: pages never ask which look is on, they take every colour from Lc. Shapes, sizes and places are the same in all of them. What makes one Lifora differ
 * from another is the main colour, which colours the whole app (Tint.kt), on a plain page or on a gradient.
 */

/** Grey until the person picks a main colour. [gradient]: the page behind it, until the person chooses one. */
enum class Look(val id: String, val label: String, val about: String, val gradient: Boolean = false) {
    GLASS("glass", "Glass", "Clear, shining buttons", gradient = true),
    FLAT("flat", "Flat", "Solid colour, no shine"),
    LINES("lines", "Lines", "Thin outlines, nothing filled"),
}

enum class Shade(val id: String, val label: String) { DARK("dark", "Dark"), LIGHT("light", "Light"), AUTO("auto", "Automatic") }

/**
 * A main colour: the main button, ticks, bars and, paler, the whole app. [dark] is drawn on dark pages, [light] on light ones. The ready ones are [entries]; one the person made ([of] with
 * "#3a7bd5") is the same on both, and [lookColors] makes it lighter or darker only where it could not be seen.
 */
data class Accent(val id: String, val label: String, val dark: Color, val light: Color = dark) {
    /** Made by the person on the colour wheel. */
    val own: Boolean get() = id.startsWith("#")

    companion object {
        val BLUE = Accent("blue", "Blue", Color(0xFF8AB8FF), Color(0xFF1F5FC4))
        val TEAL = Accent("teal", "Teal", Color(0xFF5ED6C8), Color(0xFF0B6F66))
        val GREEN = Accent("green", "Green", Color(0xFF7FD694), Color(0xFF23703A))
        val YELLOW = Accent("yellow", "Yellow", Color(0xFFF0C75E), Color(0xFF7D5700))
        val ORANGE = Accent("orange", "Orange", Color(0xFFFFA76B), Color(0xFFA6440F))
        val PINK = Accent("pink", "Pink", Color(0xFFFF9EC2), Color(0xFFB02A64))
        val PURPLE = Accent("purple", "Purple", Color(0xFFC0A6FF), Color(0xFF6A3FC0))
        val entries = listOf(BLUE, TEAL, GREEN, YELLOW, ORANGE, PINK, PURPLE)

        /** The main colour kept under [id]: a ready one, or one of the person's own. Null when it cannot be read. */
        fun of(id: String?): Accent? = entries.find { it.id == id } ?: id?.lowercase()?.takeIf { HEX.matches(it) }?.let { hex ->
            Color(0xFF000000 or hex.drop(1).toLong(16)).let { Accent(hex, Hsv.of(it).words(), it) }
        }
        fun of(color: Color): Accent = of("#" + (color.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0'))!!
        private val HEX = Regex("#[0-9a-f]{6}")
    }
}

/** A colour as the wheel sees it: [hue] 0..360 round it, [strength] 0..1 from the middle to the edge, [light] 0..1 on the slider. */
data class Hsv(val hue: Float, val strength: Float, val light: Float) {
    val color: Color get() = Color.hsv(((hue % 360f) + 360f) % 360f, strength.coerceIn(0f, 1f), light.coerceIn(0f, 1f))

    /** What a person would call it. */
    fun words(): String {
        if (light < .12f) return "Black"
        if (strength < .1f) return if (light > .93f) "White" else if (light > .7f) "Light grey" else if (light > .4f) "Grey" else "Dark grey"
        val name = NAMES.last { hue >= it.first }.second
        if (name == "orange" && light < .65f) return if (light < .4f) "Dark brown" else "Brown"
        return (if (light < .6f) "Dark $name" else if (strength < .5f) "Light $name" else name).replaceFirstChar { it.uppercase() }
    }

    companion object {
        private val NAMES = listOf(0f to "red", 10f to "orange", 43f to "yellow", 68f to "lime", 90f to "green", 160f to "teal", 185f to "sky blue", 208f to "blue", 250f to "purple", 290f to "pink", 345f to "red")

        fun of(c: Color): Hsv {
            val most = maxOf(c.red, c.green, c.blue); val span = most - minOf(c.red, c.green, c.blue)
            val hue = when {
                span < .0001f -> 0f
                most == c.red -> 60 * ((c.green - c.blue) / span)
                most == c.green -> 60 * ((c.blue - c.red) / span + 2)
                else -> 60 * ((c.red - c.green) / span + 4)
            }
            return Hsv(if (hue < 0) hue + 360 else hue, if (most == 0f) 0f else span / most, most)
        }
    }
}

/** What the person chose. Goes to the person's other devices (ui/shell/SharedChoices.kt) unless they want each to have its own. [load] runs before the first page is drawn. */
object Appearance {
    private const val LOOK = "look"
    private const val SHADE = "look.shade"
    private const val ACCENT = "look.accent"
    private const val OWN = "look.custom"
    private const val PAGE = "look.background"
    /** Everything about the look that is saved. */
    val KEYS = listOf(LOOK, SHADE, ACCENT, OWN, PAGE)
    /** The looks up to 3.11 (computer 1.9) that are gone: the one that is nearest, and their colour as the main colour. */
    private val GONE = mapOf(
        "paper" to (Look.FLAT to Accent.ORANGE), "ocean" to (Look.GLASS to Accent.TEAL), "aurora" to (Look.GLASS to Accent.PURPLE),
        "forest" to (Look.GLASS to Accent.GREEN), "sunset" to (Look.GLASS to Accent.ORANGE), "royal" to (Look.FLAT to Accent.BLUE),
    )
    /** So many colours of one's own fit in their row. */
    const val ROOM = 8

    var look by mutableStateOf(Look.GLASS); private set
    var shade by mutableStateOf(Shade.DARK); private set
    /** Null: none, the app is grey. */
    var accent by mutableStateOf<Accent?>(null); private set
    /** The colours the person made on the wheel, in the order they were made. */
    var own by mutableStateOf<List<Accent>>(emptyList()); private set

    /** Null: the person has not chosen, each look has its usual one. */
    private var page by mutableStateOf<Boolean?>(null)
    /** Behind the pages: true, soft lights in the main colour and the one beside it; false, one plain colour. */
    val gradient: Boolean get() = gradient(look)
    private fun gradient(of: Look) = page ?: of.gradient

    /** Without a saved look it is Glass: that is what everybody had who never chose. A new installation is given Flat ([com.lifora.app.ui.login.Setup]). */
    fun load(prefs: UiPrefs) {
        // also when it comes from another device that still has an older Lifora. A main colour the person had picked stays
        GONE[prefs.get(LOOK)]?.let { (near, color) -> set(prefs, near); if (Accent.of(prefs.get(ACCENT)) == null) setAccent(prefs, color) }
        page = when (prefs.get(PAGE)) { "gradient" -> true; "plain" -> false; else -> null }
        look = Look.entries.find { it.id == prefs.get(LOOK) } ?: Look.GLASS
        shade = Shade.entries.find { it.id == prefs.get(SHADE) } ?: Shade.DARK
        accent = Accent.of(prefs.get(ACCENT))
        val kept = prefs.get(OWN).orEmpty().split(",").mapNotNull { Accent.of(it.trim()) }
        own = (kept + listOfNotNull(accent)).filter { it.own }.distinct().take(ROOM)
    }
    fun set(prefs: UiPrefs, to: Look) { look = to; prefs.set(LOOK, to.id) }
    fun set(prefs: UiPrefs, to: Shade) { shade = to; prefs.set(SHADE, to.id.takeIf { to != Shade.DARK }) }
    fun setGradient(prefs: UiPrefs, to: Boolean) { page = to; prefs.set(PAGE, if (to) "gradient" else "plain") }
    fun setAccent(prefs: UiPrefs, to: Accent?) { accent = to; prefs.set(ACCENT, to?.id) }

    /** Keeps [color] as one of the person's own and wears it: in the place of [old], or as a new one at the end. */
    fun keep(prefs: UiPrefs, color: Color, old: Accent? = null) {
        val new = Accent.of(color)
        setOwn(prefs, if (old in own) own.map { if (it == old) new else it } else own + new)
        setAccent(prefs, new)
    }
    /** Takes [gone] away; the app is grey again if it was worn. Returns the way back. */
    fun remove(prefs: UiPrefs, gone: Accent): () -> Unit {
        val before = own; val worn = accent
        setOwn(prefs, own - gone)
        if (worn == gone) setAccent(prefs, null)
        return { setOwn(prefs, before); setAccent(prefs, worn) }
    }
    private fun setOwn(prefs: UiPrefs, to: List<Accent>) { own = to.distinct().take(ROOM); prefs.set(OWN, own.joinToString(",") { it.id }.ifEmpty { null }) }

    fun isLight(systemDark: Boolean) = when (shade) { Shade.DARK -> false; Shade.LIGHT -> true; Shade.AUTO -> !systemDark }
    fun colors(systemDark: Boolean): LiforaColors = colorsOn(isLight(systemDark))
    /** The colours as they are now, or with another main colour or look, for showing what a choice would do. */
    fun colorsOn(light: Boolean, accent: Accent? = this.accent, look: Look = this.look): LiforaColors = lookColors(look, light, accent, gradient(look))
}

/** The always-on timer: the dark side of the person's look on a black page. */
@Composable
fun calmColors(): LiforaColors = androidx.compose.runtime.remember(Appearance.look, Appearance.accent, Appearance.gradient) { Appearance.colorsOn(false).copy(bg = Color.Black) }

/** True when the page is light now. "Automatic" follows the device. */
@Composable
fun lightNow(): Boolean = Appearance.isLight(systemDark())

/** The colours of [look]. Every pair is checked for easy reading in LooksTest. */
fun lookColors(look: Look, light: Boolean, accent: Accent? = null, gradient: Boolean = look.gradient): LiforaColors {
    val c = if (light) lightLook(look) else darkLook(look)
    val color = accent?.let { if (light) it.light else it.dark }
    val page = if (color == null) c else c.tinted(look, color, gradient)
    val lit = if (gradient) page else page.copy(glowA = Color.Transparent, glowB = Color.Transparent)
    return if (color == null) lit else lit.wearing(color)
}

/** The look with any colour at all as its main colour: moved towards white on a dark page, or black on a light one, until it is seen everywhere; the words on it are the ones that can be read. */
private fun LiforaColors.wearing(color: Color): LiforaColors {
    val pages = listOf(bg, glowA.over(bg), glowB.over(bg))
    val grounds = pages + pages.map { card.over(it) } + listOf(panel, sheet, glassBar, field.over(sheet), glass.over(card.over(bg)))
    val seen = (0..50).map { lerp(color, if (light) Color.Black else Color.White, it / 50f) }.first { w -> grounds.all { contrast(w, it) >= 3.05f } }
    return copy(accent = seen, onAccent = listOf(Color.White, Color(0xFF111113), Color.Black).first { contrast(it, seen) >= 4.5f })
}

private fun darkLook(look: Look): LiforaColors = when (look) {
    Look.GLASS -> LiforaColors()
    Look.FLAT -> LiforaColors(
        bg = Color.Black, panel = Color(0xFF131315), panel2 = Color(0xFF1F1F22), panel3 = Color(0xFF2C2C30), card = Color(0xFF131315),
        glass = Color(0xFF2A2A2E), field = Color(0xFF242428), pill = Color(0xFF414148), glassClear = Color(0xFF232327), glassBar = Color(0xFF1B1B1E), glassMessage = Color(0xFF2C2C30),
        sheet = Color(0xFF161618), sheetClear = Color(0xFF161618),
    ).flat(rim = 0f)
    Look.LINES -> LiforaColors(
        bg = Color(0xFF0C0C0E), panel = Color(0xFF0C0C0E), panel2 = Color(0xFF1A1A1D), panel3 = Color(0xFF29292D), card = Color.Transparent, cardLine = Color(0x2EFFFFFF),
        line = Color(0x1FFFFFFF), line2 = Color(0x3DFFFFFF),
        glass = Color.Transparent, field = Color.Transparent, pill = Color(0x29FFFFFF), glassClear = Color(0xFF0C0C0E), glassBar = Color(0xFF0C0C0E), glassMessage = Color(0xFF0C0C0E),
        sheet = Color(0xFF111113), sheetClear = Color(0xFF111113),
    ).flat(rim = .34f)
}

/** What every light look has in common: dark words, darker green, amber and red, shadows instead of light in the lines. */
private val DAY = LiforaColors(
    light = true, bg = Color(0xFFEEEFF3), panel = Color(0xFFFAFAFC), panel2 = Color(0xFFE6E7EC), panel3 = Color(0xFFD9DAE1), card = Color(0xF2FFFFFF),
    ink = Color(0xFF17181C), muted = Color(0xFF565861), faint = Color(0xFF666872), accent = Color(0xFF1D1E23), onAccent = Color.White,
    base = Color.Black, line = Color(0x14000000), line2 = Color(0x29000000),
    ok = Color(0xFF14703F), okBg = Color(0x1F14703F), warn = Color(0xFF815200), warnBg = Color(0x1F9A6200), bad = Color(0xFFB9212B), badBg = Color(0x17B9212B),
    bar = Color(0xF0FFFFFF), glass = Color(0xB8FFFFFF), field = Color(0x0D000000), gloss = Color(0x40FFFFFF),
    glassClear = Color(0xB3FAFAFD), glassBar = Color(0xFFFAFAFC), glassMessage = Color(0xE6FAFAFD), rimHi = Color(0x29000000), rimLo = Color(0x12000000), pill = Color(0x1F1D2433),
    sheet = Color(0xFFF7F7FA), sheetClear = Color(0xE6F7F7FA), glowA = Color(0x3D9DB4E8), glowB = Color(0x33C3A9E6), side = Color(0x0A000000),
)

private fun lightLook(look: Look): LiforaColors = when (look) {
    Look.GLASS -> DAY
    Look.FLAT -> DAY.copy(
        bg = Color.White, panel = Color(0xFFF4F4F6), panel2 = Color(0xFFE9E9ED), panel3 = Color(0xFFDCDCE1), card = Color(0xFFF4F4F6),
        glass = Color(0xFFE7E7EB), field = Color(0xFFECECF0), pill = Color(0xFFD5D5DC), glassClear = Color(0xFFECECF0), glassBar = Color(0xFFECECF0), glassMessage = Color(0xFFE2E2E7),
        sheet = Color.White, sheetClear = Color.White,
    ).flat(rim = 0f)
    Look.LINES -> DAY.copy(
        bg = Color(0xFFFCFCFD), panel = Color(0xFFFCFCFD), panel2 = Color(0xFFEEEEF1), panel3 = Color(0xFFDFDFE4), card = Color.Transparent, cardLine = Color(0x33000000),
        line = Color(0x1F000000), line2 = Color(0x42000000),
        glass = Color.Transparent, field = Color.Transparent, pill = Color(0x1A000000), glassClear = Color(0xFFFCFCFD), glassBar = Color(0xFFFCFCFD), glassMessage = Color(0xFFFCFCFD),
        sheet = Color(0xFFFCFCFD), sheetClear = Color(0xFFFCFCFD),
    ).flat(rim = .42f)
}

/** No shine and no bending: one even edge of [rim] strength round every control. */
private fun LiforaColors.flat(rim: Float) = copy(flat = true, gloss = Color.Transparent, rimHi = base.copy(alpha = rim), rimLo = base.copy(alpha = rim))

/** The face of a card in the current look, already cut to [shape]: its fill, and in the look "Lines" its edge. */
fun Modifier.cardFace(c: LiforaColors, shape: Shape, fill: Color = c.card): Modifier =
    background(fill, shape).then(if (c.cardLine.alpha > 0f) Modifier.border(1.dp, c.cardLine, shape) else Modifier)

/** Contrast of two solid colours as the accessibility rules count it: 4.5 for words, 3 for signs. */
fun contrast(a: Color, b: Color): Float { val x = a.luminance() + .05f; val y = b.luminance() + .05f; return if (x > y) x / y else y / x }

/** A colour the person gave something (a habit, a category). They were chosen for dark pages, so on a light one a pale colour gets darker until it is seen. */
fun LiforaColors.seen(color: Color): Color {
    if (!light) return color
    var c = color
    repeat(12) { if (contrast(c, panel) >= 2.6f) return c; c = lerp(c, Color.Black, .1f) }
    return c
}

/** [this] as it looks over [below], for measuring. */
internal fun Color.over(below: Color) = compositeOver(below)
