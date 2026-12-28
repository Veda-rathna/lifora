package com.lifora.app.domain

import com.lifora.app.model.Account
import com.lifora.app.model.Foreign
import com.lifora.app.model.State
import kotlin.math.floor

/**
 * Cash, bank accounts and cards whose balance moves with what you add. The web app does not have this: it keeps the
 * extra fields as they are and shows [Account.balance], the figure typed in.
 *
 * [Account.balance] is the figure the person typed, true at the end of the day [Account.asOf] as far as they had entered things. What is
 * linked to the account after that (an `accountId` on an expense, a receipt, received money, a subscription payment or a paid bill,
 * and every transfer) moves it. Entries dated before that day are already in the figure. For that day itself [Account.counted] is the
 * sum of the entries that were there when the figure was typed; it only holds while [Account.countedOn] is still [Account.asOf], because
 * the web app can type in a new figure without knowing about it. Nothing is written to the account when an entry is added, edited
 * or deleted, so two devices adding expenses at the same time never overwrite each other's balance.
 */
object Accounts {

    /** Kinds you pay from day to day. */
    val SPEND = listOf("cash", "bank", "card", "other")

    /** One movement of an account, in the currency of that account. [delta] > 0: money in, < 0: money out. [kind]: expense, income, received, subscription, task, transfer. */
    data class Entry(val id: String, val date: String, val title: String, val kind: String, val delta: Double, val accountId: String)

    /** Every movement of every account up to [ref], in no particular order. */
    private fun all(st: State, ref: String): List<Entry> {
        val out = mutableListOf<Entry>()
        val main = st.settings.currency
        val codes = st.accounts.associate { it.id to it.code(st) }
        fun put(acc: String?, id: String, date: String, title: String, kind: String, delta: Double) {
            if (!acc.isNullOrEmpty() && delta != 0.0 && date.take(10) <= ref) out += Entry(id, date, title, kind, delta, acc)
        }
        // [amount] is in the main currency. An account in another one moves by what was really paid; the forms see to it that this is in its currency.
        // Where it is not (an older Lifora linked the two) the last rate has to do
        fun add(acc: String?, id: String, date: String, title: String, kind: String, amount: Double, sign: Int, f: Foreign?) {
            val code = codes[acc] ?: main
            val n = if (code == main) amount else if (f != null && f.holds(amount) && f.code == code) f.amount else Foreigns.rate(st, code)?.let { Foreigns.turn(amount, 1 / it, code) } ?: 0.0
            put(acc, id, date, title, kind, n * sign)
        }
        for (e in st.manualExpenses) add(e.accountId, e.id, e.date, e.note?.takeIf { it.isNotEmpty() } ?: st.categories.find { it.id == e.categoryId }?.name ?: "Expense", "expense", e.amount, -1, e.foreign)
        for (i in st.incomes) for (r in i.receipts) add(r.accountId, r.id, r.date, i.name, "income", r.amount, 1, r.foreign)
        for (r in st.received) add(r.accountId, r.id, r.date, if (r.from.isNullOrEmpty()) "Received money" else "From ${r.from}", "received", r.amount, 1, r.foreign)
        for (s in st.subscriptions) for (p in s.payments) add(p.accountId, p.id, p.date, s.name, "subscription", p.amount, -1, p.foreign)
        for (t in st.tasks) for (c in t.history) add(c.accountId, c.id, c.doneDate, t.title, "task", c.cost ?: 0.0, -1, c.foreign)
        for (c in st.hiddenCosts) add(c.accountId, c.id, c.date, Hidden.COST_NAME, "task", c.amount, -1, c.foreign)
        fun name(id: String) = st.accounts.find { it.id == id }?.name ?: "another account"
        for (t in st.transfers) {
            put(t.from, t.id, t.date, "To ${name(t.to)}", "transfer", -t.amount)
            put(t.to, t.id, t.date, "From ${name(t.from)}", "transfer", arrived(st, t))
        }
        return out
    }

    /** What [t] brought to the account it went to, in that one's currency. */
    fun arrived(st: State, t: com.lifora.app.model.Transfer): Double {
        val a = st.accounts.find { it.id == t.from }?.code(st); val b = st.accounts.find { it.id == t.to }?.code(st)
        if (a == null || b == null || a == b) return t.amount
        t.arrived?.takeIf { it.of == t.amount }?.let { return it.amount }
        val x = Foreigns.rate(st, a); val y = Foreigns.rate(st, b)
        return if (x == null || y == null) 0.0 else Foreigns.turn(t.amount, x / y, b)
    }

    /** What moved the accounts that are in use, newest first. A transfer shows once, on the account it left. */
    fun latest(st: State, ref: String = Dates.today()): List<Entry> {
        val live = live(st).map { it.id }.toSet()
        return all(st, ref).filter { it.accountId in live && !(it.kind == "transfer" && it.delta > 0 && st.transfers.any { t -> t.id == it.id && t.from in live }) }.sortedByDescending { it.date }
    }

    /** What moved [accountId], newest first. */
    fun entries(st: State, accountId: String, ref: String = Dates.today()): List<Entry> = all(st, ref).filter { it.accountId == accountId }.sortedByDescending { it.date }

    /** Account id to what moved it from the day its balance was typed in (money in minus money out). */
    fun moved(st: State, ref: String = Dates.today()): Map<String, Double> {
        val from = st.accounts.associate { it.id to it.asOf }
        val m = HashMap<String, Double>()
        for (e in all(st, ref)) if (e.date.take(10) >= (from[e.accountId] ?: continue)) m[e.accountId] = (m[e.accountId] ?: 0.0) + e.delta
        return m
    }

    /** An entry on [date] is already part of the balance typed in for [a]. */
    fun beforeBalance(a: Account, date: String): Boolean = date.take(10) < a.asOf

    /** Account id to the day it last changed: typed in, or moved by an entry. */
    fun lastChange(st: State, ref: String = Dates.today()): Map<String, String> {
        val m = HashMap<String, String>()
        for (a in st.accounts) m[a.id] = a.asOf
        for (e in all(st, ref)) { val d = m[e.accountId]; if (d == null || e.date > d) m[e.accountId] = e.date }
        return m
    }

    /** The balance now, in the currency of the account. For money you owe (a card, a loan) spending makes it bigger. */
    fun balance(a: Account, moved: Map<String, Double>): Double {
        val since = (moved[a.id] ?: 0.0) - (a.counted?.takeIf { a.countedOn == a.asOf } ?: 0.0)
        return roundMoney(if (a.liability) a.balance - since else a.balance + since)
    }

    /** What the balance of [a] is in the main currency, at the last rate. Null while that is not known. Everything that adds accounts up uses this. */
    fun worth(st: State, a: Account, moved: Map<String, Double>): Double? = inMain(st, a, balance(a, moved))

    /** [amount] of the account [a] in the main currency. */
    fun inMain(st: State, a: Account, amount: Double): Double? = if (a.code(st) == st.settings.currency) amount else Foreigns.rate(st, a.code(st))?.let { Foreigns.turn(amount, it, st.settings.currency) }

    fun balance(st: State, a: Account, ref: String = Dates.today()): Double = balance(a, moved(st, ref))

    /** [a] with the balance typed in as [value]: what is linked to it on or before [asOf] is part of that figure. */
    fun withBalance(st: State, a: Account, value: Double, asOf: String): Account {
        val sameDay = all(st, asOf).filter { it.accountId == a.id && it.date.take(10) == asOf }.sumOf { it.delta }
        val counted = roundMoney(sameDay).takeIf { it != 0.0 }
        return a.copy(balance = value, asOf = asOf, counted = counted, countedOn = asOf.takeIf { counted != null })
    }

    fun live(st: State): List<Account> = st.accounts.filter { it.archived != true }

    /** Accounts to pay from, cash and banks first. */
    fun payable(st: State): List<Account> = live(st).filter { it.kind in SPEND }.sortedBy { it.liability }

    /** Accounts money can come into. */
    fun receivable(st: State): List<Account> = payable(st).filter { !it.liability }

    /** What you can spend: cash, banks and wallets. */
    fun inHand(st: State, ref: String = Dates.today()): Double { val m = moved(st, ref); return roundMoney(receivable(st).sumOf { worth(st, it, m) ?: 0.0 }) }

    /** Those of [list] that amounts in [code] (null: the main currency) can come from or go to without a second amount. */
    fun kept(st: State, list: List<Account>, code: String? = null): List<Account> = list.filter { it.code(st) == (code ?: st.settings.currency) }

    /** The account a new expense in [code] starts with: the one used last, else the first. Null when there is none. */
    fun defaultFrom(st: State, code: String? = null): String? {
        val can = kept(st, payable(st), code)
        val last = st.manualExpenses.firstOrNull { e -> can.any { it.id == e.accountId } }?.accountId
        return last ?: can.firstOrNull { !it.liability }?.id ?: can.firstOrNull()?.id
    }

    /** The account new income starts with: the one that got money last, else the first bank, else the first of any kind. */
    fun defaultInto(st: State, code: String? = null): String? {
        val can = kept(st, receivable(st), code)
        val last = (st.incomes.flatMap { i -> i.receipts.map { it.date to it.accountId } } + st.received.map { it.date to it.accountId })
            .filter { (_, id) -> can.any { it.id == id } }.maxByOrNull { it.first }?.second
        return last ?: can.firstOrNull { it.kind == "bank" }?.id ?: can.firstOrNull()?.id
    }
}
