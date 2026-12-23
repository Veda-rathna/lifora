package com.lifora.app.ui.theme

import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import com.lifora.app.R

/** Everything around the page that belongs to the phone: its clock and buttons get dark signs on a light look, and the window behind the page has the look's colour. */
fun ComponentActivity.dress(c: LiforaColors) {
    val bg = c.bg.toArgb()
    val bars = if (c.light) SystemBarStyle.light(bg, bg) else SystemBarStyle.dark(bg)
    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    window.setBackgroundDrawable(ColorDrawable(bg))
    // the picture Android shows while the app starts; it remembers this for the next start
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) splashScreen.setSplashScreenTheme(if (c.light) R.style.Theme_Lifora_Day else R.style.Theme_Lifora)
}

/** [dress] before the first page is drawn. */
fun ComponentActivity.dressNow() = dress(Appearance.colors(resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES))

/** [dress] again whenever the look changes. */
@Composable
fun ComponentActivity.KeepDressed() { val c = Lc; SideEffect { dress(c) } }
