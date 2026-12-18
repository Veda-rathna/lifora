package com.lifora.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.theme.Lc

/**
 * The app's own box that explains a phone permission before the system asks (the web's ask() with a body):
 * [ok] goes on to the system box, [cancel] ("Not now") leaves it. Same look as the shell's questions.
 * Screenshots draw it inline (see [LocalInlineSheets]) because a real dialog is a separate window.
 */
@Composable
fun ExplainDialog(title: String, body: String, ok: String, cancel: String?, onOk: () -> Unit, onCancel: () -> Unit) {
    if (LocalInlineSheets.current) {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
            Surface(Modifier.padding(24.dp).widthIn(max = 560.dp), shape = MaterialTheme.shapes.extraLarge, color = Lc.panel2, contentColor = Lc.ink) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(body, style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (cancel != null) TextButton(onCancel) { Text(cancel, color = Lc.muted) }
                        TextButton(onOk) { Text(ok, color = Lc.ink) }
                    }
                }
            }
        }
        return
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onOk) { Text(ok, color = Lc.ink) } },
        dismissButton = cancel?.let { { TextButton(onCancel) { Text(it, color = Lc.muted) } } },
        containerColor = Lc.panel2,
    )
}
