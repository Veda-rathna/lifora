package com.lifora.app.ui.settings

import com.lifora.app.domain.APP
import androidx.compose.runtime.Composable
import com.lifora.app.ui.shell.DeviceUnlock

/** When the lock closes; a phone counts from leaving Lifora. */
internal val LOCK_AFTER = listOf("0" to "At once", "1" to "After 1 minute", "5" to "After 5 minutes", "15" to "After 15 minutes")
internal val LOCK_AFTER_WHAT get() = "When you leave $APP"

/** Only a computer has a PIN of Lifora's own. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun LockRows(unlock: DeviceUnlock) = Unit
