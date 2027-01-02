package com.lifora.app.ui.sheets

import com.lifora.app.domain.Edition
import androidx.compose.runtime.Composable
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.ShellModal

/** Shows the global sheet for `LocalApp.current.modal` (search, quick add, today summary, auto-plan) what a task's menu opened, and the "This keeps slipping" offer. */
@Composable
fun ModalHost() {
    val app = LocalApp.current
    val close = { app.modal = null }
    // always here, so it can fade out again
    SearchSheet(close, open = app.modal == ShellModal.Search)
    when (val m = app.modal) {
        null, ShellModal.Search -> {}
        ShellModal.Today -> TodaySheet(close)
        is ShellModal.Voice -> VoiceSheet(m.money || Edition.money, close)
        is ShellModal.Quick -> QuickSheet(m.text, close)
        is ShellModal.AutoPlan -> AutoPlanSheet(m.taskIds, m.days, close)
        is ShellModal.DayTypes -> DayTypesSheet(m.date, close)
    }
    com.lifora.app.ui.tasks.TaskAskHost()
    app.pushOffer?.let { PushOfferSheet(it) { app.pushOffer = null } }
}
