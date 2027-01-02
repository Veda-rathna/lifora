package com.lifora.app.domain

import com.lifora.app.model.Account
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ManualExpense
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.Payment
import com.lifora.app.model.PersonEntry
import com.lifora.app.model.PersonEntryKind
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.State

/** What one spoken money entry can be. [LENT] to [PAID_BACK] go to Money > Owed. */
enum class TalkKind(val label: String) {
    EXPENSE("Expense"), INCOME("Income"), RECEIVED("Received money"), TRANSFER("Transfer"), LENT("You lent"), REPAID("They paid you back"),
    BORROWED("You borrowed"), PAID_BACK("You paid back"), SAVING("Savings");

    val owed get() = this == LENT || this == REPAID || this == BORROWED || this == PAID_BACK
}

/** Something said, as the app read it. */
sealed interface Heard {
    /** [what] is the note of an expense or an owed entry, the name of an income, or who received money is from. */
    data class Money(
        val kind: TalkKind, val amount: Double, val date: String, val what: String = "", val person: String = "", val categoryId: String? = null,
        val accountId: String? = null, val toId: String? = null, val goalId: String? = null, val type: String = "onetime",
        /** false: nothing in the words said what kind it is, an expense was assumed */
        val sure: Boolean = true,
        /** the words it was read from */
        val text: String = "",
    ) : Heard

    /** Not a money entry that happened: a task, habit or a bill that is still to come. Read by [Quick]. */
    data class Other(val parsed: Parsed, val text: String) : Heard
}

/**
 * Reads money entries the way people say them, several in one go: "Petrol 500 and milk 60", "Lent Kumar two thousand",
 * "Withdrew 5000 from HDFC", "Yesterday groceries 1200 by card". Rule-based, on the phone, no server.
 * [Spoken.clean] prepares the words; anything planned or repeating is left to [Quick.parseEntry].
 */
object MoneyTalk {
    private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)
    private val SPACES = Regex("""\s+""")
    private const val WD = "sunday|monday|tuesday|wednesday|thursday|friday|saturday"
    private const val MON = "january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sept|sep|oct|nov|dec"
    /** whole words, also next to Tamil letters */
    private const val L = """(?<![\p{L}\p{M}\d])"""
    private const val R = """(?![\p{L}\p{M}\d])"""
    private fun w(p: String) = rx("$L(?:$p)$R")

    /* ---------- reading ---------- */

    /** Reads [text]. [money]: said on a money page, so words without an amount are an entry that is not finished yet, not a task. */
    fun read(text: String, ref: String, st: State, money: Boolean = true): List<Heard> {
        if (!Edition.money) return if (text.isBlank()) emptyList() else listOf(other(text.trim(), ref, st))
        val style = st.settings.money
        val s = Spoken.clean(text, style)
        if (s.isBlank()) return emptyList()
        // a plan ("Pay rent 15k on 5th every month", "call Ravi tomorrow") is one sentence for the plain-words reader
        if (planned(s)) return listOf(other(s, ref, st))
        val parts = pieces(s, style)
        if (parts.none { amountAt(it, style) != null }) return if (money) cutDate(s, ref).let { (words, date, _) -> listOf(entry(words, ref, st).copy(date = date ?: ref, text = words)) } else listOf(other(s, ref, st))

        // a day said at the very start or end is for all of them
        val dated = parts.map { cutDate(it, ref) }
        val shared = dated.first().second?.takeIf { dated.first().third == Spot.START } ?: dated.last().second?.takeIf { dated.last().third == Spot.END }
        val out = mutableListOf<Heard>()
        for ((words, date, _) in dated) for (one in splitMore(words, style)) {
            var e = entry(one, ref, st).copy(date = date ?: shared ?: ref, text = one)
            // "lent Kumar 500 and Ravi 300": the second one is lent too
            val before = out.lastOrNull() as? Heard.Money
            if (!e.sure && before != null && before.sure && (before.kind.owed || before.kind == TalkKind.RECEIVED) && e.what.isNotEmpty() && ' ' !in e.what) {
                e = if (before.kind.owed) e.copy(kind = before.kind, person = known(e.what, st) ?: e.what, what = "", sure = true, categoryId = null, accountId = null) else e.copy(kind = before.kind, sure = true, accountId = before.accountId)
            }
            out += e
        }
        // on Home a bare number can also be a task ("Chapter 12 revision"): the plain-words reader decides
        val only = out.singleOrNull() as? Heard.Money
        if (!money && only != null && !only.sure && '₹' !in s) {
            val q = Quick.parseEntry(s, ref, st)
            if (q !is Parsed.Expense) return listOf(Heard.Other(q, s))
        }
        return out
    }

    private fun other(s: String, ref: String, st: State) = Heard.Other(Quick.parseEntry(s, ref, st), s)

    private val PAST = w("spent|paid|bought|gave|got|received|took|lent|borrowed|sent|transferred|withdrew|credited|ordered|returned|repaid|saved|deposited|yesterday")
    private val PLAN = w("""every|each|tomorrow|tmrw|next (?:week|month|year|$WD)|remind(?: me)?|reminder|due|need to|have to|has to|must|should""")
    private val REPEATS = w("daily|weekly|monthly|yearly|annually|quarterly")
    private val PAY_ON = rx("""^pay$R.*$L(?:on (?:the )?\d{1,2}(?:st|nd|rd|th)|on (?:$WD)|\d{1,2}(?:st|nd|rd|th))$R""")
    private fun planned(s: String): Boolean = PLAN.containsMatchIn(s) || (!PAST.containsMatchIn(s) && (REPEATS.containsMatchIn(s) || PAY_ON.containsMatchIn(s)))

    /* ---------- amounts and pieces ---------- */

    private val NUMBER = Regex("""^₹?\d[\d,.']*(?:k|thousand|l|lacs?|lakhs?|cr|crores?)?$""", RegexOption.IGNORE_CASE)
    private val TRAIL = Regex("""[.,;:!?]+$""")
    private val MONTH = rx("^(?:$MON)$")
    private val NOT_MONEY_AFTER = setOf("at", "room", "no", "number", "flat", "class", "chapter", "page")

    private val THINGS = setOf(
        "bags", "bag", "litre", "litres", "liter", "liters", "piece", "pieces", "packet", "packets", "tickets", "ticket", "bottles", "bottle", "boxes", "box", "plates", "plate", "kilo", "kilos", "gram", "grams", "ml",
        "eggs", "shirts", "books", "persons", "nights", "trips", "units", "coconuts", "loads",
    )

    private class Amount(val at: Int, val value: Double, val marked: Boolean)

    private fun amounts(words: List<String>, style: MoneyStyle): List<Amount> = words.mapIndexedNotNull { i, raw ->
        val t = TRAIL.replace(raw, "")
        if (!NUMBER.matches(t)) return@mapIndexedNotNull null
        val v = (InputsParse.parseAmountText(t, style) as? ParsedAmount.Value)?.value?.takeIf { it > 0 } ?: return@mapIndexedNotNull null
        if (t.startsWith("₹") || t.last().isLetter()) return@mapIndexedNotNull Amount(i, v, true)
        val next = TRAIL.replace(words.getOrNull(i + 1).orEmpty().lowercase(), "")
        val prev = words.getOrNull(i - 1).orEmpty().lowercase()
        // a count, a date, a room or a phone number
        if (next in Quick.UNIT_WORDS || next in THINGS || next == "%" || next == "percent" || MONTH.matches(next) || MONTH.matches(prev) || prev in NOT_MONEY_AFTER || t.count { it.isDigit() } >= 9 && ',' !in t) null
        else Amount(i, v, false)
    }

    /** The one amount of a piece: the one with a currency word or k / lakh, else the biggest number ("2 shirts 1500"). */
    private fun amountAt(s: String, style: MoneyStyle): Amount? {
        val a = amounts(SPACES.split(s.trim()), style)
        return a.firstOrNull { it.marked } ?: a.maxByOrNull { it.value }
    }

    private val JOINTS = rx("""[,;]\s+|\.\s+|\s+(?:and then|and also|and|then|also|plus|&)\s+""")

    /** Cuts at "and", commas and full stops, but only where every part has its own amount ("tea and snacks 80" stays one). */
    private fun pieces(s: String, style: MoneyStyle): List<String> {
        val text = TRAIL.replace(s, "")
        val cuts = mutableListOf<Pair<String, String>>() // the joint before it, the words
        var at = 0
        var joint = ""
        for (m in JOINTS.findAll(text)) { cuts += joint to text.substring(at, m.range.first); joint = m.value; at = m.range.last + 1 }
        cuts += joint to text.substring(at)
        val out = mutableListOf<String>()
        var hold = "" // words still waiting for their amount
        for ((i, c) in cuts.withIndex()) {
            val (j, t) = c
            if (t.isBlank()) continue
            val has = amountAt(t, style) != null
            val next = cuts.getOrNull(i + 1)?.second?.trim()
            // "500 for tea and snacks and 200 for auto": the snacks belong to what came before
            val back = !has && hold.isEmpty() && out.isNotEmpty() && (next == null || amounts(SPACES.split(next), style).any { it.at <= 1 } && amounts(SPACES.split(out.last().trim()), style).any { it.at <= 1 })
            when {
                back -> out[out.size - 1] = out.last() + j + t
                has -> { out += if (hold.isEmpty()) t else hold + j + t; hold = "" }
                else -> hold = if (hold.isEmpty()) t else hold + j + t
            }
        }
        if (hold.isNotEmpty()) { if (out.isEmpty()) out += hold else out[out.size - 1] = out.last() + " " + hold }
        return out.map { it.trim() }
    }

    /** "petrol 500 milk 60" and "500 petrol 60 milk", said without a pause word. */
    private fun splitMore(s: String, style: MoneyStyle): List<String> {
        val words = SPACES.split(s.trim())
        val all = amounts(words, style).filter { it.marked || it.value >= 10 }
        val use = if (all.any { it.marked }) all.filter { a -> a.marked || a.at == words.size - 1 && words.getOrNull(a.at - 2)?.lowercase() !in setOf("for", "on") } else all
        if (use.size < 2) return listOf(s)
        fun hasWords(l: List<String>) = strip(l.joinToString(" ")).any { it.isLetter() }
        val at = use.map { it.at }
        // the words come first: "petrol 500 | milk 60"
        val first = at.mapIndexed { i, p -> words.subList(if (i == 0) 0 else at[i - 1] + 1, p + 1) }
        if (at.last() == words.size - 1 && first.all { hasWords(it.dropLast(1)) }) return first.map { it.joinToString(" ") }
        // the amount comes first: "spent 500 petrol | 60 milk"
        val second = at.mapIndexed { i, p -> words.subList(if (i == 0) 0 else p, at.getOrNull(i + 1) ?: words.size) }
        if (second.all { hasWords(it.filterIndexed { k, w -> !(NUMBER.matches(w) && k <= at.first()) }) }) return second.map { it.joinToString(" ") }
        return listOf(s)
    }

    /* ---------- days ---------- */

    private enum class Spot { START, MIDDLE, END }

    private val DAY_BEFORE = w("(?:the )?day before yesterday")
    private val YESTERDAY = w("yesterday(?: morning| afternoon| evening| night)?|last night")
    private val TODAY = w("today|tonight|this (?:morning|afternoon|evening)|just now|right now")
    private val AGO = w("""(\d+|a|one|two|three|four|five|six|seven) (day|week)s? (?:ago|back|before)""")
    private val WEEKDAY = w("(?:on |this )?(last )?($WD)")
    private val DAY_OF = w("""(?:on )?(?:the )?(\d{1,2})(?:st|nd|rd|th)(?: (?:of )?($MON))?""")
    private val DAY_MONTH = w("""(?:on )?(\d{1,2}) ($MON)""")
    private val MONTH_DAY = w("""(?:on )?($MON) (\d{1,2})(?:st|nd|rd|th)?""")
    private val COUNT = listOf("one", "two", "three", "four", "five", "six", "seven")

    /** Takes the day out of [s]: the words without it, the date (null when none was said) and where it stood. Always today or earlier. */
    private fun cutDate(s: String, ref: String): Triple<String, String?, Spot> {
        fun cut(m: MatchResult, d: String): Triple<String, String?, Spot> {
            val a = s.substring(0, m.range.first); val b = s.substring(m.range.last + 1)
            return Triple(SPACES.replace("$a $b", " ").trim(), d, if (a.isBlank()) Spot.START else if (b.isBlank()) Spot.END else Spot.MIDDLE)
        }
        DAY_BEFORE.find(s)?.let { return cut(it, Dates.addDays(ref, -2)) }
        YESTERDAY.find(s)?.let { return cut(it, Dates.addDays(ref, -1)) }
        TODAY.find(s)?.let { return cut(it, ref) }
        AGO.find(s)?.let { m ->
            val n = m.groupValues[1].lowercase().let { it.toIntOrNull() ?: (COUNT.indexOf(it) + 1).coerceAtLeast(1) }
            if (n <= 366) return cut(m, Dates.addDays(ref, -n * (if (m.groupValues[2].lowercase() == "week") 7 else 1)))
        }
        WEEKDAY.find(s)?.let { m ->
            val want = WD.split("|").indexOf(m.groupValues[2].lowercase())
            val back = Math.floorMod(Dates.weekday(ref) - want, 7)
            return cut(m, Dates.addDays(ref, -(if (back == 0 && m.groupValues[1].isNotEmpty()) 7 else back)))
        }
        fun past(day: Int, month: String?): String? {
            if (day !in 1..31) return null
            val (y, mo, _) = Dates.parse(ref)
            if (month.isNullOrEmpty()) {
                val here = Dates.fmt(y, mo, minOf(day, Dates.daysInMonth(y, mo)))
                return if (here <= ref) here else Dates.addMonths(Dates.fmt(y, mo, 1), -1, day)
            }
            val k = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec").indexOf(month.lowercase().take(3)) + 1
            fun on(yy: Int) = Dates.fmt(yy, k, minOf(day, Dates.daysInMonth(yy, k)))
            return if (on(y) <= ref) on(y) else on(y - 1)
        }
        DAY_OF.find(s)?.let { m -> past(m.groupValues[1].toInt(), m.groupValues[2])?.let { return cut(m, it) } }
        DAY_MONTH.find(s)?.let { m -> past(m.groupValues[1].toInt(), m.groupValues[2])?.let { return cut(m, it) } }
        MONTH_DAY.find(s)?.let { m -> past(m.groupValues[2].toInt(), m.groupValues[1])?.let { return cut(m, it) } }
        return Triple(s, null, Spot.MIDDLE)
    }

    /* ---------- accounts ---------- */

    private val GENERIC = setOf("bank", "account", "card", "cash", "savings", "saving", "my", "the", "credit", "debit", "wallet", "salary", "current", "main", "of", "in", "hand")
    private const val PREP = "from|to|into|in|with|by|using|via|through|on|at|as"
    private val APPS = listOf("gpay", "phonepe", "paytm", "upi", "bhim", "net ?banking")

    private class Named(val id: String?, val prep: String, val at: Int)
    private class NoAccounts(val words: String, val found: List<Named>)

    private fun nameWords(t: String) = t.lowercase().split(Regex("""[^\p{L}\p{M}\d]+""")).filter { it.isNotEmpty() }

    /** Finds the accounts named in [s] ("from HDFC", "by cash", "using gpay") and takes them out of the words. */
    private fun cutAccounts(s: String, st: State): NoAccounts {
        val live = Accounts.kept(st, Accounts.live(st)).filter { it.kind in Accounts.SPEND }
        val found = mutableListOf<Named>()
        var rest = s
        fun take(re: Regex, id: String?) {
            val m = re.find(rest) ?: return
            if (id != null && found.any { it.id == id }) return
            found += Named(id, m.groupValues[1].trim().lowercase(), m.range.first)
            rest = rest.replaceRange(m.range, " ".repeat(m.value.length))
        }
        for (a in live.sortedByDescending { it.name.length }) {
            val words = nameWords(a.name)
            if (words.isEmpty()) continue
            val own = words.filter { it !in GENERIC }
            val names = buildList { add(words.joinToString(" ")); if (own.isNotEmpty()) { add(own.joinToString(" ")); own.first().takeIf { it.length >= 3 }?.let { add(it) } } }.distinct()
            // "Savings" or "Cash" alone can mean something else, so those need a "from" or "to" before them
            val must = if (own.isEmpty()) "($PREP) " else "(?:($PREP) )?"
            for (n in names) { val before = found.size; take(w("""$must(?:my |the )?${n.split(" ").joinToString("""\W+""") { Regex.escape(it) }}(?: (?:savings|credit|debit|bank|account|a/c|card|wallet))*"""), a.id); if (found.size > before) break }
        }
        val cash = live.firstOrNull { it.kind == "cash" }
        val card = live.firstOrNull { it.liability } ?: live.firstOrNull { it.kind == "card" }
        val bank = live.firstOrNull { it.kind == "bank" }
        take(w("""(?:($PREP) )?(?:my |the )?(?:cash|wallet)(?: in hand)?"""), cash?.id)
        take(w("""($PREP) (?:my |the )?debit card"""), bank?.id)
        take(w("""($PREP) (?:my |the |a )?(?:credit )?card"""), card?.id)
        for (p in APPS) take(w("""(?:($PREP) )?(?:my )?$p"""), live.find { a -> rx(p).containsMatchIn(a.name.replace(" ", "")) }?.id ?: bank?.id)
        return NoAccounts(SPACES.replace(rest, " ").trim(), found)
    }

    /* ---------- one entry ---------- */

    private val FILL = "i|i've|ive|have|had|has|just|spent|spend|paid|pay|bought|buy|purchased|ordered|took|gave|give|given|add|added|an|a|the|my|our|some|of|for|on|to|at|in|is|was|it|cost|costs|costed|money|amount|" +
        "expense|expenses|transaction|please|hey|okay|ok|so|um|uh|about|around|only|worth|and|with|by|from"
    private val HEAD = rx("""^(?:$FILL)$R[\s,]*""")
    private val TAIL = rx("""[\s,]*$L(?:$FILL|today)$""")
    private val EDGE = Regex("""^[\s,.;:\-]+|[\s,.;:\-]+$""")

    /** The words that say what it was, without "I spent ... on". */
    private fun strip(t: String): String {
        var s = SPACES.replace(t, " ").trim()
        while (true) { val n = EDGE.replace(TAIL.replace(HEAD.replace(s, ""), ""), ""); if (n == s) return s; s = n }
    }
    private fun cap(t: String) = if (t.isEmpty()) t else t.substring(0, 1).uppercase() + t.substring(1)
    private fun without(s: String, re: Regex) = SPACES.replace(re.replace(s, " "), " ").trim()

    private val WITHDRAW = w("withdrew|withdrawal|atm|took out(?: some)? cash")
    private val DEPOSIT = w("deposit(?:ed)?")
    private val CARD_BILL = w("(?:credit )?card (?:bill|payment|dues?)")
    private val MOVE = w("transfer(?:red)?|moved?|shifted|sent|put|added|loaded|topped up|deposit(?:ed)?")
    private val SAVE = w("saved?|savings?|deposit(?:ed)?|add(?:ed)?|put|towards|set aside")
    private val SAVE_ONLY = rx("^(?:i |i've |have )*(?:saved|set aside|put aside)$R")
    private val HOME_LOAN = w("(?:home|car|bike|gold|bank|house|housing|personal|education|vehicle) loan|emi")
    private val LOAN = w("loans?|hand loan|debt")
    private val BACK = w("paid (?:me )?back|pay back|repaid|returned|gave (?:me )?back|give back|got back|received back|sent (?:me )?back|back|settled")
    private val BACK_TO_ME = w("got back|got .*back|received back|(?:gave|paid|sent|returned|repaid) (?:it |the money )?(?:to )?me(?: back)?|back (?:gave|sent|paid) me|back from|back received|(?:returned|back|repaid).* to me")
    private val GAVE_ME = w("(?:sent|gave|given|transferred|gpayed|paid) (?:to )?me")
    private val GAVE = w("gave|given|give")
    private val INCOME = w("salary|bonus|commission|freelance|interest|dividend|income|earned|earnings|stipend|pension")
    private val CAME = w("got|received|credited|came|salary|income|earned|sold")
    private val SPEND = w("spent|paid|pay|bought|purchased|ordered|gave")
    private val FROM_NAME = rx("""$L(?:from|to|with)\s+(?:my\s+|the\s+)?([\p{L}][\p{L}\p{M}.'-]*(?:\s+[\p{L}][\p{L}\p{M}.'-]*)?)""")
    private val FOR = rx("""$L(?:for|towards)\s+(.+)$""")
    private val NOT_NAME = ("$FILL|me|him|her|them|lent|lend|loan|loans|loaned|borrowed|borrow|owe|owes|owed|back|repaid|returned|settled|got|received|sent|transferred|hand|cash|debt|as|friend|friend's|who|that|this|now|given|credited|took|taken|up|off|in|all").split("|").toSet()

    /** Someone already in Owed whose name was said, also when the phone wrote it a little differently ("Kumaar"). */
    private fun known(name: String, st: State): String? {
        val n = name.lowercase().trim()
        if (n.isEmpty()) return null
        fun near(a: String, b: String): Boolean {
            if (a == b) return true
            if (a.length < 4 || b.length < 4 || a[0] != b[0] || kotlin.math.abs(a.length - b.length) > 1) return false
            var i = 0; while (i < a.length && i < b.length && a[i] == b[i]) i++
            var j = 0; while (j < a.length - i && j < b.length - i && a[a.length - 1 - j] == b[b.length - 1 - j]) j++
            return maxOf(a.length, b.length) - i - j <= 1
        }
        return (st.people.find { it.name.lowercase() == n } ?: st.people.find { nameWords(it.name).firstOrNull() == nameWords(n).firstOrNull() } ?: st.people.find { near(it.name.lowercase(), n) }
            ?: if (Spoken.isTamil(n)) st.people.find { Spoken.sound(it.name).let { a -> a.length >= 2 && a == Spoken.sound(n) } } else null)?.name
    }

    /** Someone already in Owed who is named anywhere in [s]. */
    private fun mentioned(s: String, st: State) = nameWords(s).toSet().let { said -> st.people.find { p -> nameWords(p.name).firstOrNull()?.let { it.length >= 3 && it in said } == true } }

    /** Who it is about and what for: "Kumar 500 for rent" -> Kumar, rent. */
    private fun personAndNote(s: String, st: State): Pair<String, String> {
        var t = without(s, w("(?:from|to|with|by) me"))
        val m = FROM_NAME.find(t)
        fun names(l: List<String>) = l.takeWhile { it.lowercase() !in NOT_NAME }.take(2).joinToString(" ")
        var name = m?.let { names(it.groupValues[1].split(" ")) }.orEmpty()
        if (name.isNotEmpty()) t = t.replaceRange(m!!.range.first, m.range.first + m.value.indexOf(name) + name.length, " ")
        val f = FOR.find(t)
        var note = f?.groupValues?.get(1).orEmpty()
        if (f != null) t = t.substring(0, f.range.first)
        if (name.isEmpty()) {
            val l = SPACES.split(t.trim()).filter { it.isNotEmpty() && it.lowercase() !in NOT_NAME && it.any(Char::isLetter) }
            name = l.take(2).joinToString(" ")
            if (l.isEmpty() && note.isNotEmpty()) { name = note.split(" ").take(1).joinToString(); note = "" }
        }
        name = name.trim('.', ',', ' ')
        return (known(name, st) ?: name.split(" ").joinToString(" ") { cap(it) }) to cap(strip(note))
    }

    private fun goalIn(s: String, st: State) = nameWords(s).toSet().let { said -> st.savingsGoals.find { g -> nameWords(g.name).let { n -> n.isNotEmpty() && said.containsAll(n) } } ?: st.savingsGoals.find { g -> nameWords(g.name).any { it.length >= 4 && it !in GENERIC && it != "fund" && it in said } } }

    /** One piece with at most one amount. The date is added by [read]. */
    private fun entry(piece: String, ref: String, st: State): Heard.Money {
        val style = st.settings.money
        val words = SPACES.split(piece.trim())
        val amount = amountAt(piece, style)
        val said = if (amount == null) piece else words.filterIndexed { i, _ -> i != amount.at }.joinToString(" ")
        val acc = cutAccounts(said, st)
        val named = acc.found.filter { it.id != null }
        // what is said has no currency of its own, so it cannot move an account in another one
        val live = Accounts.kept(st, Accounts.live(st))
        fun byId(id: String?) = live.find { it.id == id }
        val base = Heard.Money(TalkKind.EXPENSE, amount?.value ?: 0.0, ref)
        val s = acc.words
        val family = nameWords(s).find { it in Quick.FAMILY_WORDS }

        /* between your own accounts */
        fun transfer(from: String?, to: String?, note: String = ""): Heard.Money? {
            if (live.size < 2) return null
            return base.copy(kind = TalkKind.TRANSFER, accountId = from, toId = to?.takeIf { it != from }, what = note)
        }
        val firstBank = Accounts.kept(st, Accounts.receivable(st)).firstOrNull { it.kind == "bank" }?.id
        val cash = live.firstOrNull { it.kind == "cash" }?.id
        if (WITHDRAW.containsMatchIn(said)) {
            val from = (named.firstOrNull { byId(it.id)?.kind != "cash" })?.id ?: firstBank
            transfer(from, cash, "ATM")?.let { return it }
            return base.copy(what = "Cash from ATM", accountId = from)
        }
        if (CARD_BILL.containsMatchIn(said)) live.firstOrNull { it.liability && it.kind == "card" }?.let { c ->
            transfer(named.firstOrNull { it.id != c.id }?.id ?: firstBank, (named.firstOrNull { byId(it.id)?.liability == true }?.id ?: c.id), "Card bill")?.let { return it }
        }
        if (DEPOSIT.containsMatchIn(said) && Regex("""(?i)\bcash\b""").containsMatchIn(said) && goalIn(s, st) == null) transfer(cash, named.firstOrNull { it.id != cash }?.id ?: firstBank, "Cash deposit")?.let { return it }
        if (named.size >= 2) {
            val to = named.firstOrNull { it.prep == "to" || it.prep == "into" } ?: named.maxBy { it.at }
            val from = named.firstOrNull { it.prep == "from" && it !== to } ?: named.first { it !== to }
            if (MOVE.containsMatchIn(said) || strip(s).isEmpty()) transfer(from.id, to.id)?.let { return it }
        }
        if (named.size == 1 && named[0].prep in setOf("to", "into") && MOVE.containsMatchIn(said) && strip(without(s, MOVE)).isEmpty()) {
            transfer(listOf(firstBank, cash).firstOrNull { it != null && it != named[0].id }, named[0].id)?.let { return it }
        }

        /* owed */
        val low = s.lowercase()
        fun owed(k: TalkKind): Heard.Money { val (p, note) = personAndNote(s, st); return base.copy(kind = k, person = p, what = note) }
        /** someone else did it: "Kumar borrowed 500", not "I borrowed 500" */
        fun theyDid(verb: String): Boolean {
            val before = nameWords(low.substringBefore(verb)).filter { it !in setOf("i", "ive", "ve", "have", "just", "has", "today", "yesterday", "and", "my", "had") }
            return before.isNotEmpty()
        }
        val refund = Regex("""(?i)\brefund""").containsMatchIn(s)
        val planLoan = HOME_LOAN.containsMatchIn(s)
        if (!planLoan && !refund) {
            val hasBack = BACK.containsMatchIn(low)
            when {
                Regex("""\b(?:lent|loaned|lend) (?:to )?me\b""").containsMatchIn(low) || Regex("""\bi owe\b""").containsMatchIn(low) -> return owed(TalkKind.BORROWED)
                Regex("""\bowes?\b""").containsMatchIn(low) -> return owed(TalkKind.LENT)
                Regex("""\bborrow(?:ed)?\b""").containsMatchIn(low) -> return owed(if (theyDid("borrow") && !Regex("""\bborrowed from (?!me\b)""").containsMatchIn(low)) TalkKind.LENT else TalkKind.BORROWED)
                hasBack && BACK_TO_ME.containsMatchIn(low) -> return owed(TalkKind.REPAID)
                hasBack && !Regex("""\bback(?:up|pack)|\bback (?:pain|cover)""").containsMatchIn(low) -> {
                    val verb = Regex("""\b(?:paid|pay|repaid|returned|gave|give|sent|settled|back)\b""").find(low)?.value ?: "back"
                    val they = theyDid(verb) && !Regex("""\b(?:to|with) (?!me\b)\p{L}""").containsMatchIn(low)
                    return owed(if (they) TalkKind.REPAID else TalkKind.PAID_BACK)
                }
                Regex("""\b(?:lent|loaned|lend)\b""").containsMatchIn(low) -> return owed(TalkKind.LENT)
                LOAN.containsMatchIn(low) && (GAVE_ME.containsMatchIn(low) || Regex("""\b(?:took|taken|got|from|received)\b""").containsMatchIn(low)) -> return owed(TalkKind.BORROWED)
                LOAN.containsMatchIn(low) && Regex("""\b(?:gave|given|give|sent)\b""").containsMatchIn(low) -> return owed(TalkKind.LENT)
                Regex("""\btook\b.*\bfrom \p{L}""").containsMatchIn(low) || Regex("""\bfrom \p{L}.*\btook\b""").containsMatchIn(low) && Quick.guessCategory(s, "", st) == null -> return owed(TalkKind.BORROWED)
            }
            // someone who is already in Owed: money to or from them moves that balance
            val who = mentioned(s, st)
            if (who != null) {
                val b = Ledger.personBalance(who)
                if ((GAVE_ME.containsMatchIn(low) || CAME.containsMatchIn(low)) && b > 0) return owed(TalkKind.REPAID)
                if (!GAVE_ME.containsMatchIn(low) && (GAVE.containsMatchIn(low) || Regex("""\b(?:sent|paid|transferred)\b""").containsMatchIn(low)) && b < 0) return owed(TalkKind.PAID_BACK)
                if (!GAVE_ME.containsMatchIn(low) && GAVE.containsMatchIn(low) && !Regex("""\bfor\b""").containsMatchIn(low)) return owed(TalkKind.LENT)
            }
        }

        /* into a savings goal */
        if (st.savingsGoals.isNotEmpty()) {
            val g = goalIn(said, st)
            if (g != null && SAVE.containsMatchIn(said) && !SPEND.containsMatchIn(said)) return base.copy(kind = TalkKind.SAVING, goalId = g.id)
            if (SAVE_ONLY.containsMatchIn(said)) return base.copy(kind = TalkKind.SAVING, goalId = st.savingsGoals.singleOrNull()?.id)
        }

        /* money in */
        val spent = SPEND.containsMatchIn(GAVE_ME.replace(s, " "))
        val type = when {
            refund -> "refund"
            Regex("""(?i)\bcash\s*back""").containsMatchIn(said) -> "cashback"
            Regex("""(?i)\breimburs""").containsMatchIn(s) -> "reimbursed"
            Regex("""(?i)\bgift""").containsMatchIn(s) && !spent && (CAME.containsMatchIn(s) || GAVE_ME.containsMatchIn(s) || Regex("""(?i)\bfrom\b""").containsMatchIn(s)) -> "gift"
            GAVE_ME.containsMatchIn(s) -> "onetime"
            family != null && !spent && (CAME.containsMatchIn(s) || Regex("""(?i)\b(?:sent|from)\b""").containsMatchIn(s)) && !Regex("""(?i)\bsent (?:to )?(?:my )?$family\b|\bto (?:my )?$family\b""").containsMatchIn(s) -> "onetime"
            else -> null
        }
        val into = (named.firstOrNull { byId(it.id)?.liability != true })?.id ?: Accounts.defaultInto(st)
        if (type != null) {
            val clean = without(s, w("refund(?:ed)?|cash ?back|reimburse(?:d|ment)?|gift(?:ed)?|one[\\s-]?time|credited|got|received|came"))
            var (from, note) = personAndNote(clean, st)
            if (family != null && from.lowercase().split(" ").none { it == family }) { note = from; from = cap(family) }
            return base.copy(kind = TalkKind.RECEIVED, type = type, person = from, what = note, accountId = into)
        }
        if (CAME.containsMatchIn(s) && !(spent && !w("got|received|credited").containsMatchIn(s)) || INCOME.containsMatchIn(s) && !spent) {
            var name = strip(without(s, w("got|received|credited|income|came|earned|from|sent|in|into|my account|account")))
            if (name.isEmpty()) name = "Income"
            return base.copy(kind = TalkKind.INCOME, what = cap(name), accountId = into)
        }

        /* an expense */
        val note = cap(strip(s))
        val cat = Quick.guessCategory(s, note, st)
        val from = named.firstOrNull()?.id ?: Accounts.defaultFrom(st)
        return base.copy(what = note, categoryId = cat, accountId = from, sure = cat != null || spent || named.isNotEmpty())
    }

    /* ---------- choosing and judging ---------- */

    /** What is still missing, in words for the person, or null when it can be saved. */
    fun missing(h: Heard, st: State): String? = when (h) {
        is Heard.Money -> when {
            !(h.amount > 0) -> "Add the amount"
            h.kind.owed && h.person.isBlank() -> "Add the person"
            h.kind == TalkKind.TRANSFER && (h.accountId == null || h.toId == null || h.accountId == h.toId) -> "Choose both accounts"
            h.kind == TalkKind.SAVING && st.savingsGoals.none { it.id == h.goalId } -> "Choose the savings goal"
            h.kind == TalkKind.INCOME && h.what.isBlank() -> "Add a name"
            else -> null
        }
        is Heard.Other -> {
            val p = h.parsed
            when {
                p is Parsed.Bill && !(p.amount > 0) -> "Add the amount"
                (p is Parsed.TaskItem && p.title.isBlank()) || (p is Parsed.Habit && p.name.isBlank()) || (p is Parsed.Bill && p.title.isBlank()) -> "Add a name"
                else -> null
            }
        }
    }

    /** Is what was said so far a whole entry? Then listening can end at the next pause; "Petrol..." waits for the amount, "500..." for what it was. */
    fun complete(text: String, ref: String, st: State, money: Boolean): Boolean {
        val l = read(text, ref, st, money)
        return l.isNotEmpty() && l.all { missing(it, st) == null && (it !is Heard.Money || it.kind != TalkKind.EXPENSE || it.what.isNotBlank()) && it !is Heard.Other }
    }

    /** The phone gives several guesses for the same sounds, its favourite first: takes the one that reads best as an entry ("patrol 500" loses to "petrol 500"). */
    fun best(guesses: List<String>, before: String, ref: String, st: State, money: Boolean): String {
        val l = guesses.filter { it.isNotBlank() }
        if (l.size < 2) return l.firstOrNull().orEmpty()
        fun score(t: String): Double {
            val e = read("$before $t".trim(), ref, st, money).filterIsInstance<Heard.Money>()
            if (e.isEmpty()) return 0.0
            return e.sumOf { (if (missing(it, st) == null) 3.0 else 0.0) + (if (it.sure) 2.0 else 0.0) + (if (it.kind.owed && st.people.any { p -> p.name == it.person }) 1.0 else 0.0) } / e.size
        }
        return l.withIndex().maxBy { (i, t) -> score(t) - i * .6 }.value
    }

    /** Words worth listening for, for phones that can be told (Android 13+): your accounts, people and goals first. */
    fun hints(st: State): List<String> = if (!Edition.money) (st.goals.map { it.name } + st.habits.map { it.name } + listOf("tomorrow", "remind me", "every day", "appointment")).filter { it.isNotBlank() }.distinct().take(80) else
        (Accounts.live(st).map { it.name } + st.people.map { it.name } + st.savingsGoals.map { it.name } +
            listOf("petrol", "diesel", "groceries", "vegetables", "milk", "tea", "recharge", "electricity", "medicine", "auto", "Swiggy", "Zomato", "rupees", "lakh", "thousand", "lent", "borrowed", "paid back", "withdrew", "transferred", "GPay", "PhonePe", "UPI", "ATM", "credited", "salary"))
            .filter { it.isNotBlank() }.distinct().take(80)

    /** [h] as another [kind], keeping what still makes sense. */
    fun turn(h: Heard.Money, kind: TalkKind, st: State): Heard.Money {
        val name = h.kind.owed || h.kind == TalkKind.RECEIVED
        val needs = kind.owed || kind == TalkKind.RECEIVED
        val person = if (needs && h.person.isBlank()) h.what else if (needs) h.person else ""
        val what = if (needs) (if (h.person.isBlank()) "" else h.what) else if (name && h.what.isBlank()) h.person else h.what
        val out = h.kind == TalkKind.EXPENSE || h.kind == TalkKind.TRANSFER
        val acc = when (kind) {
            TalkKind.EXPENSE -> h.accountId.takeIf { out } ?: Accounts.defaultFrom(st)
            TalkKind.INCOME, TalkKind.RECEIVED -> h.accountId.takeIf { !out && it != null } ?: Accounts.defaultInto(st)
            TalkKind.TRANSFER -> h.accountId ?: Accounts.defaultFrom(st)
            else -> null
        }
        return h.copy(kind = kind, person = person, what = what, accountId = acc, toId = null, goalId = if (kind == TalkKind.SAVING) st.savingsGoals.singleOrNull()?.id else null,
            categoryId = if (kind == TalkKind.EXPENSE) h.categoryId ?: Quick.guessCategory(what, what, st) else null, sure = true)
    }

    /* ---------- saving ---------- */

    /** [st] with [h] added under [id]. */
    fun add(st: State, h: Heard.Money, id: String, today: String): State {
        val note = h.what.trim().ifEmpty { null }
        return when (h.kind) {
            TalkKind.EXPENSE -> st.copy(manualExpenses = listOf(ManualExpense(id, h.date, h.amount, h.categoryId ?: "other", note, h.accountId)) + st.manualExpenses)
            TalkKind.INCOME -> st.copy(incomes = listOf(IncomeSource(id = id, accountId = h.accountId, name = note ?: "Income", type = incomeType(h.what), amount = h.amount, active = false,
                receipts = listOf(Payment("$id-r", h.date, h.amount, h.accountId)), createdAt = today)) + st.incomes)
            TalkKind.RECEIVED -> st.copy(received = listOf(ReceivedMoney(id, h.date, h.amount, h.type, h.person.trim().ifEmpty { null }, note, today, h.accountId)) + st.received)
            TalkKind.TRANSFER -> st.copy(transfers = listOf(com.lifora.app.model.Transfer(id, h.date, h.amount, h.accountId!!, h.toId!!, note, today)) + st.transfers)
            TalkKind.SAVING -> st.copy(savingsGoals = st.savingsGoals.map { if (it.id == h.goalId) it.copy(deposits = listOf(Payment(id, h.date, h.amount)) + it.deposits) else it })
            else -> {
                val kind = when (h.kind) { TalkKind.LENT -> PersonEntryKind.LENT; TalkKind.REPAID -> PersonEntryKind.REPAID; TalkKind.BORROWED -> PersonEntryKind.BORROWED; else -> PersonEntryKind.PAID }
                val e = PersonEntry(id, h.date, kind, h.amount, note)
                val who = h.person.trim()
                val old = st.people.find { it.name.trim().equals(who, ignoreCase = true) }
                if (old != null) st.copy(people = st.people.map { if (it.id == old.id) it.copy(entries = it.entries + e) else it })
                else st.copy(people = st.people + MoneyPerson(id = "$id-p", name = who, entries = listOf(e), createdAt = today))
            }
        }
    }

    private fun incomeType(name: String): String = when {
        Regex("salary|stipend", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "salary"
        Regex("interest|dividend", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "interest"
        Regex("\\brent", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "rent"
        Regex("freelance", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "freelance"
        else -> "other"
    }

    /** Takes back what [add] put in under [id], and nothing else. */
    fun remove(st: State, id: String): State = st.copy(
        manualExpenses = st.manualExpenses.filter { it.id != id }, incomes = st.incomes.filter { it.id != id }, received = st.received.filter { it.id != id }, transfers = st.transfers.filter { it.id != id },
        savingsGoals = st.savingsGoals.map { g -> if (g.deposits.any { it.id == id }) g.copy(deposits = g.deposits.filter { it.id != id }) else g },
        people = st.people.map { p -> if (p.entries.any { it.id == id }) p.copy(entries = p.entries.filter { it.id != id }) else p }.filter { !(it.id == "$id-p" && it.entries.isEmpty()) },
        tasks = st.tasks.filter { it.id != id }, habits = st.habits.filter { it.id != id },
    )

    /** The title of an entry in the list. */
    fun title(h: Heard.Money, st: State): String = when (h.kind) {
        TalkKind.EXPENSE -> h.what.ifBlank { st.categories.find { it.id == h.categoryId }?.name ?: "Expense" }
        TalkKind.INCOME -> h.what.ifBlank { "Income" }
        TalkKind.RECEIVED -> Quick.receivedName(h.type, h.person)
        TalkKind.TRANSFER -> "${name(st, h.accountId) ?: "?"} to ${name(st, h.toId) ?: "?"}"
        TalkKind.SAVING -> st.savingsGoals.find { it.id == h.goalId }?.name ?: "Savings"
        else -> h.person.ifBlank { "Who?" }
    }
    private fun name(st: State, id: String?): String? = st.accounts.find { it.id == id }?.name

    /** What it was read as, which account and when, as short as it can be said: "Food & groceries · HDFC · Yesterday", "You lent". */
    fun meta(h: Heard.Money, st: State, ref: String): String = listOfNotNull(
        st.categories.find { it.id == h.categoryId }?.name?.takeIf { h.kind == TalkKind.EXPENSE && h.what.isNotBlank() } ?: h.kind.label,
        if (h.kind.owed) h.what.ifBlank { null } else null,
        if (h.kind == TalkKind.EXPENSE || h.kind == TalkKind.INCOME || h.kind == TalkKind.RECEIVED) name(st, h.accountId) else null,
        when (h.date) { ref -> null; Dates.addDays(ref, -1) -> "Yesterday"; else -> Dates.nice(h.date) },
    ).joinToString(" \u00B7 ")
}
