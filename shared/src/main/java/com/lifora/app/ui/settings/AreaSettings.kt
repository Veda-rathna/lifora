package com.lifora.app.ui.settings

import com.lifora.app.ui.theme.Space
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Ids
import com.lifora.app.domain.nowIsoString
import com.lifora.app.model.LifeArea
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import kotlinx.coroutines.launch

/** Settings > Life areas (AreaBits.tsx AreaSettings): one row each; rename, colour, hide and delete are in "...". */
@Composable
fun AreaSettings() {
    val app = LocalApp.current
    val state = appState()
    var renaming by remember { mutableStateOf<String?>(null) }
    var colouring by remember { mutableStateOf<String?>(null) }
    fun change(id: String, f: (LifeArea) -> LifeArea) = app.update { s -> s.copy(lifeAreas = s.lifeAreas.map { if (it.id == id) f(it) else it }) }
    SCard {
        for (a in state.lifeAreas) key(a.id) {
            SItem(a.name, a.color, meta = if (a.hidden == true) "Hidden" else null, onClick = { renaming = a.id }, menu = listOf(
                    MoreItem("Rename", Icons.Outlined.Edit, { renaming = a.id }),
                    MoreItem("Colour", Icons.Outlined.Palette, { colouring = a.id }),
                    MoreItem(if (a.hidden == true) "Show" else "Hide", if (a.hidden == true) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        { change(a.id) { it.copy(hidden = if (it.hidden == true) null else true) } }),
                    MoreItem("Delete", Icons.Outlined.Delete, {
                        app.scope.launch {
                            if (app.ask("Delete ${a.name.ifEmpty { "this area" }}?", "Tasks, habits, goals and plans in it stay, but lose this area.", ok = "Delete", danger = true)) {
                                app.update { Areas.deleteArea(it, a.id) }
                                app.toast("Area deleted")
                            }
                        }
                    }, danger = true),
                ))
        }
        SBlock { SecondaryButton("Add area", {
            val id = Ids.uid()
            app.update { it.copy(lifeAreas = it.lifeAreas + LifeArea(id = id, name = "New area", color = "#4c78a8", createdAt = nowIsoString())) }
            renaming = id
        }, icon = Icons.Outlined.Add) }
    }
    Spacer(Modifier.height(Space.md))
    SCard { SwitchRow("Life area nudges", state.settings.areaNudge != false, { on -> app.update { it.copy(settings = it.settings.copy(areaNudge = on)) } }, desc = "Home tells you when an area has been quiet for a while") }
    state.lifeAreas.find { it.id == renaming }?.let { a -> NameDialog("Area name", a.name, { n -> change(a.id) { it.copy(name = n) } }, { renaming = null }) }
    state.lifeAreas.find { it.id == colouring }?.let { a -> ColorDialog(a.color, "${a.name} colour", { v -> change(a.id) { it.copy(color = v) } }, { colouring = null }) }
}
