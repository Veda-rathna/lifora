package com.lifora.app.ui.components

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
            GlassPanel(Modifier.padding(24.dp).widthIn(max = 420.dp)) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(body, style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End)) {
                        if (cancel != null) GhostButton(cancel, onCancel)
                        PrimaryButton(ok, onOk)
                    }
                }
            }
        }
        return
    }
    GlassAsk(title, body, ok, cancel, danger = false, onOk, onCancel)
}

/** The app's question box: glass over a blurred page, a quiet way out and one clear action. */
@Composable
fun GlassAsk(title: String, body: String?, ok: String, cancel: String?, danger: Boolean, onOk: () -> Unit, onCancel: () -> Unit) {
    GlassDialog(onCancel, Modifier.padding(24.dp).widthIn(max = 420.dp)) {
        AskBody(title, body, ok, cancel, danger, onOk, onCancel)
    }
}

/** The inside of [GlassAsk]. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AskBody(title: String, body: String?, ok: String, cancel: String?, danger: Boolean, onOk: () -> Unit, onCancel: () -> Unit) {
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        // a long one scrolls, the buttons stay
        if (body != null) Text(body, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (cancel != null) GhostButton(cancel, onCancel)
            if (danger) SecondaryButton(ok, onOk, danger = true) else PrimaryButton(ok, onOk)
        }
    }
}
