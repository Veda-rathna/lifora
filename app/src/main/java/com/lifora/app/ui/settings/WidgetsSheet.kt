package com.lifora.app.ui.settings

import com.lifora.app.domain.APP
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.sheets.SheetFrame
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.widget.Opt
import com.lifora.app.widget.WidgetGroup
import com.lifora.app.widget.WidgetKind
import com.lifora.app.widget.WidgetOptionStore
import com.lifora.app.widget.WidgetOptions
import com.lifora.app.widget.WidgetOptionsActivity
import com.lifora.app.widget.Widgets

/** Settings > App > Home screen widgets: the placed ones with their options, then a picture of each and Add, which asks the phone to place it. */
@Composable
internal fun WidgetsSheet(onClose: () -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val canPin = remember { runCatching { AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported }.getOrDefault(false) }
    // looked up again on return from the options page or the home screen
    var placed by remember { mutableStateOf(emptyList<Pair<WidgetKind, Int>>()) }
    LifecycleResumeEffect(Unit) {
        placed = WidgetKind.here.flatMap { k -> Widgets.ids(ctx, k).map { k to it } }
        onPauseOrDispose {}
    }
    SheetFrame("Home screen widgets", onClose, messages = true) {
        if (placed.isNotEmpty()) Column(Modifier.fillMaxWidth()) {
            Text("On your home screen", style = MaterialTheme.typography.titleSmall, color = Lc.muted)
            placed.forEachIndexed { n, (k, id) -> ActionRow(k.label, { ctx.startActivity(WidgetOptionsActivity.open(ctx, id)) }, desc = "Options" + (WidgetOptionStore.load(ctx, id).says(k)?.let { ": $it" } ?: ""), line = n > 0) }
        }
        Text(
            if (canPin) "Add one here, or touch and hold an empty place on your home screen and choose Widgets. Every widget can be made wider or taller."
            else "Touch and hold an empty place on your home screen, choose Widgets, then $APP. Every widget can be made wider or taller.",
            style = MaterialTheme.typography.bodyMedium, color = Lc.muted,
        )
        for (g in WidgetGroup.entries.filter { g -> WidgetKind.here.any { it.group == g } }) {
            Text(g.label, Modifier.padding(top = Space.md).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            for (k in WidgetKind.here.filter { it.group == g }) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    Column(Modifier.weight(1f)) {
                        Text(buildAnnotatedString { append(k.label); withStyle(SpanStyle(color = Lc.muted, fontWeight = FontWeight.Normal)) { append("  ${k.cells.replace(' ', '\u00a0')}") } }, style = MaterialTheme.typography.titleSmall)
                        Text(k.about, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    }
                    if (canPin) SecondaryButton("Add", { if (!pin(ctx, k)) app.toast("Your home screen could not add it") }, Modifier.semantics { contentDescription = "Add the ${k.label} widget" }, icon = Icons.Outlined.Add)
                }
                Image(painterResource(k.preview), null, Modifier.heightIn(max = 190.dp), contentScale = ContentScale.Fit, alignment = Alignment.CenterStart)
            }
        }
    }
}

/** The choice that tells two widgets of one kind apart, or null for the usual one. */
private fun WidgetOptions.says(k: WidgetKind): String? = when {
    Opt.TASKS in k.opts && tasks != "today" -> WidgetOptions.TASK_LISTS.find { it.first == tasks }?.second ?: "one life area"
    Opt.SHOW in k.opts && show != "all" -> k.shows.find { it.first == show }?.second
    Opt.DAYS in k.opts && days != null -> "${daysFor(k)} days"
    Opt.PERIOD in k.opts && period != "month" -> "this $period"
    Opt.CHART in k.opts && chart != "category" -> WidgetOptions.CHARTS.find { it.first == chart }?.second
    else -> null
}

private fun pin(ctx: Context, k: WidgetKind) =
    runCatching { AppWidgetManager.getInstance(ctx).requestPinAppWidget(ComponentName(ctx, k.provider), null, null) }.getOrDefault(false)
