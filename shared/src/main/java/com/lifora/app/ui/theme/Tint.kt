package com.lifora.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/*
 * A main colour colours the whole app: page, cards, bars, boxes, lines and words. Each look keeps its own way of doing it: Flat is solid colour, Lines draws
 * its edges in it. On a gradient two lights stand behind the page, one in the colour itself and one in the colour beside it on the wheel.
 */

/** This look in the hue of [color]. A plain page has only its own colour to show it, so it takes more of it than one with lights behind it. A grey, black or white has no hue, so it leaves the page as it is. */
internal fun LiforaColors.tinted(look: Look, color: Color, gradient: Boolean): LiforaColors {
    val of = Hsv.of(color)
    // pale colours make a paler page; from a third of full strength on, all colours count the same
    val t = ((of.strength - .04f) / .3f).coerceIn(0f, 1f)
    if (t == 0f) return this
    fun Color.to(strength: Float, turn: Float = 0f) = dyed(of.hue + turn, strength * t)
    fun light(turn: Float, strength: Float, light: Float, alpha: Float) = Hsv(of.hue + turn, strength * t, light).color.copy(alpha = alpha)

    val c = if (light) copy(
        // darker green, amber and red: a coloured page is a little darker than a white one
        ok = Color(0xFF0D5F34), warn = Color(0xFF714700), bad = Color(0xFFA61A24),
    ) else copy(bad = Color(0xFFFF8C8F), muted = Color(0xFFA8A8AF), faint = Color(0xFF909098))
    val page = when {
        light && look == Look.FLAT -> c.copy(
            bg = Color(0xFFF4F4F6), panel = Color(0xFFE6E6EA), card = Color(0xFFE6E6EA), panel2 = Color(0xFFDADAE0), panel3 = Color(0xFFCCCCD4), sheet = Color(0xFFF4F4F6), sheetClear = Color(0xFFF4F4F6),
            glass = Color(0xFFD9D9DF), field = Color(0xFFDFDFE4), pill = Color(0xFFC4C4CE), glassClear = Color(0xFFDFDFE4), glassBar = Color(0xFFDFDFE4), glassMessage = Color(0xFFD9D9DF),
        )
        light && look == Look.LINES -> c.copy(bg = Color(0xFFF6F6F8), panel = Color(0xFFF6F6F8), glassClear = Color(0xFFF6F6F8), glassBar = Color(0xFFF6F6F8), glassMessage = Color(0xFFF6F6F8), sheet = Color(0xFFF6F6F8), sheetClear = Color(0xFFF6F6F8))
        // white cannot take a colour, and neither can black
        light -> c.copy(card = Color(0xF2FAFAFC))
        !gradient && look == Look.FLAT -> c.copy(bg = Color(0xFF17171A), panel = Color(0xFF252529), card = Color(0xFF252529), panel2 = Color(0xFF28282D), panel3 = Color(0xFF333339), sheet = Color(0xFF1B1B1F), sheetClear = Color(0xFF1B1B1F))
        !gradient && look == Look.LINES -> c.copy(bg = Color(0xFF151518), panel = Color(0xFF151518), glassClear = Color(0xFF151518), glassBar = Color(0xFF151518), glassMessage = Color(0xFF151518), sheet = Color(0xFF18181B), sheetClear = Color(0xFF18181B))
        !gradient -> c.copy(bg = Color(0xFF1A1A1D), card = Color(0xE6212125))
        look == Look.FLAT -> c.copy(bg = Color(0xFF121214), panel = Color(0xFF1F1F22), card = Color(0xFF1F1F22), panel2 = Color(0xFF242428), panel3 = Color(0xFF303035), sheet = Color(0xFF17171A), sheetClear = Color(0xFF17171A))
        else -> c
    }
    val s = if (light) .13f else if (!gradient) .6f else if (look == Look.FLAT) .44f else .4f
    return with(page) {
        copy(
            bg = bg.to(s), panel = panel.to(s), panel2 = panel2.to(s), panel3 = panel3.to(s), card = card.to(s), sheet = sheet.to(s), sheetClear = sheetClear.to(s), bar = bar.to(s),
            glassClear = glassClear.to(s), glassBar = glassBar.to(s), glassMessage = glassMessage.to(s),
            ink = ink.to(if (light) .6f else .06f), muted = muted.to(if (light) .5f else .26f), faint = faint.to(if (light) .45f else .3f),
            glass = glass.to(s), field = field.to(if (light && !flat) .8f else s), pill = pill.to(if (light) .8f.takeIf { pill.alpha < 1f } ?: .24f else if (flat && pill.alpha == 1f) s else .4f),
        ).let {
            when (look) {
                Look.LINES -> {
                    val edge = light(0f, if (light) .85f else .34f, if (light) .55f else 1f, 1f)
                    val by = if (light) 1f else .66f // on a dark page lines shine more
                    it.copy(cardLine = edge.copy(alpha = .5f * by), line = edge.copy(alpha = .22f * by), line2 = edge.copy(alpha = .5f * by), rimHi = edge.copy(alpha = .62f * by), rimLo = edge.copy(alpha = .62f * by), pill = edge.copy(alpha = .26f * by), base = edge)
                }
                Look.FLAT -> it.copy(base = light(0f, if (light) .8f else .1f, if (light) .25f else 1f, 1f))
                else -> it.copy(base = light(0f, if (light) .8f else .2f, if (light) .25f else 1f, 1f))
            }
        }.let { if (look == Look.LINES) it else it.copy(line = it.base.copy(alpha = line.alpha), line2 = it.base.copy(alpha = line2.alpha)) }.let {
            val (near, far) = beside(of.hue)
            // greys, so the lights are as strong in yellow as in blue
            it.copy(
                glowA = (if (light) Color(0x6BC2C2C2) else Color(0x6B5C5C5C)).to(if (light) .5f else .8f, near),
                glowB = (if (light) Color(0x5CC8C8C8) else Color(0x60585858)).to(if (light) .45f else .72f, far),
            )
        }
    }
}

/** How far the two lights of a gradient stand from [hue] on the wheel: teal goes to blue, purple to pink, orange to red, green to lime. */
private fun beside(hue: Float): Pair<Float, Float> = when (hue) { in 10f..150f -> 6f to -34f; in 150f..200f -> 10f to 40f; in 240f..320f -> -6f to 48f; else -> -4f to 32f }

/** [this] in another hue but exactly as light as before, so words stay as easy to read on it. Very light colours take less [strength] than asked. */
private fun Color.dyed(hue: Float, strength: Float): Color {
    val want = copy(alpha = 1f).luminance()
    fun search(at: (Float) -> Color, rising: Boolean): Color {
        var a = 0f; var b = 1f
        repeat(12) { val m = (a + b) / 2; if ((at(m).luminance() < want) == rising) a = m else b = m }
        return at((a + b) / 2)
    }
    val full = Hsv(hue, strength, 1f)
    val dyed = if (full.color.luminance() >= want) search({ full.copy(light = it).color }, true) else search({ full.copy(strength = strength * it).color }, false)
    return dyed.copy(alpha = alpha)
}
