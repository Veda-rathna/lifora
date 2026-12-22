package com.lifora.app.ui.settings

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.sheets.SheetFrame
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.widget.WidgetKind

/** Settings > App > Home screen widgets: a picture of each, and Add, which asks the phone to place it. */
@Composable
internal fun WidgetsSheet(onClose: () -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val canPin = remember { runCatching { AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported }.getOrDefault(false) }
    SheetFrame("Home screen widgets", onClose, messages = true) {
        Text(
            if (canPin) "Add one here, or touch and hold an empty place on your home screen and choose Widgets."
            else "Touch and hold an empty place on your home screen, choose Widgets, then Lifora.",
            style = MaterialTheme.typography.bodyMedium, color = Lc.muted,
        )
        for (k in WidgetKind.entries) Column(Modifier.fillMaxWidth().padding(top = Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Column(Modifier.weight(1f)) {
                    Text(k.label, style = MaterialTheme.typography.titleSmall)
                    Text(k.about, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
                if (canPin) SecondaryButton("Add", { if (!pin(ctx, k)) app.toast("Your home screen could not add it") }, Modifier.semantics { contentDescription = "Add the ${k.label} widget" }, icon = Icons.Outlined.Add)
            }
            Image(painterResource(k.preview), null, Modifier.heightIn(max = 190.dp), contentScale = ContentScale.Fit, alignment = Alignment.CenterStart)
        }
    }
}

private fun pin(ctx: Context, k: WidgetKind) =
    runCatching { AppWidgetManager.getInstance(ctx).requestPinAppWidget(ComponentName(ctx, k.provider), null, null) }.getOrDefault(false)
