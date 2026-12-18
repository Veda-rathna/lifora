package com.lifora.app.ui.add

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.domain.Ids
import com.lifora.app.model.Task
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab

/** Shows the sheet for `LocalApp.current.add` (the Add menu or one form) and clears it on close. Mounted once in GlobalSheets. */
@Composable
fun AddHost() {
    val app = LocalApp.current
    var quickTask by remember { mutableStateOf<Task?>(null) }
    val close = { app.add = null; quickTask = null }
    when (app.add) {
        null -> {}
        AddKind.MENU -> AddMenu(
            onPick = { app.add = it },
            // TODO(quick): hand the text to the quick add preview instead of the plain task form
            onQuick = { text -> quickTask = Task(id = Ids.uid(), title = text, dueDate = today(), reminders = app.state.settings.taskReminders, createdAt = today()); app.add = AddKind.TASK },
            onClose = close,
        )
        AddKind.TASK -> TaskForm(null, close, prefill = quickTask)
        AddKind.ASSET -> AssetForm(null, close, onSaved = { id -> app.go(Tab.ASSETS, id) })
        AddKind.SUB -> SubscriptionForm(null, close)
        AddKind.EXPENSE -> ExpenseForm(null, close)
        AddKind.INCOME -> IncomeForm(null, close)
        AddKind.RECEIVED -> ReceivedForm(null, close)
        // TODO(import): ImportPlan (inventory 3.8) and TemplatePicker (3.9) open from here once ported.
        AddKind.IMPORT, AddKind.TEMPLATE -> close()
    }
}
