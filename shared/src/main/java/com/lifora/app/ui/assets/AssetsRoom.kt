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

/** Assets: which service comes next, on which thing, and what the services cost. */
@Composable
internal fun AssetsRoom(state: State, ref: String, columns: Int, onOpen: (String) -> Unit) {
    val next = remember(state, ref) { Outlook.services(state, ref) }
    val months = remember(state, ref) { Outlook.serviceMonths(state, 12, ref) }
    val last = remember(state) { next.flatMap { s -> s.schedule.records.map { s to it } }.sortedByDescending { it.second.date }.take(LINES) }
    val cost = remember(state) { next.groupBy { it.asset.id }.map { (_, l) -> l[0].asset.name to l.sumOf { s -> s.schedule.records.sumOf { it.cost ?: 0.0 } } }.filter { it.second > 0 }.sortedByDescending { it.second }.take(8) }
    RoomWall("assets-room", columns, buildList<WallTile> {
        if (next.isNotEmpty()) add("service-due" to {
            RoomCard("Service due") {
                for (s in next.take(LINES)) RoomLine(s.schedule.title, s.asset.name, dueWords(s.asset, s.info, ref), when (s.info.status) { "overdue" -> Lc.bad; "due", "soon" -> Lc.warn; else -> Lc.muted }) { onOpen(s.asset.id) }
            }
        })
        if (months.any { it.amount > 0 }) add("service-costs" to { MonthsCard("Service costs", "Last 12 months, ${fm(months.sumOf { it.amount }, state)}", months, state) })
        if (last.isNotEmpty()) add("last-services" to {
            RoomCard("Last services") {
                for ((s, r) in last) RoomLine(s.schedule.title, listOfNotNull(Dates.nice(r.date, true), s.asset.name).joinToString(" \u00b7 "), r.cost?.takeIf { it > 0 }?.let { fm(it, state) }) { onOpen(s.asset.id) }
            }
        })
        if (cost.size > 1) add("service-costs-by-asset" to { SharesCard("Service costs by asset", "In all", cost, state) })
    })
}

/** Renewals: what the next year costs, month by month, and the last ones done. */
@Composable
internal fun RenewalsRoom(state: State, ref: String, columns: Int, onEdit: (String) -> Unit) {
    val months = remember(state, ref) { Outlook.renewalMonths(state, 12, ref) }
    val year = remember(state, ref) { Outlook.renewalsUntil(state, Dates.addMonths(ref, 12), ref).filter { it.amount > 0 } }
    val last = remember(state) { state.renewals.flatMap { r -> r.history.map { r to it } }.sortedByDescending { it.second.date }.take(LINES) }
    RoomWall("renewals-room", columns, buildList<WallTile> {
        if (months.any { it.amount > 0 }) add("cost-by-month" to { MonthsCard("Cost by month", "Next 12 months, ${fm(months.sumOf { it.amount }, state)}", months, state) })
        if (year.size > 1) add("what-costs-most" to { SharesCard("What costs most", "Next 12 months", year.groupBy { it.label }.map { (n, l) -> n to l.sumOf { it.amount } }.sortedByDescending { it.second }.take(8), state) })
        if (last.isNotEmpty()) add("last-renewed" to {
            RoomCard("Last renewed") { for ((r, h) in last) RoomLine(r.title, "${Dates.nice(h.date, true)} \u00b7 until ${Dates.nice(h.expires, true)}", h.cost?.takeIf { it > 0 }?.let { fm(it, state) }) { onEdit(r.id) } }
        })
    })
}
