package com.lifora.app.ui.sheets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/** There is no adding by voice on a computer; a link that asks for it opens nothing. */
@Composable
fun VoiceSheet(@Suppress("UNUSED_PARAMETER") money: Boolean, onClose: () -> Unit) = LaunchedEffect(Unit) { onClose() }
