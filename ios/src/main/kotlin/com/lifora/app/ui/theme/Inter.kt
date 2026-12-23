@file:OptIn(ExperimentalForeignApi::class)

package com.lifora.app.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSBundle
import java.io.File

/** Inter (variable: one file, every weight), the same file as on Android, copied into the app by Xcode. Without it (tests) the iPhone's own letters. */
@OptIn(ExperimentalTextApi::class)
private fun inter(file: ByteArray, w: Int) = Font("inter-$w", { file }, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
val Inter: FontFamily = NSBundle.mainBundle.pathForResource("inter", "ttf")?.let { File(it).readBytes() }?.let { f -> FontFamily(inter(f, 400), inter(f, 500), inter(f, 600), inter(f, 700)) } ?: FontFamily.Default
