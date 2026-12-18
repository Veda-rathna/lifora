package com.lifora.app.ui.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.lifora.app.ui.theme.Lc

// Placeholders for the Settings sections that depend on device features.
// NotifySettings (inventory 8.2) is replaced by the reminders work, GoogleSettings (8.8, 13.4) by the Google Calendar work.
// The Settings page calls both inside its own section cards, so they draw only the section body.

@Composable
fun NotifySettings() = Text("Reminder settings are being rebuilt.", color = Lc.muted)

@Composable
fun GoogleSettings() = Text("Google Calendar settings are being rebuilt.", color = Lc.muted)
