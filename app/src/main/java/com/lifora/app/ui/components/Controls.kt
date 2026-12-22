package com.lifora.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.glass

/**
 * The switch: the knob swells while it crosses, like the reference. Draws only; the row around it takes the tap and says
 * On or Off to TalkBack.
 */
@Composable
fun GlassSwitch(checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Lc
    val at by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = .7f, stiffness = 480f), label = "switch")
    val mid = 1f - kotlin.math.abs(at.coerceIn(0f, 1f) * 2f - 1f)
    Box(
        modifier.size(width = 50.dp, height = 28.dp).alpha(if (enabled) 1f else .4f).glass(c, CircleShape, lerp(c.glass, c.accent, at.coerceIn(0f, 1f))),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset(x = 3.dp + 22.dp * at.coerceIn(-.05f, 1.05f)).size(22.dp)
                .graphicsLayer { scaleX = 1f + .28f * mid; scaleY = 1f + .12f * mid }
                .shadow(3.dp, CircleShape).background(lerp(c.muted, c.onAccent, at.coerceIn(0f, 1f)), CircleShape),
        )
    }
}

/** The round tick used in every list and form. Draws only unless [onChange] is given (then it is a 48dp target). */
@Composable
fun GlassCheck(checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onChange: ((Boolean) -> Unit)? = null) {
    val c = Lc
    val on by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = .55f, stiffness = 520f), label = "check")
    val cap: @Composable (Modifier) -> Unit = { m ->
        Box(m.size(24.dp).alpha(if (enabled) 1f else .4f).glass(c, CircleShape, lerp(c.field, c.accent, on.coerceIn(0f, 1f))).border(1.2.dp, c.line2, CircleShape), contentAlignment = Alignment.Center) {
            if (on > .01f) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp).graphicsLayer { scaleX = on; scaleY = on }, tint = c.onAccent)
        }
    }
    if (onChange == null) cap(modifier)
    else Box(
        modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Checkbox) { onChange(!checked) }
            .semantics { toggleableState = if (checked) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off },
        contentAlignment = Alignment.Center,
    ) { cap(Modifier) }
}

/**
 * One glass track with a pill that travels to the chosen tab. Scrolls sideways when the labels do not fit; the ends fade so
 * it is clear there is more. In a page header it bends the page behind it. [stretch] spreads the tabs over the full width.
 */
@Composable
fun <T> GlassTabs(
    items: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier, counts: Map<T, Int> = emptyMap(),
    stretch: Boolean = false, tabRole: Role = Role.Tab, description: (T) -> String? = { null },
) {
    val c = Lc
    val scroll = rememberScrollState()
    val spots = remember { mutableStateMapOf<Any?, TabSpot>() }
    val spot = spots[value]
    LaunchedEffect(value, spot, scroll.viewportSize) {
        val p = spot ?: return@LaunchedEffect
        val vp = scroll.viewportSize
        if (vp <= 0) return@LaunchedEffect
        // keep a bit of the next tab in sight
        val peek = p.width / 2
        val target = when {
            p.x - peek < scroll.value -> p.x - peek
            p.x + p.width + peek > scroll.value + vp -> p.x + p.width + peek - vp
            else -> return@LaunchedEffect
        }
        scroll.scrollTo(target.coerceIn(0, scroll.maxValue))
    }
    Box(modifier.height(48.dp).liquidGlass(CircleShape)) {
        Box(
            Modifier.padding(4.dp).clip(CircleShape).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                val f = 28.dp.toPx()
                if (scroll.value > 0) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, f), blendMode = BlendMode.DstIn)
                if (scroll.value < scroll.maxValue) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - f, size.width), blendMode = BlendMode.DstIn)
            }.then(if (stretch) Modifier.fillMaxWidth() else Modifier).horizontalScroll(scroll),
        ) {
            GlassTravel(value, { spots[value] }, 40.dp) {
                Row(
                    (if (stretch) Modifier.widthIn(min = with(androidx.compose.ui.platform.LocalDensity.current) { scroll.viewportSize.coerceIn(0, 10_000).toDp() }) else Modifier),
                    horizontalArrangement = if (stretch) Arrangement.SpaceBetween else Arrangement.Start, verticalAlignment = Alignment.CenterVertically,
                ) {
                    for ((v, label) in items) {
                        val on = v == value
                        Row(
                            Modifier.onPlaced { spots[v] = TabSpot(it.positionInParent().x.toInt(), it.size.width) }.height(40.dp)
                                .clickable(role = tabRole, interactionSource = remember { MutableInteractionSource() }, indication = null) { onChange(v) }
                                .semantics { role = tabRole; selected = on; description(v)?.let { contentDescription = it } }
                                .padding(horizontal = if (stretch && items.size > 5) 8.dp else if (stretch) 12.dp else 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) c.ink else c.muted, maxLines = 1, softWrap = false)
                            val n = counts[v]
                            if (n != null && n > 0) Text(" $n", style = MaterialTheme.typography.labelSmall, color = c.faint, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
