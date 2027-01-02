package com.lifora.app.ui.assets

import com.lifora.app.ui.components.WallTile
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.lifora.app.domain.Dates
import com.lifora.app.domain.JsCompat
import com.lifora.app.domain.MaintInfo
import com.lifora.app.domain.Outlook
import com.lifora.app.model.Asset
import com.lifora.app.model.State
import com.lifora.app.ui.components.RoomCard
import com.lifora.app.ui.components.RoomLine
import com.lifora.app.ui.components.RoomWall
import com.lifora.app.ui.money.MonthsCard
import com.lifora.app.ui.money.SharesCard
import com.lifora.app.ui.money.fm
import com.lifora.app.ui.theme.Lc

// What Assets and Renewals of the computer app show under their lists (see ui/components/RoomCards.kt).

private const val LINES = 6

/** "3 days late", "Due 14 Jan", "Tomorrow", "In 1200 km": when a service is due, or null when nobody can say. */
internal fun dueWords(a: Asset, m: MaintInfo, ref: String): String? {
    val date = m.effectiveDate
    val left = m.remainingUnits?.let { JsCompat.round(it) }
    return when {
        date != null -> Dates.relative(date, ref).let { if (date < ref) Dates.diffDays(date, ref).let { n -> "$n day${if (n == 1) "" else "s"} late" } else if (Dates.diffDays(ref, date) >= 14) "Due $it" else it.replaceFirstChar(Char::uppercase) }
        left != null -> if (left >= 0) "In $left ${a.meterUnit ?: ""}" else "${-left} ${a.meterUnit ?: ""} over"
        else -> null
    }
}

/** Assets: which service comes next, and on which thing. */
@Composable
internal fun AssetsRoom(state: State, ref: String, columns: Int, onOpen: (String) -> Unit) {
    val next = remember(state, ref) { Outlook.services(state, ref) }
    val last = remember(state) { next.flatMap { s -> s.schedule.records.map { s to it } }.sortedByDescending { it.second.date }.take(LINES) }
    RoomWall("assets-room", columns, buildList<WallTile> {
        if (next.isNotEmpty()) add("service-due" to {
            RoomCard("Service due") {
                for (s in next.take(LINES)) RoomLine(s.schedule.title, s.asset.name, dueWords(s.asset, s.info, ref), when (s.info.status) { "overdue" -> Lc.bad; "due", "soon" -> Lc.warn; else -> Lc.muted }) { onOpen(s.asset.id) }
            }
        })
        if (last.isNotEmpty()) add("last-services" to {
            RoomCard("Last services") {
                for ((s, r) in last) RoomLine(s.schedule.title, listOfNotNull(Dates.nice(r.date, true), s.asset.name).joinToString(" \u00b7 "), null) { onOpen(s.asset.id) }
            }
        })
    })
}

/** Renewals: the last ones done. */
@Composable
internal fun RenewalsRoom(state: State, ref: String, columns: Int, onEdit: (String) -> Unit) {
    val last = remember(state) { state.renewals.flatMap { r -> r.history.map { r to it } }.sortedByDescending { it.second.date }.take(LINES) }
    RoomWall("renewals-room", columns, buildList<WallTile> {
        if (last.isNotEmpty()) add("last-renewed" to {
            RoomCard("Last renewed") { for ((r, h) in last) RoomLine(r.title, "${Dates.nice(h.date, true)} \u00b7 until ${Dates.nice(h.expires, true)}", null) { onEdit(r.id) } }
        })
    })
}
