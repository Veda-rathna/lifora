package com.lifora.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.lifora.app.domain.Templates
import com.lifora.app.model.TaskTemplate
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/** Settings > Templates (Templates.tsx TemplateSettings): rename and delete. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemplateSettings(initialEditing: String? = null) {
    val app = LocalApp.current
    val state = appState()
    var editing by remember { mutableStateOf(initialEditing) }
    var name by remember { mutableStateOf(initialEditing?.let { id -> Templates.allTemplates(state).find { it.id == id }?.name } ?: "") }
    val list = Templates.allTemplates(state)

    fun rename(tpl: TaskTemplate) {
        val n = name.trim()
        if (n.isEmpty()) return
        app.update { s ->
            if (s.templates.any { it.id == tpl.id }) s.copy(templates = s.templates.map { if (it.id == tpl.id) it.copy(name = n) else it })
            // a starter becomes the person's own copy once renamed
            else s.copy(templates = s.templates + tpl.copy(name = n, starter = null), settings = s.settings.copy(hiddenStarters = (s.settings.hiddenStarters ?: emptyList()) + tpl.id))
        }
        editing = null
    }

    fun remove(tpl: TaskTemplate) = app.scope.launch {
        if (!app.ask("Delete \"${tpl.name}\"?", "Tasks already made from it are not changed.", ok = "Delete", danger = true)) return@launch
        app.update { s ->
            if (tpl.starter == true) s.copy(settings = s.settings.copy(hiddenStarters = (s.settings.hiddenStarters ?: emptyList()) + tpl.id))
            else s.copy(templates = s.templates.filter { it.id != tpl.id })
        }
        app.toast("Template deleted")
    }

    SHead("Templates")
    SCard {
        if (list.isEmpty()) SBlock { Text("No templates yet. Open a task and choose Save as template.", style = MaterialTheme.typography.bodySmall, color = Lc.muted) }
        for (tpl in list) key(tpl.id) {
            if (editing == tpl.id) SBlock {
                LTextField(name, { name = it }, description = "Template name")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    PrimaryButton("Save", { rename(tpl) }, enabled = name.trim().isNotEmpty())
                    GhostButton("Cancel", { editing = null })
                }
            } else Row(
                Modifier.fillMaxWidth().topLine().heightIn(min = Space.row).padding(vertical = Space.xs),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tpl.name, style = MaterialTheme.typography.bodyLarge)
                    Text("${tpl.steps.size} ${if (tpl.steps.size == 1) "step" else "steps"}", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
                MoreMenu("More for ${tpl.name}", listOf(
                    MoreItem("Rename", Icons.Outlined.Sell, { name = tpl.name; editing = tpl.id }),
                    MoreItem("Delete", Icons.Outlined.Close, { remove(tpl) }, danger = true),
                ))
            }
        }
    }
}
