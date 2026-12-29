package com.lifora.app.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.lifora.app.ui.theme.Lc

/*
 * What this phone can do for the glass of Glass.kt (phone/). The iPhone app has a file with the same names.
 */

val CAN_BLUR = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
/**
 * Bending and the lit rim are small shader programs (Android 13+). The phone is asked once whether it can compile one;
 * if not, the glass is blurred with a plain rim instead of crashing the app.
 */
internal val CAN_BEND: Boolean by lazy {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runCatching {
        RuntimeShader("uniform shader content; layout(color) uniform half4 tint; half4 main(float2 p) { return content.eval(p) * tint; }")
    }.isSuccess
}

/** True when the phone can blur what is behind a window (Android 12+, and not switched off by battery saver). */
@Composable
internal fun windowBlur(): Boolean {
    val ctx = LocalView.current.context
    return !Lc.flat && remember { CAN_BLUR && (ctx.getSystemService(android.content.Context.WINDOW_SERVICE) as? WindowManager)?.isCrossWindowBlurEnabled == true }
}

/** How something small is drawn half see-through: each line by itself, without a picture in between that would cut its edges. */
internal val FADE = CompositingStrategy.ModulateAlpha

/** Call inside a pop-up: blurs the page behind its window. [shown]: how much of the pop-up is there (0 to 1) while it comes or goes; the page behind gets dark and blurred with it. */
@Composable
fun BlurBehind(radius: Dp = 22.dp, shown: Float = 1f, @Suppress("UNUSED_PARAMETER") leaving: Boolean = false) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    val dark = remember(window) { window.attributes.dimAmount }
    SideEffect { if (window.attributes.dimAmount != dark * shown) window.setDimAmount(dark * shown) }
    if (!windowBlur()) return
    val px = with(LocalDensity.current) { (radius * shown).roundToPx() }
    SideEffect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = px }
        }
    }
}
