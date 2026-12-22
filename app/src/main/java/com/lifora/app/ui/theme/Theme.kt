package com.lifora.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import com.lifora.app.R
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
 * Lifora's "Charcoal" look from the web app (src/glass.css, src/tokens.css): soft charcoal greys,
 * white as the accent, colour only for meaning (money in/out, overdue, warnings). No emojis anywhere.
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
    /** Two very soft lights behind the page (Modifier.ambient). */
    val glowA: Color = Color(0x3D5B6E9C),
    val glowB: Color = Color(0x297A6A9E),
)

val LocalLiforaColors = staticCompositionLocalOf { LiforaColors() }

/** Spacing steps (tokens.css --sp-*) and sizes. */
object Space { val xs = 4.dp; val sm = 8.dp; val md = 12.dp; val lg = 16.dp; val xl = 24.dp; val xxl = 32.dp; val pageX = 16.dp; val tap = 48.dp; val row = 56.dp }

/** Inter, the web app's font (variable: one file, every weight). */
@OptIn(ExperimentalTextApi::class)
private fun inter(w: Int) = Font(R.font.inter, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
val Inter = FontFamily(inter(400), inter(500), inter(600), inter(700))

private val type = Typography(
    headlineLarge = TextStyle(fontFamily = Inter, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = Inter, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = Inter, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = Inter, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Inter, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Inter, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun LiforaTheme(content: @Composable () -> Unit) {
    val c = LiforaColors()
    val scheme = darkColorScheme(
        primary = c.accent, onPrimary = c.onAccent, secondary = c.panel3, onSecondary = c.ink,
        background = c.bg, onBackground = c.ink, surface = c.bg, onSurface = c.ink,
        surfaceVariant = c.panel2, onSurfaceVariant = c.muted, surfaceContainerLowest = c.bg, surfaceContainerLow = c.panel,
        surfaceContainer = c.panel, surfaceContainerHigh = c.panel2, surfaceContainerHighest = c.panel3,
        outline = c.line2, outlineVariant = c.line, error = c.bad, onError = c.onAccent, secondaryContainer = c.panel3, onSecondaryContainer = c.ink,
        primaryContainer = c.panel3, onPrimaryContainer = c.ink, inverseSurface = c.ink, inverseOnSurface = c.onAccent, scrim = Color(0x99000000),
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalLiforaColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = type, shapes = shapes) {
            androidx.compose.material3.Surface(color = c.bg, contentColor = c.ink, content = content)
        }
    }
}

/** The rim of a piece of glass: bright where the light falls (top left), almost gone, then a faint return light. */
fun glassRim(c: LiforaColors): Brush = Brush.linearGradient(0f to c.rimHi, .45f to c.rimLo, .75f to c.rimLo, 1f to c.rimHi.copy(alpha = c.rimHi.alpha * .55f))

/**
 * Painted glass for controls inside the page (buttons, fields, chips): a clear fill, lit from above, with a light rim.
 * Glass that bends the page behind it is Modifier.liquidGlass (components/Glass.kt).
 */
fun Modifier.glass(c: LiforaColors, shape: Shape = CircleShape, fill: Color = c.glass): Modifier =
    clip(shape).background(fill, shape)
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = .07f), Color.Transparent)), shape)
        .border(.8.dp, glassRim(c), shape)

/** Shortcut: `Lc.muted` etc. inside composables. */
val Lc: LiforaColors @Composable get() = LocalLiforaColors.current
