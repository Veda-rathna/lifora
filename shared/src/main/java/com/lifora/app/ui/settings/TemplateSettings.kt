package com.lifora.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.lifora.app.domain.Templates
import com.lifora.app.model.TaskTemplate
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.tasks.TemplateForm
import com.lifora.app.ui.tasks.deleteTemplate
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Settings > Templates: make, edit and delete task templates. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemplateSettings() {
    val app = LocalApp.current
    val state = appState()
    var editing by remember { mutableStateOf<TaskTemplate?>(null) }
    var adding by remember { mutableStateOf(false) }
    val list = Templates.allTemplates(state)

    SCard {
        if (list.isEmpty()) SBlock { Text("No templates yet.", style = MaterialTheme.typography.bodySmall, color = Lc.muted) }
        for (tpl in list) key(tpl.id) {
            Row(
                Modifier.fillMaxWidth().topLine().clickable(role = Role.Button) { editing = tpl }.heightIn(min = Space.row).padding(vertical = Space.xs),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tpl.name, style = MaterialTheme.typography.bodyLarge)
                    Text(Templates.summary(tpl), style = MaterialTheme.typography.bodySmall, color = Lc.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                MoreMenu("More for ${tpl.name}", listOf(
                    MoreItem("Edit", Icons.Outlined.Edit, { editing = tpl }),
                    MoreItem("Delete", Icons.Outlined.Delete, { deleteTemplate(app, tpl) }, danger = true),
                ))
            }
        }
        SBlock {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                SecondaryButton("New template", { adding = true }, icon = Icons.Outlined.Add)
                if (Templates.missingStarters(state).isNotEmpty()) GhostButton("Bring back deleted starters", { app.update { Templates.restoreStarters(it) } })
            }
        }
    }
    SNote("To use one, start a new task and press From template.")
    if (adding) TemplateForm(null) { adding = false }
    editing?.let { TemplateForm(it) { editing = null } }
}
