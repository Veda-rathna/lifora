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
 * The looks a person can choose from (Settings > Look and colours). A look is only a set of LiforaColors, once dark and once light: pages never ask
 * which look is on, they take every colour from Lc. Shapes, sizes and places are the same in all of them.
 */

/** [plain]: grey until the person picks a main colour, which then colours the whole app (Tint.kt). The others have their own colours; there a main colour is for buttons, ticks and bars. */
enum class Look(val id: String, val label: String, val about: String, val plain: Boolean = false) {
    GLASS("glass", "Glass", "Soft light, clear buttons", plain = true),
    FLAT("flat", "Flat", "Solid colour, no shine", plain = true),
    LINES("lines", "Lines", "Thin outlines, nothing filled", plain = true),
    PAPER("paper", "Paper", "Warm, like a notebook"),
    OCEAN("ocean", "Ocean", "Blue and teal"),
    AURORA("aurora", "Aurora", "Violet and pink light"),
    FOREST("forest", "Forest", "Deep green and lime"),
    SUNSET("sunset", "Sunset", "Red and orange light"),
    ROYAL("royal", "Royal", "Navy blue with gold"),
}

enum class Shade(val id: String, val label: String) { DARK("dark", "Dark"), LIGHT("light", "Light"), AUTO("auto", "Automatic") }

/**
 * A main colour: the main button, ticks, bars, and in the plain looks the whole app. [dark] is drawn on dark pages, [light] on light ones. The ready ones are [entries]; one the person made ([of] with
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
    /** Everything about the look that is saved. */
    val KEYS = listOf(LOOK, SHADE, ACCENT, OWN)
    /** So many colours of one's own fit in their row. */
    const val ROOM = 8

    var look by mutableStateOf(Look.GLASS); private set
    var shade by mutableStateOf(Shade.DARK); private set
    /** Null: the look's own. */
    var accent by mutableStateOf<Accent?>(null); private set
    /** The colours the person made on the wheel, in the order they were made. */
    var own by mutableStateOf<List<Accent>>(emptyList()); private set

    fun load(prefs: UiPrefs) {
        look = Look.entries.find { it.id == prefs.get(LOOK) } ?: Look.GLASS
        shade = Shade.entries.find { it.id == prefs.get(SHADE) } ?: Shade.DARK
        accent = Accent.of(prefs.get(ACCENT))
        val kept = prefs.get(OWN).orEmpty().split(",").mapNotNull { Accent.of(it.trim()) }
        own = (kept + listOfNotNull(accent)).filter { it.own }.distinct().take(ROOM)
    }
    fun set(prefs: UiPrefs, to: Look) { look = to; prefs.set(LOOK, to.id.takeIf { to != Look.GLASS }) }
    fun set(prefs: UiPrefs, to: Shade) { shade = to; prefs.set(SHADE, to.id.takeIf { to != Shade.DARK }) }
    fun setAccent(prefs: UiPrefs, to: Accent?) { accent = to; prefs.set(ACCENT, to?.id) }

    /** Keeps [color] as one of the person's own and wears it: in the place of [old], or as a new one at the end. */
    fun keep(prefs: UiPrefs, color: Color, old: Accent? = null) {
        val new = Accent.of(color)
        setOwn(prefs, if (old in own) own.map { if (it == old) new else it } else own + new)
        setAccent(prefs, new)
    }
    /** Takes [gone] away; the look's own colour comes back if it was worn. Returns the way back. */
    fun remove(prefs: UiPrefs, gone: Accent): () -> Unit {
        val before = own; val worn = accent
        setOwn(prefs, own - gone)
        if (worn == gone) setAccent(prefs, null)
        return { setOwn(prefs, before); setAccent(prefs, worn) }
    }
    private fun setOwn(prefs: UiPrefs, to: List<Accent>) { own = to.distinct().take(ROOM); prefs.set(OWN, own.joinToString(",") { it.id }.ifEmpty { null }) }

    fun isLight(systemDark: Boolean) = when (shade) { Shade.DARK -> false; Shade.LIGHT -> true; Shade.AUTO -> !systemDark }
    fun colors(systemDark: Boolean): LiforaColors = lookColors(look, isLight(systemDark), accent)
}

/** True when the page is light now. "Automatic" follows the device. */
@Composable
fun lightNow(): Boolean = Appearance.isLight(systemDark())

/** The colours of [look]. Every pair is checked for easy reading in LooksTest. */
fun lookColors(look: Look, light: Boolean, accent: Accent? = null): LiforaColors {
    val c = if (light) lightLook(look) else darkLook(look)
    if (accent == null) return c
    val color = if (light) accent.light else accent.dark
    return (if (look.plain) c.tinted(look, color) else c).wearing(color)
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
        sheet = Color(0xFF161618), sheetClear = Color(0xFF161618), glowA = Color.Transparent, glowB = Color.Transparent,
    ).flat(rim = 0f)
    Look.LINES -> LiforaColors(
        bg = Color(0xFF0C0C0E), panel = Color(0xFF0C0C0E), panel2 = Color(0xFF1A1A1D), panel3 = Color(0xFF29292D), card = Color.Transparent, cardLine = Color(0x2EFFFFFF),
        line = Color(0x1FFFFFFF), line2 = Color(0x3DFFFFFF),
        glass = Color.Transparent, field = Color.Transparent, pill = Color(0x29FFFFFF), glassClear = Color(0xFF0C0C0E), glassBar = Color(0xFF0C0C0E), glassMessage = Color(0xFF0C0C0E),
        sheet = Color(0xFF111113), sheetClear = Color(0xFF111113), glowA = Color.Transparent, glowB = Color.Transparent,
    ).flat(rim = .34f)
    Look.PAPER -> LiforaColors(
        bg = Color(0xFF1C1814), panel = Color(0xFF26211B), panel2 = Color(0xFF312A22), panel3 = Color(0xFF3E352B), card = Color(0xFF26211B),
        ink = Color(0xFFF3EADB), muted = Color(0xFFB9AC98), faint = Color(0xFFA0937F), accent = Color(0xFFE8A06F), onAccent = Color(0xFF24150A),
        base = Color(0xFFFFEBD0), line = Color(0x17FFEBD0), line2 = Color(0x29FFEBD0),
        glass = Color(0xFF393127), field = Color(0xFF302920), pill = Color(0xFF51463A), glassClear = Color(0xFF322B23), glassBar = Color(0xFF322B23), glassMessage = Color(0xFF3E352B),
        sheet = Color(0xFF1F1A15), sheetClear = Color(0xFF1F1A15), glowA = Color.Transparent, glowB = Color.Transparent,
    ).flat(rim = .10f)
    Look.OCEAN -> LiforaColors(
        bg = Color(0xFF07161F), panel = Color(0xFF0F222E), panel2 = Color(0xFF17303E), panel3 = Color(0xFF214050), card = Color(0xC7112735),
        ink = Color(0xFFEAF6FA), muted = Color(0xFF9DB9C5), faint = Color(0xFF85A3B0), accent = Color(0xFF5FD9D0), onAccent = Color(0xFF04211F), bad = Color(0xFFFF8C8F),
        glass = Color(0x24A8E6FF), field = Color(0x17A8E6FF), pill = Color(0x3896E4F5), glassClear = Color(0x9E143242), glassBar = Color(0xFF163140), glassMessage = Color(0xD1163140),
        sheet = Color(0xFF0A1B25), sheetClear = Color(0xD90A1B25), glowA = Color(0x6B0F7F96), glowB = Color(0x6B1B55A8),
    )
    Look.AURORA -> LiforaColors(
        bg = Color(0xFF120D1F), panel = Color(0xFF1D1730), panel2 = Color(0xFF2A2142), panel3 = Color(0xFF392D57), card = Color(0xB81F1833),
        ink = Color(0xFFF5F0FC), muted = Color(0xFFB9ADCF), faint = Color(0xFFA295BC), accent = Color(0xFFF2A3D8), onAccent = Color(0xFF2C0A22), bad = Color(0xFFFF8C8F),
        glass = Color(0x29E3C8FF), field = Color(0x1AE3C8FF), pill = Color(0x3DE8C6FF), glassClear = Color(0x9E2C2147), glassBar = Color(0xFF2C2147), glassMessage = Color(0xD12C2147),
        sheet = Color(0xFF211A36), sheetClear = Color(0xD1211A36), glowA = Color(0x7A7A3BD0), glowB = Color(0x6BB8327F),
    )
    Look.FOREST -> LiforaColors(
        bg = Color(0xFF0A1A10), panel = Color(0xFF13281A), panel2 = Color(0xFF1C3625), panel3 = Color(0xFF274632), card = Color(0xD9152C1D),
        ink = Color(0xFFEFF7E9), muted = Color(0xFFA6BFA6), faint = Color(0xFF8CA78D), accent = Color(0xFFC3E36B), onAccent = Color(0xFF16220A), bad = Color(0xFFFF9490),
        glass = Color(0x24D2F5B0), field = Color(0x17D2F5B0), pill = Color(0x2EC3E36B), glassClear = Color(0x9E1B3A26), glassBar = Color(0xFF1B3825), glassMessage = Color(0xD11B3825),
        base = Color(0xFFE6FFD9), line = Color(0x17E6FFD9), line2 = Color(0x29E6FFD9),
        sheet = Color(0xFF102317), sheetClear = Color(0xD9102317), glowA = Color(0x662B7F37), glowB = Color(0x576E7A1B),
    )
    Look.SUNSET -> LiforaColors(
        bg = Color(0xFF210D10), panel = Color(0xFF321719), panel2 = Color(0xFF442123), panel3 = Color(0xFF572D2E), card = Color(0xC7371A1B),
        ink = Color(0xFFFFF1E8), muted = Color(0xFFD3ADA2), faint = Color(0xFFBC958B), accent = Color(0xFFFFB25C), onAccent = Color(0xFF2B1203), bad = Color(0xFFFF9C9C),
        glass = Color(0x24FFD2B0), field = Color(0x17FFD2B0), pill = Color(0x33FFB98A), glassClear = Color(0x9E4A2222), glassBar = Color(0xFF452021), glassMessage = Color(0xD1452021),
        base = Color(0xFFFFE6D6), line = Color(0x17FFE6D6), line2 = Color(0x29FFE6D6),
        sheet = Color(0xFF2C1315), sheetClear = Color(0xD92C1315), glowA = Color(0x7AC2481A), glowB = Color(0x6BA81E4C),
    )
    Look.ROYAL -> LiforaColors(
        bg = Color(0xFF0B1236), panel = Color(0xFF141D4A), panel2 = Color(0xFF1D285C), panel3 = Color(0xFF293670), card = Color(0xFF141D4A), cardLine = Color(0x3DE9C46A),
        ink = Color(0xFFF6F1E2), muted = Color(0xFFB3BAD9), faint = Color(0xFF9AA3C9), accent = Color(0xFFE9C46A), onAccent = Color(0xFF221803), bad = Color(0xFFFF9296),
        base = Color(0xFFFFE9B8), line = Color(0x1FFFE9B8), line2 = Color(0x38FFE9B8),
        glass = Color(0xFF25316A), field = Color(0xFF1C2659), pill = Color(0xFF3A4785), glassClear = Color(0xFF1A2458), glassBar = Color(0xFF1A2458), glassMessage = Color(0xFF25316A),
        sheet = Color(0xFF0F1740), sheetClear = Color(0xFF0F1740), glowA = Color.Transparent, glowB = Color.Transparent,
    ).flat(rim = .3f)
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
        sheet = Color.White, sheetClear = Color.White, glowA = Color.Transparent, glowB = Color.Transparent,
    ).flat(rim = 0f)
    Look.LINES -> DAY.copy(
        bg = Color(0xFFFCFCFD), panel = Color(0xFFFCFCFD), panel2 = Color(0xFFEEEEF1), panel3 = Color(0xFFDFDFE4), card = Color.Transparent, cardLine = Color(0x33000000),
        line = Color(0x1F000000), line2 = Color(0x42000000),
        glass = Color.Transparent, field = Color.Transparent, pill = Color(0x1A000000), glassClear = Color(0xFFFCFCFD), glassBar = Color(0xFFFCFCFD), glassMessage = Color(0xFFFCFCFD),
        sheet = Color(0xFFFCFCFD), sheetClear = Color(0xFFFCFCFD), glowA = Color.Transparent, glowB = Color.Transparent,
    ).flat(rim = .42f)
    Look.PAPER -> DAY.copy(
        bg = Color(0xFFF4ECDD), panel = Color(0xFFFCF7EC), panel2 = Color(0xFFEBE0CB), panel3 = Color(0xFFDDCFB5), card = Color(0xFFFCF7EC),
        ink = Color(0xFF2B2118), muted = Color(0xFF62533F), faint = Color(0xFF6D5D48), accent = Color(0xFF9A4420), onAccent = Color(0xFFFFF9EF),
        base = Color(0xFF3A2408), line = Color(0x1F3A2408), line2 = Color(0x383A2408),
        glass = Color(0xFFEADFC9), field = Color(0xFFF0E7D5), pill = Color(0xFFDCCDB0), glassClear = Color(0xFFFBF5E8), glassBar = Color(0xFFFBF5E8), glassMessage = Color(0xFFFBF5E8),
        sheet = Color(0xFFF4ECDD), sheetClear = Color(0xFFF4ECDD), glowA = Color.Transparent, glowB = Color.Transparent,
    ).flat(rim = .14f)
    Look.OCEAN -> DAY.copy(
        bg = Color(0xFFE3F0F5), panel = Color(0xFFF6FBFD), panel2 = Color(0xFFD5E6ED), panel3 = Color(0xFFC3D9E2),
        ink = Color(0xFF0B2230), muted = Color(0xFF42606F), faint = Color(0xFF4F6B79), accent = Color(0xFF0B6B78), ok = Color(0xFF0D5F34), warn = Color(0xFF714700), bad = Color(0xFFA61A24),
        glassClear = Color(0xB3F1FAFD), glassBar = Color(0xFFF1FAFD), glassMessage = Color(0xE6F1FAFD), pill = Color(0x2E0B6B78), field = Color(0x120B5066),
        sheet = Color(0xFFF1F8FB), sheetClear = Color(0xE6F1F8FB), glowA = Color(0x6B6FD0DC), glowB = Color(0x5C86B4F0),
    )
    Look.AURORA -> DAY.copy(
        bg = Color(0xFFF1EBF8), panel = Color(0xFFFCFAFE), panel2 = Color(0xFFE6DCF1), panel3 = Color(0xFFD8CAE8),
        ink = Color(0xFF20152F), muted = Color(0xFF5B4D70), faint = Color(0xFF65577A), accent = Color(0xFF9A2C80), ok = Color(0xFF0D5F34), warn = Color(0xFF714700), bad = Color(0xFFA61A24),
        glassClear = Color(0xB3FBF6FE), glassBar = Color(0xFFFBF6FE), glassMessage = Color(0xE6FBF6FE), pill = Color(0x2E7A3BB0), field = Color(0x125A2A90),
        sheet = Color(0xFFF9F5FD), sheetClear = Color(0xE6F9F5FD), glowA = Color(0x66C59BF5), glowB = Color(0x5CF5A3CF),
    )
    Look.FOREST -> DAY.copy(
        bg = Color(0xFFE2EEDB), panel = Color(0xFFF7FBF3), panel2 = Color(0xFFD3E3CA), panel3 = Color(0xFFC1D5B7), card = Color(0xF2FAFDF6),
        ink = Color(0xFF13261A), muted = Color(0xFF465E4A), faint = Color(0xFF526A56), accent = Color(0xFF2C6A2E), ok = Color(0xFF0D5F34), warn = Color(0xFF6E4600), bad = Color(0xFFA61A24),
        base = Color(0xFF0E2A12), line = Color(0x1A0E2A12), line2 = Color(0x330E2A12),
        glassClear = Color(0xB3F3FAEE), glassBar = Color(0xFFF3FAEE), glassMessage = Color(0xE6F3FAEE), pill = Color(0x332C6A2E), field = Color(0x142A5A20),
        sheet = Color(0xFFF1F7EC), sheetClear = Color(0xE6F1F7EC), glowA = Color(0x6B8CCB7E), glowB = Color(0x5CDDE27A),
    )
    Look.SUNSET -> DAY.copy(
        bg = Color(0xFFFCE8DC), panel = Color(0xFFFFFAF6), panel2 = Color(0xFFF6D9C8), panel3 = Color(0xFFEBC6B2), card = Color(0xF2FFFBF8),
        ink = Color(0xFF33140F), muted = Color(0xFF72483C), faint = Color(0xFF7C5347), accent = Color(0xFFB0361A), ok = Color(0xFF0D5F34), warn = Color(0xFF714700), bad = Color(0xFFA0141F),
        base = Color(0xFF4A1608), line = Color(0x1A4A1608), line2 = Color(0x334A1608),
        glassClear = Color(0xB3FFF6F0), glassBar = Color(0xFFFFF6F0), glassMessage = Color(0xE6FFF6F0), pill = Color(0x33C24A1E), field = Color(0x14903010),
        sheet = Color(0xFFFFF4EC), sheetClear = Color(0xE6FFF4EC), glowA = Color(0x6BFFB866), glowB = Color(0x5CFF9A9A),
    )
    Look.ROYAL -> DAY.copy(
        bg = Color(0xFFDFE5F8), panel = Color(0xFFF7F9FF), panel2 = Color(0xFFCFD8F2), panel3 = Color(0xFFBCC8E8), card = Color(0xFFF7F9FF), cardLine = Color(0x66A87A14),
        ink = Color(0xFF111A48), muted = Color(0xFF48527E), faint = Color(0xFF545E8A), accent = Color(0xFF1E2C7C), onAccent = Color(0xFFFFE7A8), ok = Color(0xFF0D5F34), warn = Color(0xFF714700), bad = Color(0xFFA61A24),
        base = Color(0xFF6B4A00), line = Color(0x246B4A00), line2 = Color(0x426B4A00),
        glass = Color(0xFFCFD8F4), field = Color(0xFFE6EBFA), pill = Color(0xFFBECAF0), glassClear = Color(0xFFF1F4FE), glassBar = Color(0xFFF1F4FE), glassMessage = Color(0xFFF1F4FE),
        sheet = Color(0xFFE9EEFB), sheetClear = Color(0xFFE9EEFB), glowA = Color.Transparent, glowB = Color.Transparent,
    ).flat(rim = .3f)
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
