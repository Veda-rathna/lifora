package com.lifora.app.ui.login

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import com.lifora.app.ui.components.move
import com.lifora.app.ui.components.risen
import com.lifora.app.ui.theme.LOGO_PETALS
import com.lifora.app.ui.theme.Lc

/** Lifora's sign, whose four petals open one after the other when it comes on the screen. */
@Composable
internal fun Bloom(size: Dp, modifier: Modifier = Modifier) {
    val ink = Lc.ink
    val petals = remember { LOGO_PETALS.map { PathParser().parsePathString(it).toPath() } }
    val time = remember { Animatable(if (risen) 1f else 0f) }
    LaunchedEffect(Unit) { time.animateTo(1f, move(tween(640, easing = LinearEasing))) }
    Spacer(modifier.size(size).drawBehind {
        val k = this.size.width / 24f
        withTransform({ scale(k, k, Offset.Zero) }) {
            for ((i, p) in petals.withIndex()) {
                val open = SPRING.transform(((time.value - i * .13f) / .6f).coerceIn(0f, 1f))
                if (open > 0f) withTransform({ rotate(-70f * (1f - open), MIDDLE); scale(open, open, MIDDLE) }) { drawPath(p, ink, style = LINE) }
            }
            drawCircle(ink, 1.15f * SPRING.transform((time.value / .4f).coerceIn(0f, 1f)), MIDDLE)
        }
    })
}

private val MIDDLE = Offset(12f, 12f)
private val LINE = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
/** Goes a little too far and comes back. */
private val SPRING = CubicBezierEasing(.3f, 1.4f, .6f, 1f)
