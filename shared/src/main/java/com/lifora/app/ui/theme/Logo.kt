package com.lifora.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The four petals, on a square of 24. */
internal val LOGO_PETALS = listOf(
    "M12 11C8.5 9.5 8.5 4.5 12 3C15.5 4.5 15.5 9.5 12 11Z", "M13 12C14.5 8.5 19.5 8.5 21 12C19.5 15.5 14.5 15.5 13 12Z",
    "M12 13C15.5 14.5 15.5 19.5 12 21C8.5 19.5 8.5 14.5 12 13Z", "M11 12C9.5 15.5 4.5 15.5 3 12C4.5 8.5 9.5 8.5 11 12Z",
)

/** The four-petal Lifora mark (tasks, time, money, habits joined at one centre), from public/icon.svg. */
val LiforaLogo: ImageVector by lazy {
    ImageVector.Builder("LiforaLogo", 24.dp, 24.dp, 24f, 24f).apply {
        for (p in LOGO_PETALS) addPath(PathParser().parsePathString(p).toNodes(), stroke = SolidColor(Color.White), strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        addPath(PathParser().parsePathString("M10.85 12a1.15 1.15 0 1 0 2.3 0a1.15 1.15 0 1 0 -2.3 0Z").toNodes(), fill = SolidColor(Color.White))
    }.build()
}
