package com.lifora.app.domain

import com.lifora.app.model.Account
import com.lifora.app.model.Foreign
import com.lifora.app.model.Rate
import com.lifora.app.model.State
import com.lifora.app.model.SubStatus
import com.lifora.app.model.TaskStatus
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/** The rates of one day: how much of each currency one US dollar was. [day] is the day they were asked for. */
@kotlinx.serialization.Serializable
data class RateTable(val day: String, val per: Map<String, Double>) {
    /** What one [from] is in [to]; null when one of them has no rate. */
    fun rate(from: String, to: String): Double? {
        if (from == to) return 1.0
        val a = per[from]; val b = per[to]
        return if (a == null || b == null || a <= 0 || b <= 0) null else b / a
    }
}

/**
 * Amounts in other currencies. The rule that keeps everything else simple: the `amount` of an entry is always in the main currency, worked out once with the rate of its day, so totals,
 * budgets and charts know nothing of this and an old month never changes. What was really paid stands beside it ([Foreign]). Only an account is kept in its own currency
 * ([Account.currency]); its worth follows the last rate ([State.rates]). What still comes (a subscription, a bill, an income) follows the rate too, and each payment gets that of its day.
 *
 * Pure functions; the rates come from data/RateBook.
 */
object Foreigns {
    /** [amount] with [rate], in the decimals of [into]. */
    fun turn(amount: Double, rate: Double, into: String): Double =
        BigDecimal((amount * rate).toString()).setScale(Currencies.of(into).digits, RoundingMode.HALF_UP).toDouble()

    /** [parts], whatever they are counted in, as parts of [total] in the currency [code]. They add up to exactly [total]: the largest one takes what rounding leaves. */
    fun split(parts: Map<String, Double>, total: Double, code: String): Map<String, Double> {
        val sum = parts.values.sum()
        if (sum <= 0) return parts
        val out = parts.mapValuesTo(LinkedHashMap()) { turn(it.value / sum, total, code) }
        val most = out.maxByOrNull { it.value }!!.key
        out[most] = roundMoney(out.getValue(most) + total - out.values.sum())
        return out
    }

    /** The same foreign amount once more, for a payment made from [f]; the rate of its day follows. */
    fun again(f: Foreign?, amount: Double?): Foreign? = f?.takeIf { it.holds(amount) }?.copy(about = true, own = null)

    /** "$20", or null when the entry was in the main currency (or an older Lifora changed its amount since). */
    fun text(f: Foreign?, amount: Double?): String? = f?.takeIf { it.holds(amount) }?.let { MoneyStyle.of(it.code).format(it.amount) }

    /** [text] for the small line of a list; says when the amount beside it is not final. */
    fun meta(f: Foreign?, amount: Double?): String? = text(f, amount)?.let { if (f?.about == true) "$it, rate follows" else it }

    fun main(st: State): String = st.settings.currency

    /** What one [code] is worth now in the main currency; null while no rate is known. */
    fun rate(st: State, code: String?): Double? =
        if (code == null || code == main(st)) 1.0 else st.rates.find { it.id == code && it.into == main(st) }?.rate

    /** The other currencies whose rate is needed every day: those of accounts, and of what still comes. */
    fun inUse(st: State): Set<String> {
        val out = LinkedHashSet<String>()
        for (a in st.accounts) a.currency?.let { out += it }
        for (s in st.subscriptions) if (s.status != SubStatus.CANCELLED) s.foreign?.takeIf { it.holds(s.amount) }?.let { out += it.code }
        for (i in st.incomes) if (i.active) i.foreign?.takeIf { it.holds(i.amount) }?.let { out += it.code }
        for (t in st.tasks) if (t.status == TaskStatus.ACTIVE) t.foreign?.takeIf { it.holds(t.amount) }?.let { out += it.code }
        return out - main(st)
    }

    /** Every other currency in the data, the ones used last first: what the list of currencies offers first. */
    fun known(st: State): List<String> {
        val seen = ArrayList<Pair<String, String>>()
        for (e in st.manualExpenses) e.foreign?.let { seen += e.date to it.code }
        for (r in st.received) r.foreign?.let { seen += r.date to it.code }
        for (g in st.groups) for (x in g.expenses) x.foreign?.let { seen += x.date to it.code }
        return (seen.sortedByDescending { it.first }.map { it.second } + inUse(st)).distinct() - main(st)
    }

    /** Nothing in another currency: then Lifora asks nobody for a rate. */
    fun none(st: State): Boolean = inUse(st).isEmpty() && known(st).isEmpty() && days(st, "9999-12-31").isEmpty()

    // ---- going through everything that can hold a foreign amount ----

    private data class Now(val amount: Double, val foreign: Foreign?)

    /** [past] is asked for what was paid on a day, [coming] for what repeats or is still due. `mine` says that the account behind it is in the main currency, `live` that it is not over. */
    private fun each(st: State, past: (n: Double, f: Foreign?, day: String, mine: Boolean) -> Now?, coming: (n: Double, f: Foreign?, mine: Boolean, live: Boolean) -> Now?): State {
        val other = st.accounts.filter { it.currency != null && it.currency != main(st) }.mapTo(HashSet()) { it.id }
        fun own(id: String?) = !id.isNullOrEmpty() && id !in other
        fun <T> List<T>.change(f: (T) -> T): List<T> { var any = false; val l = map { x -> f(x).also { if (it !== x) any = true } }; return if (any) l else this }
        return st.copy(
            manualExpenses = st.manualExpenses.change { e -> past(e.amount, e.foreign, e.date, own(e.accountId))?.let { e.copy(amount = it.amount, foreign = it.foreign) } ?: e },
            received = st.received.change { e -> past(e.amount, e.foreign, e.date, own(e.accountId))?.let { e.copy(amount = it.amount, foreign = it.foreign) } ?: e },
            subscriptions = st.subscriptions.change { s ->
                val payments = s.payments.change { p -> past(p.amount, p.foreign, p.date, own(p.accountId))?.let { p.copy(amount = it.amount, foreign = it.foreign) } ?: p }
                val n = coming(s.amount, s.foreign, own(s.accountId), s.status != SubStatus.CANCELLED)
                if (n == null && payments === s.payments) s else s.copy(amount = n?.amount ?: s.amount, foreign = if (n != null) n.foreign else s.foreign, payments = payments)
            },
            incomes = st.incomes.change { i ->
                val receipts = i.receipts.change { p -> past(p.amount, p.foreign, p.date, own(p.accountId))?.let { p.copy(amount = it.amount, foreign = it.foreign) } ?: p }
                val n = coming(i.amount, i.foreign, own(i.accountId), i.active)
                if (n == null && receipts === i.receipts) i else i.copy(amount = n?.amount ?: i.amount, foreign = if (n != null) n.foreign else i.foreign, receipts = receipts)
            },
            tasks = st.tasks.change { t ->
                val history = t.history.change { c -> c.cost?.let { cost -> past(cost, c.foreign, c.doneDate, own(c.accountId)) }?.let { c.copy(cost = it.amount, foreign = it.foreign) } ?: c }
                val n = t.amount?.let { coming(it, t.foreign, own(t.accountId), t.status == TaskStatus.ACTIVE) }
                if (n == null && history === t.history) t else t.copy(amount = n?.amount ?: t.amount, foreign = if (n != null) n.foreign else t.foreign, history = history)
            },
            groups = st.groups.change { g ->
                val expenses = g.expenses.change { x ->
                    past(x.amount, x.foreign, x.date, false)?.let { n ->
                        val typed = if (x.foreign?.holds(x.amount) == true) x.parts ?: x.shares else x.shares
                        x.copy(
                            amount = n.amount, foreign = n.foreign, shares = x.shares?.let { split(typed ?: it, n.amount, n.foreign?.into ?: main(st)) },
                            parts = typed?.takeIf { n.foreign != null && x.shares != null }?.let { p -> split(p, n.foreign!!.amount, n.foreign.code) },
                        )
                    } ?: x
                }
                if (expenses === g.expenses) g else g.copy(expenses = expenses)
            },
        )
    }

    /** Whether [f] still needs a rate: it was worked out without one, or for another main currency. */
    private fun open(f: Foreign?, amount: Double, into: String) = f != null && f.holds(amount) && (f.about == true || f.into != into)

    /** The days whose rates are missing; a day that is not over yet counts as [today]. */
    fun days(st: State, today: String): Set<String> {
        val out = LinkedHashSet<String>()
        each(st, { n, f, d, _ -> if (open(f, n, main(st)) && f!!.code != main(st)) out += minOf(d.take(10), today); null }, { _, _, _, _ -> null })
        return out
    }

    /**
     * [st] with every rate that is known by now: payments get the one of their day ([of]), accounts and what still comes the last one ([now]). Changes nothing else, and
     * nothing at all when there is nothing new. What still comes follows only from half a percent on, so that it is not written again every day.
     */
    fun settle(st: State, today: String, now: RateTable?, of: (day: String) -> RateTable?): State {
        val into = main(st)
        fun new(f: Foreign, t: RateTable?): Now? {
            val v = turn(f.amount, t?.rate(f.code, into) ?: return null, into)
            return if (v <= 0) null else Now(v, Foreign(f.code, f.amount, v, into))
        }
        val done = each(st, { n, f, d, _ ->
            if (!open(f, n, into)) null else if (f!!.code == into) Now(f.amount, null) else new(f, of(minOf(d.take(10), today)))
        }, { n, f, _, live ->
            if (f == null || !f.holds(n)) null else if (f.code == into) Now(f.amount, null)
            else new(f, now)?.takeIf { open(f, n, into) || live && abs(it.amount - n) > n * 0.005 }
        })
        val old = st.rates.associateBy { it.id }
        val rates = inUse(done).sorted().mapNotNull { c ->
            val r = now?.rate(c, into) ?: return@mapNotNull old[c]
            old[c]?.takeIf { it.into == into && it.rate == r } ?: Rate(c, into, r, now.day)
        }
        return if (rates == st.rates) done else done.copy(rates = rates)
    }

    // ---- another main currency ----

    /** There are amounts that a new main currency would have to deal with. */
    fun hasAmounts(st: State): Boolean = st.accounts.isNotEmpty() || Engine.expenses(st).isNotEmpty() || st.subscriptions.isNotEmpty() || st.incomes.isNotEmpty() || st.received.isNotEmpty() ||
        st.budgets.isNotEmpty() || st.savingsGoals.isNotEmpty() || st.people.isNotEmpty() || st.groups.any { it.expenses.isNotEmpty() } || st.trades.isNotEmpty() || st.netWorthSnaps.isNotEmpty() ||
        st.bin.any { b -> b.tasks.any { t -> (t.amount ?: 0.0) != 0.0 || t.history.any { (it.cost ?: 0.0) != 0.0 } } } || st.tasks.any { (it.amount ?: 0.0) != 0.0 } || st.assets.any { it.purchasePrice != null || it.currentValue != null } || st.renewals.any { it.cost != null }

    /**
     * Everything in the new main currency [to], with one [rate] for all of it: so what was twice as much stays twice as much. Each entry keeps what was really paid beside it, and an
     * account stays in the currency it is kept in. The rates of [State.rates] follow with [settle].
     */
    fun convert(st: State, to: String, rate: Double): State = Bin.along(st) { all(it, to, rate) }

    private fun all(st: State, to: String, rate: Double): State {
        val was = main(st)
        if (was == to) return st
        fun m(n: Double) = turn(n, rate, to)
        fun Double?.m() = this?.let(::m)
        fun entry(n: Double, f: Foreign?, mine: Boolean): Now? {
            if (n == 0.0) return null
            val held = f?.takeIf { it.holds(n) }
            // the very amount that was paid in the new currency, not one that went there and back
            if (held?.code == to) return Now(held.amount, if (mine) Foreign(was, n, held.amount, to) else null)
            val v = m(n)
            return Now(v, if (held != null && !mine) held.copy(value = v, into = to) else Foreign(was, n, v, to))
        }
        val s = each(st, { n, f, _, mine -> entry(n, f, mine) }, { n, f, mine, _ -> entry(n, f, mine) })
        return s.copy(
            accounts = s.accounts.map { a -> a.copy(currency = (a.currency ?: was).takeIf { it != to }) },
            assets = s.assets.map { it.copy(purchasePrice = it.purchasePrice.m(), currentValue = it.currentValue.m()) },
            schedules = s.schedules.map { x -> x.copy(records = x.records.map { it.copy(cost = it.cost.m()) }) },
            budgets = s.budgets.map { it.copy(amount = m(it.amount)) },
            savingsGoals = s.savingsGoals.map { g -> g.copy(target = m(g.target), deposits = g.deposits.map { it.copy(amount = m(it.amount)) }) },
            bucket = s.bucket.map { it.copy(cost = it.cost.m()) },
            people = s.people.map { p -> p.copy(entries = p.entries.map { it.copy(amount = m(it.amount)) }) },
            // a price of one piece can be far below one cent
            trades = s.trades.map { t -> t.copy(entryPrice = roundMoney(t.entryPrice * rate), exitPrice = t.exitPrice?.let { roundMoney(it * rate) }, lastPrice = t.lastPrice?.let { roundMoney(it * rate) }, fees = t.fees.m()) },
            renewals = s.renewals.map { r -> r.copy(cost = r.cost.m(), history = r.history.map { it.copy(cost = it.cost.m()) }) },
            netWorthSnaps = s.netWorthSnaps.map { n -> n.copy(total = m(n.total), assets = m(n.assets), liabilities = m(n.liabilities), parts = n.parts.mapValues { m(it.value) }) },
            notifications = s.notifications.map { n -> n.copy(body = SAID.replace(n.body) { x -> x.value.toDoubleOrNull()?.let { MoneyStyle.of(to).raw(m(it)).replace(',', '.') } ?: x.value }) },
            settings = s.settings.copy(currency = to, moneySign = null, moneyPlace = null, moneyNumbers = null, moneyDecimals = null),
        )
    }

    /** The amounts in the stored text of a reminder (see [MoneyStyle.inSentence]). */
    private val SAID = Regex("""^\d+(?:\.\d+)?(?= due on | left for | will be charged)|(?<=^Spent |spend )\d+(?= of \d+$)|(?<= of )\d+$""")
}

/** The currency [a] is kept in. */
fun Account.code(st: State): String = currency ?: st.settings.currency
/** How the amounts of [a] are written: the person's own way when it is the main currency. */
fun Account.style(st: State): MoneyStyle = if (code(st) == st.settings.currency) st.settings.money else MoneyStyle.of(code(st))
