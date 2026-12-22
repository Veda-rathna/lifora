package com.lifora.app.domain

import com.lifora.app.domain.JsRegex.re
import com.lifora.app.model.State
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer

/** One search result (web `Hit`). [kind] and [tab] are the web strings. */
data class Hit(val kind: String, val id: String, val title: String, val sub: String, val tab: String, val focus: String, val score: Int)

data class TagCount(val tag: String, val count: Int)

/** Global search across everything, ported from src/lib/search.ts. "#tag" narrows to tasks with that tag. */
object Search {
    private val RECEIVED_WORD = mapOf("onetime" to "One-time money", "gift" to "Gift", "refund" to "Refund", "cashback" to "Cashback", "reimbursed" to "Reimbursed")

    private val COMBINING = Regex("[\u0300-\u036f]")
    private fun norm(s: String): String = COMBINING.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFKD), "")

    private val TAG_HASHES = Regex("^#+")
    private val TAG_BAD = Regex("[^a-z0-9\u0b80-\u0bff_-]+")
    private val TAG_DASHES = re("^-+|-+$")

    fun normTag(s: String): String {
        val x = TAG_DASHES.replace(TAG_BAD.replace(TAG_HASHES.replace(norm(s), ""), "-"), "")
        return x.take(30)
    }

    /** Every tag in use with its count, most used first. */
    fun allTags(st: State): List<TagCount> {
        val m = LinkedHashMap<String, Int>()
        for (t in st.tasks) for (g in t.tags ?: emptyList()) m[g] = (m[g] ?: 0) + 1
        return m.map { TagCount(it.key, it.value) }.sortedWith { a, b ->
            if (a.count != b.count) b.count - a.count else JsCompat.localeCompare(a.tag, b.tag)
        }
    }

    /** Number.prototype formatting of Intl.NumberFormat('en-IN', { style: 'currency', maximumFractionDigits: n % 1 ? 2 : 0 }). */
    private fun fmtAmount(n: Double, currency: String = "INR"): String {
        if (n.isNaN()) return InputsParse.currencySymbol(currency) + "NaN"
        if (n.isInfinite()) return (if (n < 0) "-" else "") + InputsParse.currencySymbol(currency) + "\u221e"
        val frac = n % 1.0 != 0.0
        val bd = BigDecimal(n.toString()).abs().setScale(if (frac) 2 else 0, RoundingMode.HALF_UP)
        val plain = bd.toPlainString()
        val whole = plain.substringBefore('.')
        val fr = if ('.' in plain) "." + plain.substringAfter('.') else ""
        val grouped = if (whole.length > 3) whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3) else whole
        val sym = InputsParse.currencySymbol(currency)
        val sign = if (n < 0 && bd.signum() != 0) "-" else ""
        return sign + (if (sym == currency.uppercase() && sym.length > 1) "$sym\u00a0" else sym) + grouped + fr
    }

    private val SPACES = re("""\s+""")

    fun searchAll(st: State, query: String, limit: Int = 40): List<Hit> {
        val words = SPACES.split(norm(query)).filter { it.isNotEmpty() }
        val tags = words.filter { it.startsWith("#") && it.length > 1 }.map { normTag(it) }
        val terms = words.filter { !it.startsWith("#") }
        val wordRe = terms.associateWith { w -> re("""\b${JsRegex.escape(w)}\b""") }
        val startRe = terms.associateWith { w -> re("""\b${JsRegex.escape(w)}""") }
        if (terms.isEmpty() && tags.isEmpty()) return emptyList()
        val hits = ArrayList<Hit>()
        fun score(title: String, rest: String): Int {
            val T = norm(title)
            val R = norm(rest)
            var n = 0
            for (w in terms) {
                n += when {
                    wordRe.getValue(w).containsMatchIn(T) -> 7
                    T.startsWith(w) -> 6
                    startRe.getValue(w).containsMatchIn(T) -> 4
                    T.contains(w) -> 3
                    R.contains(w) -> 1
                    else -> return 0
                }
            }
            return if (n != 0) n else 1
        }
        fun add(kind: String, id: String, title: String, sub: String, tab: String, focus: String, rest: String, tagList: List<String>? = null) {
            if (tags.isNotEmpty() && !(tagList != null && tags.all { it in tagList })) return
            val s = score(title, rest)
            if (s != 0) hits.add(Hit(kind, id, title, sub, tab, focus, s + (if (tags.isNotEmpty()) 2 else 0)))
        }
        // [a, b, undefined].join(' ') turns null/undefined into ''
        fun join(vararg xs: String?): String = xs.joinToString(" ") { it ?: "" }
        val currency = st.settings.currency
        val cat = st.categories.associate { it.id to it.name }
        for (t in st.tasks) {
            val sub = listOfNotNull(
                if (t.status == "active") (if (!t.dueDate.isNullOrEmpty()) "Due ${Dates.nice(t.dueDate)}" else "No date") else if (t.status == "done") "Done" else "Archived",
                t.categoryId?.takeIf { it.isNotEmpty() }?.let { cat[it] },
                *((t.tags ?: emptyList()).map { "#$it" }).toTypedArray(),
            ).filter { it.isNotEmpty() }.joinToString(" · ")
            add("task", t.id, t.title, sub, "tasks", t.id,
                (listOf(t.notes, cat[t.categoryId ?: ""]) + (t.tags ?: emptyList()) + (t.attachments ?: emptyList()).map { it.name }).joinToString(" ") { it ?: "" }, t.tags ?: emptyList())
        }
        if (tags.isNotEmpty()) return hits.sortedByDescending { it.score }.take(limit)
        for (a in st.assets) add("asset", a.id, a.name, listOfNotNull(a.make, a.model, a.identifier).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "Asset" }, "assets", a.id, join(a.make, a.model, a.identifier, a.notes))
        for (s in st.subscriptions) add("subscription", s.id, s.name, "Subscription · ${s.status}", "money", s.id, join(s.notes, s.paymentLabel))
        for (i in st.incomes) add("income", i.id, i.name, "Income", "money", i.id, i.notes ?: "")
        for (r in st.received) {
            val word = RECEIVED_WORD[r.kind]
            val title = if (!r.from.isNullOrEmpty()) (if (r.kind == "onetime" || word == null) "From ${r.from}" else "${word ?: "Received"} from ${r.from}") else word ?: "Received money"
            add("received", r.id, title, "Received · ${Dates.nice(r.date, true)} · ${fmtAmount(r.amount, currency)}", "money", r.id, join(r.note, r.kind, "received"))
        }
        for (e in st.manualExpenses) add("expense", e.id, e.note?.takeIf { it.isNotEmpty() } ?: "Expense", "Expense · ${Dates.nice(e.date, true)} · ${fmtAmount(e.amount, currency)}", "money", e.id, cat[e.categoryId ?: ""] ?: "")
        for (p in st.plans) add("plan", p.id, p.name, "Plan", "tasks", "plans", "")
        for (r in st.renewals) add("renewal", r.id, r.title, "Renewal · ${if (r.notRenewing == true) "not renewing" else "expires ${Dates.nice(r.expires, true)}"}", "assets", r.id, join(r.provider, r.number, r.notes, r.kind))
        val moved = Accounts.moved(st)
        for (a in st.accounts) if (a.archived != true) add("account", a.id, a.name, "${if (a.liability) "Owed" else "Account"} · ${fmtAmount(Accounts.balance(a, moved), currency)}", "money", a.id, a.kind)
        for (g in st.goals) add("lifegoal", g.id, g.name, if (g.done == true) "Goal · done" else if (!g.targetDate.isNullOrEmpty()) "Goal · by ${Dates.nice(g.targetDate, true)}" else "Goal", "track", g.id, g.note ?: "")
        for (h in st.habits) add("habit", h.id, h.name, "Habit", "track", h.id, "")
        for (g in st.savingsGoals) add("goal", g.id, g.name, "Savings goal", "money", g.id, "")
        for (p in st.people) {
            val b = Ledger.personBalance(p)
            add("person", p.id, p.name, if (b > 0) "Owes you ${fmtAmount(b, currency)}" else if (b < 0) "You owe ${fmtAmount(-b, currency)}" else "Settled", "money", p.id,
                (listOf(p.note) + p.entries.map { it.note }).joinToString(" ") { it ?: "" })
        }
        for (g in st.groups) {
            add("group", g.id, g.name, "Group · ${g.members.size} people", "money", g.id, g.members.joinToString(" ") { it.name })
            for (x in g.expenses) if (x.kind == "expense") add("expense", x.id, x.title, "${g.name} · ${Dates.nice(x.date, true)} · ${fmtAmount(x.amount, currency)}", "money", x.id, g.name)
        }
        for (t in st.trades) add("trade", t.id, t.symbol, "Trade · ${if (t.exitPrice == null) "open" else "closed"} · ${Dates.nice(t.entryDate, true)}", "money", t.id, join(t.strategy, t.notes, t.market))
        // stable sort, like Array#sort
        return hits.sortedWith { a, b -> if (a.score != b.score) b.score - a.score else JsCompat.localeCompare(a.title, b.title) }.take(limit)
    }
}
