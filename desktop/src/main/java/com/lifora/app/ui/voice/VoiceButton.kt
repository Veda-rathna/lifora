package com.lifora.app.ui.voice

import androidx.compose.runtime.Composable

/** Adding by voice needs the phone's speech service, so a computer shows no microphone. */
@Composable
fun VoiceButton(@Suppress("UNUSED_PARAMETER") money: Boolean = false, @Suppress("UNUSED_PARAMETER") modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, @Suppress("UNUSED_PARAMETER") onOpen: () -> Unit = {}) = Unit
