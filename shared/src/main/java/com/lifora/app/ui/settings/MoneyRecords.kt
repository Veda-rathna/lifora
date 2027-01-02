package com.lifora.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lifora.app.domain.Edition
import com.lifora.app.domain.LifeOnly
import com.lifora.app.domain.Offline
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** How many money records of the person wait here for the app Money (domain/LifeOnly.kt). */
@Composable
private fun moneyRecords(): Int {
    val app = LocalApp.current
    val all by app.store.state.collectAsState()
    return remember(all) { if (Edition.money) 0 else LifeOnly.own(all) }
}

private const val TOLD = "money.moved"

/** On Home, until it is put away: nobody who kept their money in Lifora may think that it is gone. */
@Composable
internal fun MoneyMovedCard() {
    val app = LocalApp.current
    var open by remember { mutableStateOf(app.prefs.get(TOLD) == null) }
    val n = moneyRecords()
    if (!open || n == 0) return
    fun done() { app.prefs.set(TOLD, "1"); open = false }
    LCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            CardTitle("Money has an app of its own")
            Text(
                "Lifora no longer shows expenses, bills, subscriptions and accounts, and does not remind you of them. Nothing is deleted: your ${Offline.plural(n, "money record")} can move to the app Money.",
                style = MaterialTheme.typography.bodyMedium, color = Lc.muted,
            )
            BtnRow {
                GhostButton("Not now", ::done)
                SecondaryButton("Show me how", { done(); app.go(Tab.SETTINGS, "${SPage.BACKUP.key}:$MONEY_RECORDS") })
            }
        }
    }
}

internal const val MONEY_RECORDS = "Save them for Money"

/** In Settings > Backup and export, as long as there are any. [save] is "Download backup": the file holds everything, and Money takes only its own part of it. */
@Composable
internal fun MoneyRecordsCard(save: () -> Unit) {
    val n = moneyRecords()
    if (n == 0) return
    SHead("Your money records")
    SCard { ActionRow(MONEY_RECORDS, save, desc = "${Offline.plural(n, "record")} from before, kept here but not shown") }
    SNote("This saves a backup file. In the app Money, which is for Android so far, open Settings, then Backup and export, then Restore from file. It takes only the money, and nothing changes here.")
}
