package com.lifora.app.ui.guide

import com.lifora.app.ui.money.MONEY_VIEWS
import com.lifora.app.domain.Uses
import com.lifora.app.domain.Edition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Use
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.components.move
import com.lifora.app.ui.components.rise
import com.lifora.app.ui.components.swell
import com.lifora.app.ui.components.tight
import com.lifora.app.ui.money.moneyIcon
import com.lifora.app.ui.shell.Place
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.shell.icon
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.cardFace

/** The sign its page has everywhere else. */
internal val Use.icon: ImageVector get() = if (this == Use.MONEY) Tab.MONEY.icon else Place.entries.find { it.use == this }?.icon ?: moneyIcon(id)

/** The features to choose from (domain/Uses.kt) as cards: a tap switches one on or off. They come in one after the other, from the place [from] in the order of their page. */
@Composable
internal fun FeatureGrid(all: List<Use>, picked: Set<Use>, from: Int = 0, onChange: (Use, Boolean) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val across = if (tight() || maxWidth < 250.dp) 1 else if (maxWidth < 520.dp) 2 else 3
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        for ((r, row) in all.chunked(across).withIndex()) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            for ((i, u) in row.withIndex()) FeatureCard(u, u in picked, Modifier.weight(1f).fillMaxHeight().rise(from + r * across + i)) { onChange(u, it) }
            repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun FeatureCard(u: Use, on: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val c = Lc
    val press = remember { MutableInteractionSource() }
    val touch = LocalHapticFeedback.current
    // read while drawing only, so nothing is laid out again on the way
    val lit = animateFloatAsState(if (on) 1f else 0f, move(spring(dampingRatio = .8f, stiffness = 420f)), label = "picked")
    Column(
        modifier.swell(press, .03f).clip(Corners.Box).cardFace(c, Corners.Box)
            .drawWithContent {
                val a = lit.value.coerceIn(0f, 1f)
                drawRect(c.accent, alpha = .07f * a)
                drawContent()
                val w = 2.dp.toPx(); val r = 24.dp.toPx() - w / 2
                if (a > 0f) drawRoundRect(c.accent, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(r), Stroke(w), alpha = a)
            }
            .toggleable(on, press, ripple(), role = Role.Checkbox) { if (it) touch.performHapticFeedback(HapticFeedbackType.Confirm); onChange(it) }
            .padding(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).drawBehind { drawCircle(c.field); drawCircle(c.accent, alpha = lit.value.coerceIn(0f, 1f)) }, contentAlignment = Alignment.Center) {
                Icon(u.icon, null, Modifier.size(22.dp).graphicsLayer { alpha = 1f - lit.value.coerceIn(0f, 1f) }, tint = c.ink)
                Icon(u.icon, null, Modifier.size(22.dp).graphicsLayer { alpha = lit.value.coerceIn(0f, 1f) }, tint = c.onAccent)
            }
            GlassCheck(on)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(u.label, style = MaterialTheme.typography.titleSmall)
            Text(u.about, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
    }
}

/** What the person's Lifora has now, as small tiles that pop up one after the other. */
@Composable
internal fun FeaturePreview(picked: Set<Use>) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val always = if (Edition.money) MONEY_VIEWS.filter { Uses.money(it.first) == null }.map { (id, name) -> name to moneyIcon(id) } else listOf(Tab.HOME, Tab.CALENDAR, Tab.TASKS).map { it.label to it.icon }
    val tiles = always + Use.offered.filter { it in picked && (!it.inMoney || Use.MONEY in picked) }.map { it.label to it.icon }
    val across = if (tight()) 2 else if (maxWidth < 520.dp) 3 else 5
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        for ((r, row) in tiles.chunked(across).withIndex()) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            for ((i, t) in row.withIndex()) Column(
                Modifier.weight(1f).fillMaxHeight().rise(2 + r * across + i, pop = true).cardFace(Lc, Corners.Box).padding(horizontal = Space.sm, vertical = Space.lg),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Icon(t.second, null, Modifier.size(24.dp), tint = Lc.accent)
                Text(t.first, style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
