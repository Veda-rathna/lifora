package com.lifora.app.ui.add

import com.lifora.app.domain.Edition
import androidx.compose.runtime.Composable
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.Task
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShellModal
import com.lifora.app.ui.shell.Tab

/** Shows the sheet for `LocalApp.current.add` (the Add menu or one form) and clears it on close. Mounted once in GlobalSheets. */
@Composable
fun AddHost() {
    val app = LocalApp.current
    val prefill = app.addPrefill
    val close = { app.add = null; app.addPrefill = null }
    when (app.add) {
        null -> {}
        AddKind.MENU -> AddMenu(
            onPick = { app.add = it }, money = Edition.money,
            // the typed sentence opens the Quick add sheet (preview card, Save)
            onQuick = { text -> app.add = null; app.modal = ShellModal.Quick(text) },
            onClose = close,
        )
        AddKind.MONEY_MENU -> AddMenu(
            onPick = { app.add = it },
            onQuick = { text -> app.add = null; app.modal = ShellModal.Quick(text) },
            onClose = close, money = true,
        )
        AddKind.TRANSFER -> com.lifora.app.ui.money.more.TransferForm(null, close)
        AddKind.ACCOUNT -> com.lifora.app.ui.money.more.AccountForm(null, onClose = close)
        AddKind.TASK -> TaskForm(null, close, prefill = prefill as? Task)
        AddKind.ASSET -> AssetForm(null, close, onSaved = { id -> if (app.inApp) app.go(Tab.ASSETS, id) })
        AddKind.SUB -> SubscriptionForm(null, close)
        AddKind.REPEAT -> RepeatForm(null, close)
        AddKind.BILL -> BillForm(null, close, prefill = prefill as? Task)
        AddKind.BUDGET -> com.lifora.app.ui.money.BudgetForm(null, close)
        AddKind.GOAL -> com.lifora.app.ui.track.GoalForm(null, close)
        AddKind.WISH -> com.lifora.app.ui.track.WishForm(null, close)
        AddKind.TOP_LIST -> com.lifora.app.ui.track.TopListForm(null, close)
        AddKind.RENEWAL -> com.lifora.app.ui.assets.RenewalForm(null, close)
        AddKind.EXPENSE -> ExpenseForm(null, close, initial = prefill as? ManualExpense)
        AddKind.INCOME -> IncomeForm(null, close, initial = prefill as? IncomeSource)
        AddKind.RECEIVED -> ReceivedForm(null, close, initial = prefill as? ReceivedMoney)
        AddKind.IMPORT -> com.lifora.app.ui.tasks.ImportPlan(close)
        AddKind.TEMPLATE -> com.lifora.app.ui.tasks.TemplatePicker(close)
        AddKind.HABIT -> com.lifora.app.ui.track.HabitForm(null, close, prefill = prefill as? com.lifora.app.model.Habit)
    }
}
