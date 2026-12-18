package com.lifora.app.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.lifora.app.ui.theme.Lc

/**
 * The app's own box that explains a phone permission before the system asks (the web's ask() with a body):
 * [ok] goes on to the system box, [cancel] ("Not now") leaves it. Same look as the shell's questions.
 */
@Composable
fun ExplainDialog(title: String, body: String, ok: String, cancel: String?, onOk: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onOk) { Text(ok, color = Lc.ink) } },
        dismissButton = cancel?.let { { TextButton(onCancel) { Text(it, color = Lc.muted) } } },
        containerColor = Lc.panel2,
    )
}
