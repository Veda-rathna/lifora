package com.lifora.app.ui.money

import com.lifora.app.ui.components.WallTile
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Accounts
import com.lifora.app.domain.style
import com.lifora.app.domain.money
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Engine
import com.lifora.app.domain.Finance
import com.lifora.app.domain.Ledger
import com.lifora.app.domain.Outlook
import com.lifora.app.domain.Range
import com.lifora.app.domain.roundMoney
import com.lifora.app.model.PersonEntryKind
import com.lifora.app.model.State
import com.lifora.app.ui.components.BarsCard
import com.lifora.app.ui.components.RoomCard
import com.lifora.app.ui.components.RoomLine
import com.lifora.app.ui.components.RoomWall
import com.lifora.app.ui.components.monthName
import com.lifora.app.ui.theme.Lc

// What the Money pages of the computer app show under their lists (see ui/components/RoomCards.kt).

private const val LINES = 6

private fun whole(n: Double, state: State) = fm(Math.round(n).toDouble(), state)

/** Bars of months, each with its amount under the mouse. The empty months before the first amount are left out, down to six. */
@Composable
internal fun MonthsCard(title: String, note: String, all: List<Outlook.Month>, state: State) {
    val months = all.drop(all.indexOfFirst { it.amount > 0 }.coerceIn(0, maxOf(0, all.size - 6)))
    BarsCard(title, note, months.map { maxOf(0.0, it.amount) }, months.map { monthName(it.month) }, months.map { "${monthName(it.month)} ${it.month.take(4)}, ${whole(it.amount, state)}" })
}

/** Names with a bar and an amount, the largest first. */
@Composable
internal fun SharesCard(title: String, note: String?, rows: List<Pair<String, Double>>, state: State) = RoomCard(title, note) {
    val most = maxOf(1.0, rows.maxOf { it.second })
    val w = columnWidth(rows.map { whole(it.second, state) }, MaterialTheme.typography.bodyMedium)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { rows.forEachIndexed { k, (name, n) -> BarRow(name, n / most, whole(n, state), w, top = k == 0) } }
}

/** Bills, repeating expenses or subscriptions: when the money leaves, what a year of it looks like, and the last payments. [from] holds only the ones the page is about. */
@Composable
internal fun BillsRoom(state: State, ref: String, columns: Int, from: State = state, donut: WallTile? = billsDonut(state)) {
    val soon = remember(state, ref) { Outlook.billsUntil(from, Dates.addDays(ref, 30), ref) }
    val soonRows = Outlook.onceIfOften(soon)
    val months = remember(state, ref) { Outlook.billMonths(from, 12, ref) }
    val paid = remember(state) { Engine.expenses(from).filter { it.source == "subscription" || it.source == "task" || it.source == "repeat" }.take(LINES) }
    RoomWall("bills-room", columns, buildList<WallTile> {
        if (donut != null) add(donut)
        if (soon.isNotEmpty()) add("next-30-days" to {
            RoomCard("Next 30 days", whole(soon.sumOf { it.amount }, state)) { for (o in soonRows.take(LINES)) RoomLine(o.label, day(o.date, ref), fm(o.amount, state)) }
        })
        if (months.any { it.amount > 0 }) add("by-month" to { MonthsCard("By month", "Next 12 months, ${whole(months.sumOf { it.amount }, state)}", months, state) })
        if (paid.isNotEmpty()) add("last-payments" to { RoomCard("Last payments") { for (e in paid) RoomLine(e.label, Dates.nice(e.date), fm(e.amount, state)) } })
    })
}

private fun day(date: String, ref: String): String = if (Dates.diffDays(ref, date) in 0..1) Dates.relative(date, ref).replaceFirstChar { it.uppercase() } else Dates.nice(date)

/** Income: a year of it, where it came from, and what is on its way. */
@Composable
internal fun IncomeRoom(state: State, ref: String, columns: Int) {
    val months = remember(state, ref) { Outlook.incomeMonths(state, 12, ref) }
    val next = remember(state, ref) { Finance.expectedIncome(state, Range(ref, Dates.addDays(ref, 90))) }
    RoomWall("income-room", columns, buildList<WallTile> {
        if (months.any { it.amount > 0 }) add("income-by-month" to { MonthsCard("Income by month", "Last 12 months, ${whole(months.sumOf { it.amount }, state)}", months, state) })
        incomeDonut(state, ref)?.let { add(it) }
        if (next.isNotEmpty()) add("expected" to { RoomCard("Expected", "Next 3 months") { for (e in next.take(LINES)) RoomLine(e.name, day(e.date, ref), fm(e.amount, state)) } })
    })
}

/** Accounts: what moved last, and what came in and went out. */
@Composable
internal fun AccountsRoom(state: State, columns: Int, onOpen: (String) -> Unit) {
    val rows = remember(state) { Accounts.latest(state) }
    val chart = accountsDonut(state)
    if (rows.isEmpty()) { if (chart != null) RoomWall("accounts-room", columns, listOf(chart)); return }
    val names = state.accounts.associateBy { it.id }
    val months = Finance.monthsBack(6)
    val real = rows.filter { it.kind != "transfer" }
    // months are added up in the main currency
    fun Accounts.Entry.main() = names[accountId]?.let { Accounts.inMain(state, it, delta) } ?: 0.0
    fun by(sign: Int) = months.map { r -> Outlook.Month(Dates.monthKey(r.from), roundMoney(real.filter { Finance.inRange(it.date.take(10), r) && it.delta * sign > 0 }.sumOf { it.main() * sign })) }
    val came = by(1); val went = by(-1)
    RoomWall("accounts-room", columns, buildList<WallTile> {
        if (chart != null) add(chart)
        add("latest-activity" to {
            RoomCard("Latest activity") {
                for (e in rows.take(8)) RoomLine(e.title, "${Dates.nice(e.date)} \u00b7 ${names[e.accountId]?.name ?: ""}", (if (e.delta > 0) "+" else MINUS) + (names[e.accountId]?.style(state) ?: state.settings.money).format(Math.abs(e.delta)), if (e.delta > 0) Lc.ok else Lc.ink) { onOpen(e.accountId) }
            }
        })
        add("this-month" to {
            val into = came.last().amount; val out = went.last().amount
            RoomCard("This month") {
                RoomLine("Money in", null, fm(into, state), if (into > 0) Lc.ok else Lc.ink)
                RoomLine("Money out", null, fm(out, state))
                RoomLine(if (into >= out) "More in than out" else "More out than in", null, fm(Math.abs(into - out), state))
            }
        })
        // one month alone says nothing next to the card above
        if (went.count { it.amount > 0 } > 1) add("money-out" to { MonthsCard("Money out", "Last 6 months", went, state) })
        if (came.count { it.amount > 0 } > 1) add("money-in" to { MonthsCard("Money in", "Last 6 months", came, state) })
    })
}

/** Budgets: what no budget watches, and how the spending went by day and by month. */
@Composable
internal fun BudgetsRoom(state: State, columns: Int) {
    val ref = Dates.today()
    val spent = remember(state, ref) { Engine.expenses(state) }
    val month = Finance.periodRange("month", ref)
    val days = (0 until Dates.diffDays(month.from, month.to) + 1).map { Dates.addDays(month.from, it) }
    val byDay = spent.groupBy { it.date.take(10) }.mapValues { (_, l) -> l.sumOf { it.amount } }
    val months = Finance.monthsBack(6, ref).map { r -> Outlook.Month(Dates.monthKey(r.from), roundMoney(spent.filter { Finance.inRange(it.date.take(10), r) }.sumOf { it.amount })) }
    RoomWall("budgets-room", columns, buildList<WallTile> {
        if (days.any { (byDay[it] ?: 0.0) > 0 }) add("spending-this-month" to {
            BarsCard("Spending this month", whole(months.last().amount, state), days.map { byDay[it] ?: 0.0 }, days.map { Dates.short(it) }, days.map { "${Dates.short(it)}, ${whole(byDay[it] ?: 0.0, state)}" })
        })
        if (months.any { it.amount > 0 }) add("all-spending-by-month" to { MonthsCard("All spending by month", "Last 6 months", months, state) })
        unbudgetedDonut(state, ref)?.let { add(it) }
    })
}

/** Savings: how the total grew, and the last money in and out. */
@Composable
internal fun SavingsRoom(state: State, columns: Int) {
    val ref = Dates.today()
    val months = remember(state, ref) { Outlook.savedMonths(state, 12, ref) }
    val last = remember(state) { state.savingsGoals.flatMap { g -> g.deposits.map { it to g.name } }.sortedByDescending { it.first.date }.take(LINES) }
    val chart = savingsDonut(state)
    if (last.isEmpty()) return
    val grew = months.last().amount - months.first().amount
    RoomWall("savings-room", columns, listOfNotNull<WallTile>(
        chart,
        "saved-in-all" to { MonthsCard("Saved in all", if (grew > 0) "${whole(grew, state)} more in a year" else "Last 12 months", months, state) },
        "last-money" to {
            RoomCard("Last money in and out") {
                for ((p, name) in last) RoomLine(name, Dates.nice(p.date, true), (if (p.amount >= 0) "+" else MINUS) + fm(Math.abs(p.amount), state), if (p.amount >= 0) Lc.ok else Lc.ink)
            }
        },
    ))
}

/** Owed: what was given and paid back last, whoever it was. */
@Composable
internal fun OwedRoom(state: State, columns: Int, onOpen: (String) -> Unit) {
    val last = remember(state.people) { state.people.flatMap { p -> p.entries.map { p to it } }.sortedByDescending { it.second.date }.take(8) }
    val back = state.people.filter { !it.dueDate.isNullOrEmpty() && Ledger.personBalance(it) != 0.0 }.sortedBy { it.dueDate }.take(LINES)
    val ref = Dates.today()
    RoomWall("owed-room", columns, buildList<WallTile> {
        owedToYouDonut(state)?.let { add(it) }
        youOweDonut(state)?.let { add(it) }
        if (last.isNotEmpty()) add("latest" to {
            RoomCard("Latest") {
                for ((p, e) in last) {
                    val into = e.kind == PersonEntryKind.REPAID || e.kind == PersonEntryKind.BORROWED
                    val what = when (e.kind) { PersonEntryKind.LENT -> "You gave"; PersonEntryKind.REPAID -> "Paid you back"; PersonEntryKind.BORROWED -> "You borrowed"; else -> "You paid back" }
                    RoomLine(p.name, listOfNotNull(what, Dates.nice(e.date), e.note?.takeIf { it.isNotEmpty() }).joinToString(" \u00b7 "), (if (into) "+" else MINUS) + fm(e.amount, state), if (into) Lc.ok else Lc.ink) { onOpen(p.id) }
                }
            }
        })
        if (back.isNotEmpty()) add("to-be-settled-by" to {
            RoomCard("To be settled by") {
                for (p in back) {
                    val b = Ledger.personBalance(p)
                    val late = p.dueDate!! < ref
                    RoomLine(p.name, (if (late) "Was due " else "") + Dates.nice(p.dueDate, true), fm(Math.abs(b), state), if (b > 0) Lc.ok else Lc.bad, if (late) Lc.bad else Lc.muted) { onOpen(p.id) }
                }
            }
        })
    })
}

/** Groups: the last shared expenses, and who should pay whom. */
@Composable
internal fun GroupsRoom(state: State, columns: Int, onOpen: (String) -> Unit) {
    val live = state.groups.filter { it.archived != true }
    val last = remember(state.groups) { live.flatMap { g -> g.expenses.map { g to it } }.sortedByDescending { it.second.date }.take(8) }
    val pay = remember(state.groups) { live.flatMap { g -> Ledger.settleUp(Ledger.groupBalances(g)).map { g to it } }.take(8) }
    RoomWall("groups-room", columns, buildList<WallTile> {
        if (last.isNotEmpty()) add("latest-shared-expenses" to {
            RoomCard("Latest shared expenses") {
                for ((g, x) in last) {
                    val who = if (x.paidBy == Ledger.ME) "You" else g.members.find { it.id == x.paidBy }?.name ?: "Someone"
                    RoomLine(if (x.kind == "expense") x.title else x.title.ifEmpty { "Settled up" }, listOf(Dates.nice(x.date), g.name, if (x.kind == "expense") "$who paid" else "$who settled").distinct().joinToString(" \u00b7 "), fm(x.amount, state)) { onOpen(g.id) }
                }
            }
        })
        if (pay.isNotEmpty()) add("to-settle-up" to {
            RoomCard("To settle up") {
                for ((g, t) in pay) {
                    fun name(id: String, first: Boolean) = if (id == Ledger.ME) (if (first) "You" else "you") else g.members.find { it.id == id }?.name ?: "Someone"
                    RoomLine("${name(t.from, true)} ${if (t.from == Ledger.ME) "pay" else "pays"} ${name(t.to, false)}", g.name, fm(t.amount, state), if (t.to == Ledger.ME) Lc.ok else if (t.from == Ledger.ME) Lc.bad else Lc.ink) { onOpen(g.id) }
                }
            }
        })
    })
}
