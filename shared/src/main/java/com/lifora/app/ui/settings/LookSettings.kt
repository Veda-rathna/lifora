package com.lifora.app.ui.settings

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.DEVICE
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.ColourDialog
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.ambient
import com.lifora.app.ui.components.rainbow
import com.lifora.app.ui.components.tight
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Accent
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.LiforaColors
import com.lifora.app.ui.theme.Look
import com.lifora.app.ui.theme.Shade
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.cardFace
import com.lifora.app.ui.theme.glass

/** Settings > Themes and colours: one of the three themes (each drawn small, in the colours it would have), dark or light, the colour, the page behind it. Everything changes at once. */
@Composable
internal fun LookSettings() {
    val app = LocalApp.current
    LookChoices(app.prefs, { text, back -> app.toast(text, back) })
    SHead("Tiles")
    SCard { TilesRow() }
    SHead("Your other devices")
    SCard {
        SwitchRow("Same on all my devices", app.choices.together, { app.choices.join(it, app.store) }, desc = "A new theme, colour or order of tiles also goes to your other devices, through your Google Drive.")
    }
    SNote("Off: this $DEVICE keeps its own. Home screen widgets have their own setting.".let { if (com.lifora.app.platform.IS_COMPUTER) it.substringBefore(" Home screen") else it })
}

/** Theme, light or dark, colour, background. Also the page a new installation asks with (ui/login/Setup.kt), where there is no app yet: [toast] says that a colour is gone and offers it back.
 * On that page ([first]) only what is quickly chosen: own colours and the background wait in Settings. */
@Composable
internal fun LookChoices(prefs: UiPrefs, toast: ((String, () -> Unit) -> Unit)? = null, first: Boolean = false) {
    SHead("Theme")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val small = maxWidth < 520.dp // three small ones beside each other, without the line that says what they are like
        val n = if (small && (tight() || maxWidth < 280.dp)) 1 else 3
        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
            for (row in Look.entries.chunked(n)) Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                for (l in row) LookCard(l, Appearance.look == l, Modifier.weight(1f), about = !small || n == 1) { Appearance.set(prefs, l) }
            }
        }
    }
    SHead("Light or dark")
    SCard {
        SBlock {
            SettingChoice(Shade.entries.map { it to it.label }, Appearance.shade, { Appearance.set(prefs, it) })
            if (Appearance.shade == Shade.AUTO) Text("Follows the setting of your $DEVICE.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
    }
    SHead("Colour")
    SCard {
        SBlock { Accents(prefs, toast, own = !first) }
        if (!first) SBlock {
            CardTitle("Background", Modifier.found("Background"))
            SettingChoice(listOf(false to "Plain", true to "Gradient"), Appearance.gradient, { Appearance.setGradient(prefs, it) })
            Text(if (!Appearance.gradient) "One even colour on the whole page." else if (Appearance.accent == null) "Soft lights at the top of the page." else "Your colour runs softly into the one beside it.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
    }
}

/** How tiles are moved, and the way back to the usual order. */
@Composable
private fun TilesRow() {
    val app = LocalApp.current
    SRow("Move tiles", desc = if (com.lifora.app.platform.IS_COMPUTER) "Drag a tile to another place on its page." else "Hold a tile, then drag it to another place on its page.", line = false,
        control = if (!app.tiles.changed) null else ({
            SecondaryButton("Usual order", {
                val was = app.tiles.clear()
                app.toast("All tiles are back in their usual order") { app.tiles.restore(was) }
            })
        }))
}

@Composable
private fun LookCard(look: Look, on: Boolean, modifier: Modifier, about: Boolean, onClick: () -> Unit) {
    val shape = Corners.Box
    Column(
        modifier.clip(shape).cardFace(Lc, shape).then(if (on) Modifier.border(2.dp, Lc.accent, shape) else Modifier)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics(mergeDescendants = true) { selected = on }.padding(Space.sm),
    ) {
        Preview(Appearance.colorsOn(Lc.light, look = look))
        Row(Modifier.fillMaxWidth().padding(start = Space.xs, end = Space.xs, top = Space.sm, bottom = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(look.label, style = MaterialTheme.typography.titleSmall)
                if (about) Text(look.about, style = MaterialTheme.typography.bodySmall, color = Lc.muted, minLines = 2)
            }
            Box(Modifier.size(20.dp)) { if (on) Icon(Icons.Outlined.Check, null, tint = Lc.accent) }
        }
    }
}

/** A page of the app in [c], drawn small: a title with its button, a card with two rows, and the bar with the chosen tab. */
@Composable
private fun Preview(c: LiforaColors) {
    @Composable fun words(width: Dp, color: Color, height: Dp = 5.dp) = Box(Modifier.size(width, height).background(color, CircleShape))
    val card = Corners.Event
    Column(Modifier.fillMaxWidth().clip(Corners.Box).ambient(c).border(1.dp, c.line, Corners.Box).padding(10.dp).clearAndSetSemantics { }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            words(44.dp, c.ink, 7.dp)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(16.dp).background(c.accent, CircleShape))
        }
        Spacer(Modifier.height(9.dp))
        Column(Modifier.fillMaxWidth().clip(card).cardFace(c, card).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((w, color) in listOf(48.dp to c.muted, 34.dp to c.ok)) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(11.dp).glass(c, CircleShape, c.field))
                Spacer(Modifier.width(7.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { words(w, c.ink); words(w * .6f, color, 4.dp) }
            }
        }
        Spacer(Modifier.height(9.dp))
        Row(Modifier.fillMaxWidth().height(20.dp).glass(c, CircleShape, c.glassBar).padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
            for (i in 0..3) Box(Modifier.weight(1f).height(14.dp).then(if (i == 0) Modifier.glass(c, CircleShape, c.pill) else Modifier), contentAlignment = Alignment.Center) {
                Box(Modifier.size(5.dp).background(if (i == 0) c.ink else c.muted, CircleShape))
            }
        }
    }
}

/** Two rows: the app without a colour (white on a dark page, black on a light one) and the seven ready ones, and the colours the person made. Below each other, or side by side where there is room. */
@Composable
private fun Accents(prefs: UiPrefs, toast: ((String, () -> Unit) -> Unit)?, own: Boolean) {
    val none = if (Lc.light) "Black" else "White"
    val worn = Appearance.accent
    // the wheel: open for a new colour, or for the one with this id
    var wheel by rememberSaveable { mutableStateOf<String?>(null) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val beside = maxWidth >= 600.dp
        val cell = ((if (beside) (maxWidth - Space.xl) / 2 else maxWidth) / Appearance.ROOM).coerceAtMost(56.dp)
        val ready: @Composable () -> Unit = {
            ColourRow("Default colours", if (worn?.own == true) null else worn?.label ?: none) {
                for (a in listOf<Accent?>(null) + Accent.entries) Swatch(a, a?.label ?: none, worn == a, cell) { Appearance.setAccent(prefs, a) }
            }
        }
        val mine: @Composable () -> Unit = {
            ColourRow("Your own colours", worn?.label?.takeIf { worn.own }) {
                for (a in Appearance.own) Swatch(a, "Your colour: ${a.label}", worn == a, cell, again = "Change this colour") { if (worn == a) wheel = a.id else Appearance.setAccent(prefs, a) }
                val room = Appearance.ROOM - Appearance.own.size
                if (room > 0) AddSwatch(cell) { wheel = NEW }
                repeat(room - 1) { FreePlace(cell) { wheel = NEW } }
            }
            Text(
                if (worn?.own == true) "Tap the chosen colour again to change or remove it." else "Press the plus to pick any colour you like.",
                Modifier.padding(top = Space.xs), style = MaterialTheme.typography.bodySmall, color = Lc.muted,
            )
        }
        if (!own) ready()
        else if (beside) Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) { Column(Modifier.weight(1f)) { ready() }; Column(Modifier.weight(1f)) { mine() } }
        else Column(verticalArrangement = Arrangement.spacedBy(Space.md)) { ready(); Column { mine() } }
    }
    wheel?.let { id ->
        val old = Appearance.own.find { it.id == id }
        ColourDialog(
            if (old == null) "New colour" else "Change colour", old?.dark ?: Lc.accent, { wheel = null },
            onRemove = old?.let { { val back = Appearance.remove(prefs, it); toast?.invoke("Colour removed", back) } },
        ) { Appearance.keep(prefs, it, old) }
    }
}

private const val NEW = "new"

/** The name of a row, the name of the colour chosen in it, and its eight places. */
@Composable
private fun ColourRow(title: String, chosen: String?, places: @Composable RowScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, Modifier.found(title), style = MaterialTheme.typography.titleSmall)
            Text(chosen.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
        Row(Modifier.fillMaxWidth(), content = places)
    }
}

/** The circle in a place [cell] wide: as large as it can be with room for the ring round the chosen one. */
private fun dot(cell: Dp): Dp = (cell - RING * 2).coerceAtMost(36.dp)
/** The gap round the circle and the ring round that. */
private val RING = 5.dp

/**
 * A place with a round thing in its middle. The place is as high as the ring needs: a computer's buttons are lower than that, and would cut it off above and below. The light of the mouse or
 * the finger is as round as the ring. [draw] gets the radius of the circle, so all of them are drawn from one middle and stay round on every screen.
 */
@Composable
private fun Round(cell: Dp, modifier: Modifier, source: MutableInteractionSource?, draw: DrawScope.(radius: Float) -> Unit, sign: @Composable () -> Unit = {}) {
    val whole = dot(cell) + RING * 2
    Box(modifier.size(cell, maxOf(Space.tap, whole)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(whole).clip(CircleShape).then(if (source != null) Modifier.indication(source, LocalIndication.current) else Modifier).drawBehind { draw(dot(cell).toPx() / 2) }, contentAlignment = Alignment.Center) { sign() }
    }
}

@Composable
private fun Swatch(a: Accent?, name: String, on: Boolean, cell: Dp, again: String? = null, onClick: () -> Unit) {
    val c = Appearance.colorsOn(Lc.light, a); val ink = Lc.ink
    val source = remember { MutableInteractionSource() }
    Round(
        cell, Modifier.clickable(source, null, role = Role.RadioButton, onClickLabel = if (on) again else null, onClick = onClick).semantics { selected = on; contentDescription = name }, source,
        { r -> drawCircle(c.accent, r); if (on) drawCircle(ink, r + 4.dp.toPx(), style = Stroke(2.dp.toPx())) },
    ) { if (on) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = c.onAccent) }
}

/** A plus in a ring of all colours: opens the wheel. */
@Composable
private fun AddSwatch(cell: Dp, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }; val all = rainbow(); val ink = Lc.ink
    Round(
        cell, Modifier.clickable(source, null, role = Role.Button, onClick = onClick).semantics { contentDescription = "Add a colour of your own" }, source,
        { r -> val w = 3.dp.toPx(); drawCircle(all, r - w / 2, style = Stroke(w)) },
    ) { Icon(Icons.Outlined.Add, null, Modifier.size(16.dp), tint = ink) }
}

/** A place that is still free. A tap opens the wheel too, but a screen reader and the keyboard need only the plus. */
@Composable
private fun FreePlace(cell: Dp, onClick: () -> Unit) {
    val click by rememberUpdatedState(onClick); val fill = Lc.field; val edge = Lc.line2
    Round(cell, Modifier.pointerInput(Unit) { detectTapGestures { click() } }, null, { r -> drawCircle(fill, r); val w = 1.dp.toPx(); drawCircle(edge, r - w / 2, style = Stroke(w)) })
}
