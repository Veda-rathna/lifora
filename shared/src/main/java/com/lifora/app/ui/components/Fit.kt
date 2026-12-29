package com.lifora.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.screen
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

// What a page does when the words are large or the screen is narrow. The rules are in docs/ARCHITECTURE.md, "Large words and narrow screens".

/** How wide the screen is counted in words: the width in dp, divided by how much larger the person made the words. */
@Composable
private fun wordRoom(): Float = screen().screenWidthDp / LocalDensity.current.fontScale

/** Whether two things that usually stand side by side (a name and its amount, a name and its bar) must go under each other. */
@Composable
fun tight(): Boolean = wordRoom() < 290f

/** Whether not even two short numbers fit beside each other. */
@Composable
internal fun veryTight(): Boolean = wordRoom() < 210f

/**
 * Words inside something of a fixed size (a calendar grid, a chart) grow only up to [max] times, so they stay whole.
 * Never for lists, forms or text to read: those grow all the way and make room for themselves.
 */
@Composable
fun FixedWords(max: Float = 1.3f, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    if (d.fontScale <= max) content() else CompositionLocalProvider(LocalDensity provides Density(d.density, max), content = content)
}

/** [text] with [end] beside it, or right-aligned under it when both do not fit on one line and [end] would leave the words less than about two thirds of it. Used when it is [tight]. */
@Composable
internal fun EndOrBelow(modifier: Modifier = Modifier, text: @Composable () -> Unit, end: @Composable () -> Unit) {
    Layout({ Row { text() }; Row(verticalAlignment = Alignment.CenterVertically) { end() } }, modifier) { m, c ->
        val gap = Space.sm.roundToPx()
        val e = m[1].measure(c.copy(minWidth = 0, minHeight = 0))
        val below = e.width > c.maxWidth * .36f && m[0].maxIntrinsicWidth(c.maxHeight) + gap + e.width > c.maxWidth
        val t = m[0].measure(c.copy(minWidth = 0, minHeight = 0, maxWidth = if (below || e.width == 0) c.maxWidth else c.maxWidth - e.width - gap))
        val h = if (below) t.height + e.height else maxOf(t.height, e.height)
        layout(c.maxWidth, h) {
            t.place(0, if (below) 0 else (h - t.height) / 2)
            e.place(c.maxWidth - e.width, if (below) t.height else (h - e.height) / 2)
        }
    }
}

/** What a [PeriodBar] can choose: week, month, year. [name] is the one chosen now. */
class PeriodChoice(val name: String, val onChoose: () -> Unit)

/**
 * The one line for moving through time, the same on every page that has one: an optional [choice] of period, arrows round [label], and [end].
 * When it is [tight] the arrows get a line of their own.
 */
@Composable
fun PeriodBar(
    label: String?, onBack: () -> Unit, onNext: () -> Unit, back: String = "Previous", next: String = "Next", canBack: Boolean = true, canNext: Boolean = true,
    choice: PeriodChoice? = null, end: (@Composable RowScope.() -> Unit)? = null,
) {
    // a date never breaks into two lines; a long one gets a little smaller
    val style = MaterialTheme.typography.titleSmall
    val steps: @Composable RowScope.() -> Unit = {
        if (label != null) {
            IconButton(onBack, Modifier.width(if (choice != null) 40.dp else 48.dp), enabled = canBack) { Icon(Icons.Outlined.ChevronLeft, back) }
            Text(label, if (IS_COMPUTER) Modifier.widthIn(min = 120.dp) else Modifier.weight(1f), style = style, textAlign = TextAlign.Center, maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * .7f, maxFontSize = style.fontSize))
            IconButton(onNext, Modifier.width(if (choice != null) 40.dp else 48.dp), enabled = canNext) { Icon(Icons.Outlined.ChevronRight, next) }
            if (IS_COMPUTER) Spacer(Modifier.weight(1f))
        } else Spacer(Modifier.weight(1f))
    }
    val line = Modifier.fillMaxWidth().heightIn(min = Space.tap)
    if (tight() && (choice != null || end != null) && label != null) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(line, verticalAlignment = Alignment.CenterVertically) { if (choice != null) PeriodButton(choice); Spacer(Modifier.weight(1f)); end?.invoke(this) }
        Row(line, verticalAlignment = Alignment.CenterVertically, content = steps)
    } else Row(if (IS_COMPUTER && choice == null) line.offset(x = (-12).dp) else line, verticalAlignment = Alignment.CenterVertically) {
        if (choice != null) PeriodButton(choice)
        steps()
        end?.invoke(this)
    }
}

@Composable
private fun PeriodButton(choice: PeriodChoice) {
    Row(
        Modifier.height(Space.tap).clip(CircleShape).liquidGlass().clickable(role = Role.DropdownList, onClick = choice.onChoose)
            .semantics { contentDescription = "Period: ${choice.name}" }.padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(choice.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
        Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(18.dp), tint = Lc.muted)
    }
}

/** "+12%", "\u221227%", "0%": a change in percent, always with the real minus sign. */
fun signedPercent(n: Int): String = (if (n > 0) "+" else if (n < 0) "\u2212" else "") + "${Math.abs(n)}%"

/** The title of a card or a group: TalkBack and VoiceOver can jump from one to the next. */
@Composable
fun CardTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
