package com.lifora.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Ids
import com.lifora.app.domain.nowIsoString
import com.lifora.app.model.LifeArea
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.Pill
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/** Settings > Life areas (AreaBits.tsx AreaSettings). */
@Composable
fun AreaSettings() {
    val app = LocalApp.current
    val state = appState()
    fun change(id: String, f: (LifeArea) -> LifeArea) = app.update { s -> s.copy(lifeAreas = s.lifeAreas.map { if (it.id == id) f(it) else it }) }
    SHead("Life areas")
    SCard {
        for (a in state.lifeAreas) key(a.id) {
            var text by remember { mutableStateOf(a.name) }
            Row(
                Modifier.fillMaxWidth().topLine().padding(vertical = Space.xs).heightIn(min = Space.row),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                ColorDot(a.color, "${a.name} colour") { v -> change(a.id) { it.copy(color = v) } }
                Box(Modifier.weight(1f).onFocusChanged { f ->
                    if (!f.hasFocus && text.isBlank()) { text = "New area"; change(a.id) { it.copy(name = "New area") } }
                }) {
                    LTextField(text, { t -> text = t; change(a.id) { it.copy(name = t) } }, description = "Area name")
                }
                if (a.hidden == true) Pill("Hidden")
                MoreMenu("More for ${a.name.ifEmpty { "this area" }}", listOf(
                    MoreItem(if (a.hidden == true) "Show" else "Hide", if (a.hidden == true) Icons.Outlined.PlayCircleOutline else Icons.Outlined.PauseCircleOutline,
                        { change(a.id) { it.copy(hidden = if (it.hidden == true) null else true) } }),
                    MoreItem("Delete", Icons.Outlined.Close, {
                        app.scope.launch {
                            if (app.ask("Delete ${a.name.ifEmpty { "this area" }}?", "Tasks, habits, goals and plans in it stay, but lose this area.", ok = "Delete", danger = true)) {
                                app.update { Areas.deleteArea(it, a.id) }
                                app.toast("Area deleted")
                            }
                        }
                    }, danger = true),
                ))
            }
        }
        SBlock {
            SecondaryButton("Add area", {
                app.update { it.copy(lifeAreas = it.lifeAreas + LifeArea(id = Ids.uid(), name = "New area", color = "#4c78a8", createdAt = nowIsoString())) }
            }, icon = Icons.Outlined.Add)
        }
    }
}
