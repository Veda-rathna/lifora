package com.lifora.app.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.ScrollBar
import com.lifora.app.platform.screen
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/**
 * Every form and pop-up page of the app: phones get a bottom sheet, 600dp and wider a centred panel. Glass over a blurred
 * page, a title with a round close button, a scrolling body and an optional row of actions. Only as tall as it needs to be.
 * [asks]: once something was typed or picked, closing it asks first. [actions] sit beside the title (a MoreMenu). [inline] draws it inside the page (screenshots: a real sheet is its own window).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassForm(
    title: String, onClose: () -> Unit, inline: Boolean = false, subtitle: String? = null, maxWidth: Int = 560,
    footer: (@Composable FlowRowScope.() -> Unit)? = null, actions: (@Composable () -> Unit)? = null, messages: Boolean = false, asks: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val wide = isWide()
    val form = remember { FormEnter() }
    val leave = if (asks) askBeforeLeaving(form, onClose) else onClose
    form.leave = leave
    val h = screen().screenHeightDp
    androidx.compose.runtime.DisposableEffect(Unit) { com.lifora.app.ui.shell.Updates.forms++; onDispose { com.lifora.app.ui.shell.Updates.forms-- } }
    when {
        inline -> Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter) {
            GlassPanel(Modifier.widthIn(max = if (wide) maxWidth.dp else 10_000.dp).fillMaxWidth().heightIn(max = (h * (if (wide) .9f else .96f)).dp)) { GlassFormBody(title, subtitle, leave, footer, actions = actions, form = form, content = content) }
        }
        wide -> GlassDialog(leave, Modifier.widthIn(max = maxWidth.dp).fillMaxWidth(0.92f).heightIn(max = (h * 0.9f).dp).imePadding()) {
            WithMessages(messages) { GlassFormBody(title, subtitle, leave, footer, actions = actions, form = form, content = content) }
        }
        else -> GlassSheet(leave, dragHandle = null, fullHeight = true, stays = { asks && form.changed }) {
            WithMessages(messages) { GlassFormBody(title, subtitle, leave, footer, Modifier.heightIn(max = (h * .94f).dp), actions, form, content) }
        }
    }
}

/** Closes a form that was not touched; one that was asks first. */
@Composable
private fun askBeforeLeaving(form: FormEnter, onClose: () -> Unit): () -> Unit {
    val app = LocalApp.current
    val close by rememberUpdatedState(onClose)
    return remember(app, form) {
        {
            if (!form.changed) close()
            // the question is there already: a second tap does not ask twice
            else if (app.asking == null) app.scope.launch {
                if (app.ask("Close without saving?", "What you entered here will be lost.", ok = "Close", cancel = "Keep writing", danger = true)) close()
            }
        }
    }
}

/** Draws the app's messages (the ones with Undo); set by the shell. A pop-up is a window of its own, so it has to show them itself. */
val LocalMessages = androidx.compose.runtime.staticCompositionLocalOf<@Composable () -> Unit> { {} }

/** Things can be ticked inside this pop-up, so the message with Undo floats over it, not behind it. */
@Composable
private fun WithMessages(on: Boolean, content: @Composable () -> Unit) = Box {
    content()
    if (on) Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp)) { LocalMessages.current() }
}

/** Title, optional [actions] and round close button of a pop-up. */
@Composable
fun SheetHeader(title: String, onClose: () -> Unit, subtitle: String? = null, actions: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = Space.sm, top = Space.sm).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = Space.xs)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp)), modifier = Modifier.semantics { heading() })
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        actions?.invoke()
        GlassIconButton(Icons.Outlined.Close, "Close", onClose)
    }
}

/** The inside of [GlassForm]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlassFormBody(
    title: String, subtitle: String?, onClose: () -> Unit, footer: (@Composable FlowRowScope.() -> Unit)?, modifier: Modifier = Modifier,
    actions: (@Composable () -> Unit)? = null, form: FormEnter? = null, content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val enter = form ?: remember { FormEnter() }
    CompositionLocalProvider(LocalFormEnter provides enter) { Column(modifier.fillMaxWidth().imePadding().enterSaves(enter)) {
        SheetHeader(title, onClose, subtitle, actions)
        Box(Modifier.weight(1f, fill = false)) {
        Column(
            Modifier.fillMaxWidth().typeAtOnce().fadeEnds(scroll).verticalScroll(scroll).padding(start = 20.dp, end = 20.dp, top = Space.sm, bottom = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.lg), content = content,
        )
        ScrollBar(scroll)
        }
        if (footer != null) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
            FlowRow(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End), verticalArrangement = Arrangement.spacedBy(Space.xs),
                itemVerticalAlignment = Alignment.CenterVertically, content = footer,
            )
        } else Spacer(Modifier.navigationBarsPadding())
    } }
}

/** Fields melt away at the top and bottom of a scrolling form instead of being cut by the title or the action row. */
private fun Modifier.fadeEnds(scroll: ScrollState): Modifier = fadeEnds({ scroll.value > 0 }, { scroll.value < scroll.maxValue })

internal fun Modifier.fadeEnds(above: () -> Boolean, below: () -> Boolean): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val f = 28.dp.toPx()
    if (above()) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, f), blendMode = BlendMode.DstIn)
    if (below()) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - f, size.height), blendMode = BlendMode.DstIn)
}
