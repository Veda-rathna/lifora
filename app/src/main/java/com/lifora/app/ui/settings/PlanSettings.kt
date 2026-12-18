package com.lifora.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Estimates
import com.lifora.app.ui.components.NumberField
import com.lifora.app.ui.components.TimeField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private val WD = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
private val WD_FULL = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
internal val CONTROL_W = 208.dp

/** Settings > Planning (SettingsMore.tsx PlanSettings). */
@Composable
fun PlanSettings() {
    val app = LocalApp.current
    val state = appState()
    val s = state.settings
    val days = s.workDays?.takeIf { it.isNotEmpty() } ?: (0..6).toList()
    val ratio = Estimates.ratioLine(state)
    fun set(f: (com.lifora.app.model.Settings) -> com.lifora.app.model.Settings) = app.update { it.copy(settings = f(it.settings)) }
    SHead("Planning")
    SCard {
        SRow("Day starts", controlWidth = CONTROL_W) { TimeField(s.workStart ?: "09:00", { v -> if (v != null) set { it.copy(workStart = v) } }) }
        SRow("Day ends", controlWidth = CONTROL_W) { TimeField(s.workEnd ?: "21:00", { v -> if (v != null) set { it.copy(workEnd = v) } }) }
        SRow("Break between tasks", desc = "Free time Auto-plan leaves after each task", controlWidth = CONTROL_W) {
            NumberField(s.gapMin ?: 10, { v -> set { it.copy(gapMin = v ?: 0) } }, min = 0, max = 120, step = 5, unit = "min")
        }
        SRow("Planning days", desc = "Days Auto-plan may fill", controlWidth = 360.dp, stackBelow = 560.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (i in 0..6) {
                    val on = i in days
                    Box(
                        Modifier.weight(1f).heightIn(min = Space.tap).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Checkbox) {
                            val n = if (on) days - i else (days + i).sorted()
                            // at least one day stays on; all seven are stored as "every day"
                            if (n.isNotEmpty()) set { it.copy(workDays = if (n.size == 7) null else n) }
                        }.semantics { selected = on; contentDescription = WD_FULL[i] },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            WD[i], style = MaterialTheme.typography.labelMedium, color = if (on) Lc.onAccent else Lc.ink, textAlign = TextAlign.Center, maxLines = 1,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Lc.accent else Lc.panel2)
                                .border(1.dp, if (on) androidx.compose.ui.graphics.Color.Transparent else Lc.line2, RoundedCornerShape(10.dp))
                                .wrapCenter(),
                        )
                    }
                }
            }
        }
        SwitchRow("Use my real task lengths", s.estimatePad == true, { on -> set { it.copy(estimatePad = on) } },
            desc = "Auto-plan stretches estimates by how long tasks really take" + (if (ratio != null) "\n$ratio" else ""))
    }
}

private fun Modifier.wrapCenter(): Modifier = this.then(Modifier.padding(vertical = 9.dp))
