package com.lifora.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.narrowSide
import com.lifora.app.platform.screen

// Every phone shows the same page: a smaller one shows it smaller, not with less room. The rules are in docs/ARCHITECTURE.md, "The same on every phone".

/** The phone Lifora is drawn for. Wider ones, tablets and computers keep their own size. */
internal const val USUAL_PHONE = 390f
/** Never smaller than this, or it could no longer be read. */
private const val SMALLEST = .8f
/** Words set up to this much larger on the phone look like everybody's; beyond it they grow from there. */
private const val SAME_WORDS = 1.3f

/** How much smaller everything is on a screen [width] dp wide, whose shorter side is [side] dp. */
internal fun fitScale(width: Int, side: Int): Float = ((if (width < 600) width else side) / USUAL_PHONE).coerceIn(SMALLEST, 1f)

/** The size of the words for the one the person chose for the whole phone. Smaller words stay as chosen. */
internal fun fitWords(chosen: Float): Float = if (chosen <= SAME_WORDS) minOf(chosen, 1f) else chosen / SAME_WORDS

/** What [SameSize] made of the phone's own size ([density] and [words]): everything [scale] times as large, the words [fontScale]. */
class Fit(val density: Float, val words: Float, val scale: Float, val fontScale: Float)
val LocalFit = compositionLocalOf<Fit?> { null }

/**
 * Draws [content] as on the usual phone. [LiforaTheme] does it for the page. A window over the page (a dialog, a sheet, a menu)
 * starts with the phone's own size again, so its content goes into this too; inside another one it changes nothing.
 */
@Composable
fun SameSize(content: @Composable () -> Unit) {
    if (IS_COMPUTER) return content()
    val now = LocalDensity.current
    val outer = LocalFit.current
    if (outer != null && (now.density != outer.density || now.fontScale != outer.words)) return content()
    val fit = outer ?: Fit(now.density, now.fontScale, fitScale(screen().screenWidthDp, narrowSide()), fitWords(now.fontScale))
    CompositionLocalProvider(LocalFit provides fit, LocalDensity provides if (fit.scale == 1f && fit.fontScale == fit.words) now else Density(fit.density * fit.scale, fit.fontScale), content = content)
}
