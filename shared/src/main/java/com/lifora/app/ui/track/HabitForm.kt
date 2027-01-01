package com.lifora.app.ui.track

import androidx.compose.foundation.layout.width
import com.lifora.app.platform.IS_COMPUTER
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Habits
import com.lifora.app.domain.Ids
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.model.Habit
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.add.MoreDetails
import com.lifora.app.ui.components.DurationField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.FormFooter
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.components.WeekdaysField
import com.lifora.app.ui.components.parseHexColor
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.shell.archiveHabit
import com.lifora.app.ui.tasks.TSheet
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/** The choice "Something I already do"; the others are ids of habits. */
private const val CUE = "cue"

/**
 * "New habit" / "Edit habit" (Track.tsx HabitForm). [habit] is the habit to edit (null = new).
 * [prefill] is a ready draft for a new habit (Quick add "Open full form"); a blank id or colour is filled in.
 */
@Composable
fun HabitForm(habit: Habit?, onClose: () -> Unit, prefill: Habit? = null) {
    val app = LocalApp.current
    val state = appState()
    var h by remember {
        val base = Habit(id = Ids.uid(), name = "", color = TRACK_COLORS[state.habits.size % TRACK_COLORS.size], target = 1, log = emptyMap(), createdAt = Dates.today())
        mutableStateOf(
            habit ?: prefill?.let { p -> p.copy(id = p.id.ifBlank { base.id }, color = p.color.ifBlank { base.color }, createdAt = p.createdAt.ifBlank { base.createdAt }) } ?: base,
        )
    }
    var more by remember { mutableStateOf(habit != null && (habit.goalId != null || habit.areaId != null || habit.target > 1 || !habit.note.isNullOrEmpty())) }
    // the cue has a field of its own once "Something I already do" is chosen
    var cued by remember { mutableStateOf(!h.cue.isNullOrEmpty()) }
    val days = if (h.days.isNullOrEmpty()) listOf(0, 1, 2, 3, 4, 5, 6) else h.days!!

    fun save() {
        if (h.name.trim().isEmpty()) return
        val out = h.copy(
            name = h.name.trim(), days = if (days.size == 7) null else days,
            time = h.time?.takeIf { it.isNotEmpty() }, durationMin = if (!h.time.isNullOrEmpty()) h.durationMin else null,
            cue = h.cue?.trim()?.ifEmpty { null }, note = h.note?.trim()?.ifEmpty { null },
        )
        app.update { st ->
            val i = st.habits.indexOfFirst { it.id == out.id }
            st.copy(habits = if (i >= 0) st.habits.toMutableList().also { it[i] = com.lifora.app.ui.add.formEdit(habit, out, it[i]) } else st.habits + out)
        }
        app.toast("${if (habit != null) "Habit saved" else "Habit added"}${if (out.time != null) ", shown on the calendar" else ""}")
        onClose()
    }

    TSheet(if (habit != null) "Edit habit" else "New habit", onClose, footer = {
        FormFooter(onClose, "Save", { save() }, h.name.trim().isNotEmpty(), if (habit != null) "Delete" else null, {
            app.scope.launch {
                if (app.ask("Delete this habit?", "Its check-ins and streaks are deleted too.", ok = "Delete", danger = true)) {
                    app.delete("Habit deleted") { st -> st.copy(habits = st.habits.filter { it.id != h.id }) }
                    onClose()
                }
            }
        }, true, "Cancel", "Add a name")
    }) {
        LTextField(h.name, { h = h.copy(name = it) }, label = "Habit", placeholder = "e.g. Gym, Reading 20 pages, Water")
        WeekdaysField(days, { n -> if (n.isNotEmpty()) h = h.copy(days = n) }, label = "Which days")
        Grid2(
            { TimeField(h.time, { h = h.copy(time = it) }, label = "Time (optional)", hint = "Shows it on the calendar", optional = true) },
            if (!h.time.isNullOrEmpty()) ({ DurationField(h.durationMin, { h = h.copy(durationMin = it) }, label = "Length", hint = "How long it blocks on the calendar", start = h.time, max = 720) }) else null,
        )
        SelectField(
            listOf("" to "Nothing", CUE to "Something I already do") + Habits.canFollow(h.id, state.habits).map { it.id to it.name },
            h.after ?: if (cued) CUE else "",
            { v -> cued = v == CUE; h = h.copy(after = v.takeIf { it.isNotEmpty() && it != CUE }, cue = if (cued) h.cue else null) },
            label = "Comes after", hint = "Tie it to something you already do", placeholder = "Nothing",
        )
        if (cued) LTextField(h.cue ?: "", { h = h.copy(cue = it) }, label = "Your cue", placeholder = "e.g. After waking up, After lunch")
        Field("Colour") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                for (hex in TRACK_COLORS) {
                    val on = hex.equals(h.color, ignoreCase = true)
                    val c = parseHexColor(hex)
                    Box(
                        (if (IS_COMPUTER) Modifier.width(44.dp) else Modifier.weight(1f)).heightIn(min = Space.tap).clickable(role = Role.RadioButton) { h = h.copy(color = hex) }
                            .semantics { selected = on; contentDescription = com.lifora.app.ui.components.colourName(hex) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(if (IS_COMPUTER) 28.dp else 34.dp).clip(CircleShape).background(c).border(if (on) 2.dp else 1.dp, if (on) Lc.ink else Lc.line2, CircleShape), contentAlignment = Alignment.Center) {
                            if (on) Icon(Icons.Outlined.Check, null, tint = com.lifora.app.ui.components.onColor(c), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        MoreDetails(more, { more = it }) {
            val goals = state.goals.filter { it.done != true || it.id == h.goalId }
            if (goals.isNotEmpty()) SelectField(listOf("" to "None") + goals.map { it.id to it.name }, h.goalId ?: "", { h = h.copy(goalId = it.ifEmpty { null }) }, label = "Goal", placeholder = "None")
            Grid2(
                { AreaSelectField(state, h.areaId, { h = h.copy(areaId = it) }) },
                { NumberField(h.target, { h = h.copy(target = it ?: 1) }, label = "Times per day", hint = "e.g. 8 for glasses of water", min = 1, max = 50) },
            )
            LTextField(h.note ?: "", { h = h.copy(note = it) }, label = "Note", singleLine = false, minLines = 2)
            if (habit != null) GhostButton(if (habit.archived == true) "Restore" else "Archive", {
                app.archiveHabit(habit)
                onClose()
            }, Modifier.fillMaxWidth())
        }
    }
}
