package com.lifora.app.ui.sheets

import androidx.compose.runtime.Composable

/** The plain-words box in a sheet titled "Add it" (opened by the Add menu and by the Search "Add:" row). */
@Composable
fun QuickSheet(text: String, onClose: () -> Unit) {
    SheetFrame("Add it", onClose) { QuickAddPanel(initialText = text, autoFocus = true, onDone = onClose) }
}
