package com.lifora.app.ui.settings

import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Estimates
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.components.WeekdaysField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

internal val CONTROL_W = 160.dp

/** Settings > Planning (SettingsMore.tsx PlanSettings). */
@Composable
fun PlanSettings() {
    val app = LocalApp.current
    val state = appState()
    val s = state.settings
    val days = s.workDays?.takeIf { it.isNotEmpty() } ?: (0..6).toList()
    val ratio = Estimates.ratioLine(state)
    fun set(f: (com.lifora.app.model.Settings) -> com.lifora.app.model.Settings) = app.update { it.copy(settings = f(it.settings)) }
    SCard {
        SRow("Day starts", controlWidth = CONTROL_W) { TimeField(s.workStart ?: "09:00", { v -> if (v != null) set { it.copy(workStart = v) } }) }
        SRow("Day ends", controlWidth = CONTROL_W) { TimeField(s.workEnd ?: "21:00", { v -> if (v != null) set { it.copy(workEnd = v) } }) }
        SRow("Break between tasks", controlWidth = CONTROL_W) { SStepper(s.gapMin ?: 10, { v -> set { it.copy(gapMin = v) } }, min = 0, max = 120, step = 5, unit = "min") }
        SBlock(Modifier.found("Planning days")) {
            Text("Planning days", style = MaterialTheme.typography.bodyLarge)
            // at least one day stays on; all seven are stored as "every day"
            WeekdaysField(days, { n -> if (n.isNotEmpty()) set { it.copy(workDays = if (n.size == 7) null else n) } })
        }
        SRow("Finish early", desc = "Days to spare before a deadline", controlWidth = CONTROL_W) {
            SStepper(s.bufferDays ?: 2, { v -> set { it.copy(bufferDays = v) } }, min = 0, max = 30, unit = "days")
        }
        SwitchRow("Use my real task lengths", s.estimatePad == true, { on -> set { it.copy(estimatePad = on) } },
            desc = ratio ?: "Stretches Auto-plan estimates")
        ActionRow("Day types", { app.modal = ShellModal.DayTypes() }, desc = "College day, free day and others, each with its own hours and tasks")
    }
}
