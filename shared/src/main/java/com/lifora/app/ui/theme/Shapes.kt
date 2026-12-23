package com.lifora.app.ui.theme

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/**
 * Every corner of the app, on the phone and on the computer. The rule: one line you press or type in is a full pill, whatever holds more is a box,
 * whatever floats over the page is a window. Take a shape from here, never a number of your own.
 */
object Corners {
    /** One line: buttons, tabs and their track, names in the side bar and in menus, chips, counts. Also round things. */
    val Pill = CircleShape
    /** Cards, list rows, fields, menus. A row or field of one line (48dp or less) comes out as a pill. */
    val Box = RoundedCornerShape(24.dp)
    /** Sheets, dialogs, messages. */
    val Window = RoundedCornerShape(28.dp)
    /** A sheet that stands on the bottom edge. */
    val Sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    /** Events inside the calendar, where a round corner would take the room of the words. */
    val Event = RoundedCornerShape(8.dp)
}

internal val LiforaShapes = Shapes(extraSmall = Corners.Event, small = Corners.Box, medium = Corners.Box, large = Corners.Box, extraLarge = Corners.Window)

/** How far the light of a [pressRow] reaches past its words. */
private val REACH = 12.dp

/**
 * A pressable row whose words stand on the page's own left line: the light reaches a little past them on both sides, so the round corners never cut a letter.
 * [press] is the clickable (and what belongs to it).
 */
fun Modifier.pressRow(press: Modifier): Modifier = layout { row, room ->
    val out = REACH.roundToPx()
    val p = row.measure(room.offset(horizontal = 2 * out))
    layout(room.constrainWidth(p.width - 2 * out), room.constrainHeight(p.height)) { p.place(-out, 0) }
}.clip(Corners.Box).then(press).padding(horizontal = REACH)
