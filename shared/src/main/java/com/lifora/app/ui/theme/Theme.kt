package com.lifora.app.ui.theme

import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.compositeOver
import com.lifora.app.platform.ROW
import com.lifora.app.platform.TEXT_STEP
import com.lifora.app.platform.TOUCH
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.Dp
import com.lifora.app.platform.pageEdge
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Every colour of the app. The values here are the look "Glass" in the dark, Lifora's own: soft charcoal greys, white as the accent,
 * colour only for meaning (money in/out, overdue, warnings). The other looks are in Looks.kt. No emojis anywhere.
 */
@Immutable
data class LiforaColors(
    val bg: Color = Color(0xFF151517),
    val panel: Color = Color(0xFF1E1E21),
    val panel2: Color = Color(0xFF27272B),
    val panel3: Color = Color(0xFF303035),
    val ink: Color = Color(0xFFF2F2F3),
    val muted: Color = Color(0xFFA1A1A8),
    val faint: Color = Color(0xFF8A8A92),
    val line: Color = Color(0x12FFFFFF),
    val line2: Color = Color(0x21FFFFFF),
    val accent: Color = Color(0xFFF2F2F3),
    val onAccent: Color = Color(0xFF111113),
    val ok: Color = Color(0xFF5FCF97),
    val okBg: Color = Color(0x1A5FCF97),
    val warn: Color = Color(0xFFE8B350),
    val warnBg: Color = Color(0x1AE8B350),
    val bad: Color = Color(0xFFFF6B6F),
    val badBg: Color = Color(0x1AFF6B6B),
    val bar: Color = Color(0xF036363C),
    /** Painted glass for controls inside the page: light over whatever is behind. */
    val glass: Color = Color(0x1FFFFFFF),
    /** Content panels: plain, a touch lighter than the page. */
    val card: Color = Color(0xE61D1D20),
    /** Fill of text fields and boxes: quieter than a button. */
    val field: Color = Color(0x12FFFFFF),
    /** Tint of clear glass over a moving page (kept strong enough for white text on any row). */
    val glassClear: Color = Color(0x9E2A2A31),
    /** Solid stand-in for clear glass where the phone cannot blur. */
    val glassBar: Color = Color(0xFF2B2B31),
    /** The message pill: a little less clear than the bars, so its words stay easy to read over a list. */
    val glassMessage: Color = Color(0xD12B2B31),
    val rimHi: Color = Color(0x52FFFFFF),
    val rimLo: Color = Color(0x14FFFFFF),
    /** The chosen tab's pill. */
    val pill: Color = Color(0x2EFFFFFF),
    val sheet: Color = Color(0xFF222226),
    val sheetClear: Color = Color(0xD1222227),
    /** Two very soft lights behind the page (Modifier.ambient), or nothing on a plain one. */
    val glowA: Color = Color(0x3D5B6E9C),
    val glowB: Color = Color(0x297A6A9E),
    /** A light page with dark words. */
    val light: Boolean = false,
    /** Controls are plain shapes: nothing bends or blurs the page behind them. */
    val flat: Boolean = false,
    /** What thin lines and soft tints are made of ([wash]): white on a dark page, black on a light one. */
    val base: Color = Color.White,
    /** The light that falls on glass from above. */
    val gloss: Color = Color(0x12FFFFFF),
    /** An edge round cards; most looks have none. */
    val cardLine: Color = Color.Transparent,
    /** Laid over the page under the computer's side bar. */
    val side: Color = Color(0x40000000),
) {
    /**
     * Quiet words on glass: placeholders, tabs that are not chosen, counts, times on a tint. As grey as it can be and still
     * be read on the lightest piece of glass of this look, so a new look never has to think about it.
     */
    val quiet: Color by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val pages = listOf(bg, card.compositeOver(bg), glowA.compositeOver(bg), glowB.compositeOver(bg), sheet)
        val grounds = pages.flatMap { p -> listOf(glass, field, glassClear).map { gloss.compositeOver(it.compositeOver(p)) } } + glassBar + gloss.compositeOver(glassBar) + lerp(panel2, base, .14f) // the last: a pale event in the calendar
        (0..20).map { lerp(muted, ink, it / 20f) }.first { w -> w == ink || grounds.all { contrast(w, it) >= READABLE } }
    }

    /** The slices of a chart whose parts have no colour of their own, in this order: neighbours can be told apart by people who see colours differently too. */
    val slices: List<Color> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        (if (light) longArrayOf(0xFF257DE0, 0xFFF47230, 0xFF00B894, 0xFFF2A600, 0xFFEE7FAC, 0xFF6A4CE2) else longArrayOf(0xFF338CED, 0xFFE76624, 0xFF00A888, 0xFFD28E05, 0xFFE24D8B, 0xFF9887EF)).map { seen(Color(it)) }
    }

    /** A soft tint over whatever is behind. */
    fun wash(alpha: Float): Color = base.copy(alpha = alpha)
}

/** How far words must stand out from what is behind them (WCAG AA asks 4.5; a little more, for the light a real screen adds). */
const val READABLE = 4.6

val LocalLiforaColors = staticCompositionLocalOf { LiforaColors() }

/** Spacing steps (tokens.css --sp-*) and sizes. */
object Space {
    val xs = 4.dp; val sm = 8.dp; val md = 12.dp; val lg = 16.dp; val xl = 24.dp; val xxl = 32.dp; val tap = TOUCH; val row = ROW
    /** The room left and right of everything on a page: its title, its tabs and its cards all start here, so they line up. */
    val pageX: Dp @Composable @ReadOnlyComposable get() = pageEdge()
}


private val type = Typography(
    headlineLarge = TextStyle(fontFamily = Inter, fontSize = (28 - TEXT_STEP).sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp, lineHeight = (34 - TEXT_STEP).sp),
    headlineMedium = TextStyle(fontFamily = Inter, fontSize = (24 - TEXT_STEP).sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, lineHeight = (30 - TEXT_STEP).sp),
    titleLarge = TextStyle(fontFamily = Inter, fontSize = (22 - TEXT_STEP).sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, lineHeight = (28 - TEXT_STEP).sp),
    titleMedium = TextStyle(fontFamily = Inter, fontSize = (18 - TEXT_STEP).sp, fontWeight = FontWeight.SemiBold, lineHeight = (24 - TEXT_STEP).sp),
    titleSmall = TextStyle(fontFamily = Inter, fontSize = (15 - TEXT_STEP).sp, fontWeight = FontWeight.SemiBold, lineHeight = (20 - TEXT_STEP).sp),
    bodyLarge = TextStyle(fontFamily = Inter, fontSize = (16 - TEXT_STEP).sp, lineHeight = (22 - TEXT_STEP).sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontSize = (15 - TEXT_STEP).sp, lineHeight = (21 - TEXT_STEP).sp),
    bodySmall = TextStyle(fontFamily = Inter, fontSize = (13 - TEXT_STEP).sp, lineHeight = (18 - TEXT_STEP).sp),
    labelLarge = TextStyle(fontFamily = Inter, fontSize = (15 - TEXT_STEP).sp, fontWeight = FontWeight.Medium, lineHeight = (20 - TEXT_STEP).sp),
    labelMedium = TextStyle(fontFamily = Inter, fontSize = (13 - TEXT_STEP).sp, fontWeight = FontWeight.Medium, lineHeight = (18 - TEXT_STEP).sp),
    labelSmall = TextStyle(fontFamily = Inter, fontSize = (12 - TEXT_STEP).sp, fontWeight = FontWeight.Medium, lineHeight = (16 - TEXT_STEP).sp),
)

@Composable
fun LiforaTheme(clear: Boolean = false, content: @Composable () -> Unit) {
    val light = lightNow()
    val c = remember(Appearance.look, light, Appearance.accent, Appearance.gradient) { Appearance.colorsOn(light) }
    val scheme = remember(c) { scheme(c) }
    androidx.compose.runtime.CompositionLocalProvider(LocalLiforaColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = type, shapes = LiforaShapes) {
            androidx.compose.material3.Surface(color = if (clear) Color.Transparent else c.bg, contentColor = c.ink) { com.lifora.app.platform.ClickLook { if (clear) content() else SameSize(content) } }
        }
    }
}

private fun scheme(c: LiforaColors) = (if (c.light) lightColorScheme() else darkColorScheme()).copy(
        primary = c.accent, onPrimary = c.onAccent, secondary = c.panel3, onSecondary = c.ink,
        background = c.bg, onBackground = c.ink, surface = c.bg, onSurface = c.ink,
        surfaceVariant = c.panel2, onSurfaceVariant = c.muted, surfaceContainerLowest = c.bg, surfaceContainerLow = c.panel,
        surfaceContainer = c.panel, surfaceContainerHigh = c.panel2, surfaceContainerHighest = c.panel3,
        outline = c.line2, outlineVariant = c.line, error = c.bad, onError = c.bg, secondaryContainer = c.panel3, onSecondaryContainer = c.ink,
        primaryContainer = c.panel3, onPrimaryContainer = c.ink, inverseSurface = c.ink, inverseOnSurface = c.bg, scrim = Color(0x99000000), surfaceTint = c.accent,
)

/** The rim of a piece of glass: bright where the light falls (top left), almost gone, then a faint return light. */
fun glassRim(c: LiforaColors): Brush = Brush.linearGradient(0f to c.rimHi, .45f to c.rimLo, .75f to c.rimLo, 1f to if (c.flat) c.rimHi else c.rimHi.copy(alpha = c.rimHi.alpha * .55f))

/**
 * Painted glass for controls inside the page (buttons, fields, chips): a clear fill, lit from above, with a light rim.
 * Glass that bends the page behind it is Modifier.liquidGlass (components/Glass.kt).
 */
fun Modifier.glass(c: LiforaColors, shape: Shape = CircleShape, fill: Color = c.glass): Modifier =
    clip(shape).background(fill, shape)
        .background(Brush.verticalGradient(listOf(c.gloss, c.gloss.copy(alpha = 0f))), shape)
        .border(.8.dp, glassRim(c), shape)

/** Shortcut: `Lc.muted` etc. inside composables. */
val Lc: LiforaColors @Composable get() = LocalLiforaColors.current
