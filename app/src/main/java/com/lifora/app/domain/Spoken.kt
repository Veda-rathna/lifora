package com.lifora.app.domain

/**
 * Makes what the phone heard readable for the rest of the app: number words become figures ("two thousand five hundred" -> 2500,
 * "two fifty" -> 250, "one and a half lakh" -> 150000), a few words phones often get wrong are put right, and Tamil money
 * sentences are turned into the English words the rules know. Pure text in, text out.
 */
object Spoken {
    private val UNITS = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine").withIndex().associate { it.value to it.index + 1.0 }
    private val TEENS = listOf("ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen").withIndex().associate { it.value to it.index + 10.0 }
    private val TENS = mapOf("twenty" to 20.0, "thirty" to 30.0, "forty" to 40.0, "fourty" to 40.0, "fifty" to 50.0, "sixty" to 60.0, "seventy" to 70.0, "eighty" to 80.0, "ninety" to 90.0)
    private val WORDS = UNITS + TEENS + TENS
    private val SCALES = mapOf(
        "hundred" to 100.0, "hundreds" to 100.0, "thousand" to 1e3, "thousands" to 1e3, "k" to 1e3, "lakh" to 1e5, "lakhs" to 1e5, "lac" to 1e5, "lacs" to 1e5,
        "crore" to 1e7, "crores" to 1e7, "million" to 1e6,
    )
    private val LITERAL = Regex("""₹?\d[\d,]*(?:\.\d+)?""")
    private val END = Regex("""[.,;:!?]+$""")
    private val SPACES = Regex("""\s+""")
    private val MONEY_NEXT = setOf("rupee", "rupees", "rs", "bucks")

    /** The words of [text] with every spoken number as a figure. Small counts ("one time", "two tickets") stay words unless they are money. */
    fun digits(text: String): String {
        val w = SPACES.split(text.trim().replace(Regex("""(?i)\b(twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)-(?=[a-z])"""), "$1 ")).filter { it.isNotEmpty() }
        val out = mutableListOf<String>()
        var i = 0
        while (i < w.size) {
            val r = number(w, i)
            if (r == null) { out += w[i]; i++ } else { out += r.first; i = r.second }
        }
        return out.joinToString(" ")
    }

    /** Reads the number that starts at [from]: its figure and the index after it, or null when nothing has to change. */
    private fun number(w: List<String>, from: Int): Pair<String, Int>? {
        fun word(i: Int) = END.replace((w.getOrNull(i) ?: "").lowercase(), "")
        fun literal(i: Int): Double? = word(i).takeIf { LITERAL.matches(it) }?.replace("₹", "")?.replace(",", "")?.toDoubleOrNull()
        var total = 0.0
        var cur: Double? = null
        var lastScale = Double.MAX_VALUE
        var i = from
        var end = from
        var scaled = false // a hundred, thousand... was said
        var literals = 0
        var words = 0
        var last = "" // unit, teen, tens, literal, scale
        var rupee = false
        while (i < w.size) {
            // a comma or full stop after a word ends the number ("petrol five hundred, milk sixty")
            if (i > from && END.containsMatchIn(w[i - 1])) break
            val t = word(i)
            val lit = literal(i)
            val v = lit ?: WORDS[t]
            val scale = SCALES[t]
            if (v != null) {
                val c = cur
                val word = lit == null
                val fits = when {
                    c == null -> v < lastScale
                    word && last == "tens" && t in UNITS -> true
                    last == "hundred" -> v < 100
                    word && last == "unit" && words == 1 && !scaled && t !in UNITS -> true // "two fifty" is 250
                    else -> false
                }
                if (!fits) break
                cur = when { c == null -> v; last == "unit" -> c * 100 + v; else -> c + v }
                if (word) words++ else { literals++; rupee = rupee || w[i].startsWith("₹") }
                last = when { !word -> "literal"; t in UNITS -> "unit"; t in TENS -> "tens"; else -> "teen" }
            } else if (scale != null) {
                val c = cur
                if (c == null && (i != from || t == "k" || t.endsWith("s"))) break // "5k" is read later; "hundreds of" is not a number
                if (t.startsWith("hundred")) {
                    if ((c ?: 1.0) >= 100) break
                    cur = (c ?: 1.0) * 100; last = "hundred"
                } else {
                    if (scale >= lastScale) break
                    total += (c ?: 1.0) * scale; cur = null; lastScale = scale; last = "scale"
                }
                scaled = true
            } else if ((t == "a" || t == "an" || t == "half") && i == from) {
                // "a thousand", "half a lakh"
                val n = if (t == "half" && word(i + 1) == "a") i + 2 else i + 1
                if ((SCALES[word(n)] ?: 0.0) < 100 || word(n) == "k" || word(n).endsWith("s")) return null
                cur = if (t == "half") .5 else 1.0; last = "literal"; i = n; continue
            } else if (t == "and" && cur != null && word(i + 1) == "a" && word(i + 2) == "half" && SCALES.containsKey(word(i + 3))) {
                cur += .5; last = "literal"; i += 3; continue
            } else if (t == "and" && scaled && literals == 0 && WORDS.containsKey(word(i + 1)) && (last == "hundred" || last == "scale")) {
                i++; continue // "one hundred and fifty"
            } else if (t == "point" && cur != null && !scaled && (UNITS.containsKey(word(i + 1)) || literal(i + 1) != null)) {
                cur += (UNITS[word(i + 1)] ?: literal(i + 1)!!).let { d -> if (d < 10) d / 10 else d / 100 }; last = "literal"; end = i + 2; i += 2; scaled = true; continue
            } else break
            i++
            end = i
        }
        if (end == from) return null
        // one figure as it was heard: nothing to do. One small word is a count ("one time") unless rupees follow
        if (literals == 1 && words == 0 && !scaled) return null
        if (words == 1 && literals == 0 && !scaled && last == "unit" && word(end) !in MONEY_NEXT) return null
        val sum = roundMoney(total + (cur ?: 0.0))
        val s = if (sum == Math.floor(sum)) sum.toLong().toString() else sum.toString()
        return ((if (rupee) "₹" else "") + s + (END.find(w[end - 1])?.value ?: "")) to end
    }

    /** Words the phone often hears instead of the money word that was said. Only used next to an amount. */
    private val SLIPS = listOf(
        """\bpatrol\b""" to "petrol", """\bg[\s-]?pay\b|\bjee ?pay\b|\bgoogle pay\b""" to "gpay", """\bphone ?(?:pay|pe)\b""" to "phonepe", """\bpay ?t ?m\b""" to "paytm",
        """\bu\.? ?p\.? ?i\b""" to "UPI", """\bswig+(?:y|i|ie)\b""" to "Swiggy", """\bzoma?to\b""" to "Zomato", """\bre-?charge\b""" to "recharge", """\bwi-?fi\b""" to "wifi",
        """\ba\.? ?t\.? ?m\b""" to "ATM", """\bwith ?drew\b|\bwithdraw(?:ed|n)?\b""" to "withdrew", """\b(?:land|lend|length|learnt|lint)(?= (?:to |\d|₹))""" to "lent",
        """\bcash back\b""" to "cashback",
    ).map { Regex(it.first, RegexOption.IGNORE_CASE) to it.second }
    /** "H D F C" is said letter by letter and sometimes written so. */
    private val LETTERS = Regex("""\b(?:[A-Za-z]\s){2,}[A-Za-z]\b""")
    /** A currency word after the number: kept as a mark, because it tells the amount from other numbers. */
    private val RUPEES = Regex("""(?:₹\s*)?(\d[\d,]*(?:\.\d+)?)\s*(?:rupees?|rs\.?|bucks|/-)(?![\p{L}\p{M}])""", RegexOption.IGNORE_CASE)
    private val RUPEES_BEFORE = Regex("""(?<![\p{L}\p{M}])(?:rupees?|rs\.?|inr)\s*(?=\d)""", RegexOption.IGNORE_CASE)
    private val PAISE = Regex("""₹(\d+)\s+(?:and\s+)?(\d{1,2})\s+pais[ae]\b""", RegexOption.IGNORE_CASE)

    /** Everything above in the right order. [style]: the app's currency, so "20 dollars" counts as an amount too. */
    fun clean(text: String, style: MoneyStyle = MoneyStyle.INR): String {
        var s = SPACES.replace(tamil(text), " ").trim()
        s = LETTERS.replace(s) { it.value.replace(" ", "").uppercase() }
        s = digits(s)
        if (s.any { it.isDigit() }) for ((re, to) in SLIPS) s = re.replace(s, to)
        s = RUPEES_BEFORE.replace(RUPEES.replace(s, "₹$1"), "₹")
        val name = style.currency.name.lowercase().substringAfterLast(' ')
        if (style.code != "INR") s = s.replace(Regex("""₹?(\d[\d,.]*)\s*(?:${Regex.escape(name)}s?|${Regex.escape(style.code)})(?!\p{L})""", RegexOption.IGNORE_CASE), "₹$1")
        s = PAISE.replace(s) { "₹${it.groupValues[1]}.${it.groupValues[2].padStart(2, '0')}" }
        return if (style.code != "INR") style.marked(s) else s
    }

    /* ---------- Tamil ---------- */

    fun isTamil(text: String) = text.any { it in '\u0B80'..'\u0BFF' }

    private val TA_NUMBERS = mapOf(
        "ஒன்று" to "one", "ஒண்ணு" to "one", "ஒரு" to "one", "இரண்டு" to "two", "ரெண்டு" to "two", "மூன்று" to "three", "மூணு" to "three", "நான்கு" to "four", "நாலு" to "four",
        "ஐந்து" to "five", "அஞ்சு" to "five", "ஆறு" to "six", "ஏழு" to "seven", "எட்டு" to "eight", "ஒன்பது" to "nine", "ஒம்பது" to "nine", "பத்து" to "ten", "பதினைந்து" to "fifteen", "பதினஞ்சு" to "fifteen",
        "இருபது" to "twenty", "இருபத்தி" to "twenty", "முப்பது" to "thirty", "நாற்பது" to "forty", "ஐம்பது" to "fifty", "அம்பது" to "fifty", "அறுபது" to "sixty", "எழுபது" to "seventy", "எண்பது" to "eighty", "தொண்ணூறு" to "ninety",
        "நூறு" to "one hundred", "நூற்று" to "one hundred", "நூத்தி" to "one hundred", "இருநூறு" to "two hundred", "இருநூற்று" to "two hundred", "இருநூத்தி" to "two hundred", "முந்நூறு" to "three hundred", "முன்னூறு" to "three hundred", "முன்னூத்தி" to "three hundred",
        "நானூறு" to "four hundred", "ஐநூறு" to "five hundred", "ஐந்நூறு" to "five hundred", "அறுநூறு" to "six hundred", "எழுநூறு" to "seven hundred", "எண்ணூறு" to "eight hundred", "தொள்ளாயிரம்" to "nine hundred",
        "ஆயிரம்" to "thousand", "ஆயிரத்து" to "thousand", "ஆயிரத்தி" to "thousand", "இரண்டாயிரம்" to "two thousand", "ரெண்டாயிரம்" to "two thousand", "மூவாயிரம்" to "three thousand", "மூணாயிரம்" to "three thousand",
        "நாலாயிரம்" to "four thousand", "நான்காயிரம்" to "four thousand", "ஐயாயிரம்" to "five thousand", "அஞ்சாயிரம்" to "five thousand", "ஆறாயிரம்" to "six thousand", "ஏழாயிரம்" to "seven thousand",
        "எட்டாயிரம்" to "eight thousand", "பத்தாயிரம்" to "ten thousand", "லட்சம்" to "lakh", "லட்சத்து" to "lakh", "இலட்சம்" to "lakh", "கோடி" to "crore",
    )
    /** The start of a Tamil word (its ending changes with the case) to the English word. The longest start wins. */
    private val TA_WORDS = listOf(
        "பெட்ரோல" to "petrol", "டீசல" to "diesel", "டீ" to "tea", "தேநீர" to "tea", "காபி" to "coffee", "காஃபி" to "coffee", "பால்" to "milk", "பாலு" to "milk", "காய்கறி" to "vegetables", "காய்" to "vegetables",
        "மளிகை" to "groceries", "சாப்பா" to "food", "உணவு" to "food", "டிபன" to "tiffin", "பிரியாணி" to "biryani", "ஹோட்டல" to "hotel", "பழம்" to "fruits", "பழங்" to "fruits", "அரிசி" to "rice", "சிக்கன" to "chicken", "மீன்" to "fish",
        "மருந்து" to "medicine", "மாத்திரை" to "tablets", "டாக்டர" to "doctor", "ஆஸ்பத்திரி" to "hospital", "மருத்துவ" to "hospital", "வாடகை" to "rent", "கரண்ட" to "electricity", "மின்சார" to "electricity", "பில்" to "bill",
        "ரீசார்ஜ" to "recharge", "பஸ்" to "bus", "பேருந்து" to "bus", "ஆட்டோ" to "auto", "ரயில" to "train", "ஸ்கூல" to "school", "பள்ளி" to "school", "பீஸ" to "fees", "ஃபீஸ" to "fees", "துணி" to "clothes",
        "சினிமா" to "movie", "படம்" to "movie", "கேஸ" to "gas", "டிக்கெட" to "ticket", "போன்" to "phone", "தண்ணீர" to "water", "தண்ணி" to "water", "சம்பள" to "salary", "வட்டி" to "interest", "பரிசு" to "gift",
        "செலவ" to "spent", "கட்டின" to "paid", "கட்டுன" to "paid", "கட்டிட்ட" to "paid", "போட்டே" to "spent", "வாங்கி" to "took", "வாங்குன" to "took", "சேமி" to "saved", "சேமிப்பு" to "saved",
        "கொடுத்தே" to "gave", "குடுத்தே" to "gave", "கொடுத்திருக்கே" to "gave", "குடுத்திருக்கே" to "gave", "கொடுத்த" to "gave me", "குடுத்த" to "gave me", "அனுப்பினே" to "sent", "அனுப்புனே" to "sent", "அனுப்பின" to "sent me", "அனுப்புன" to "sent me", "அனுப்பி" to "sent me",
        "வந்த" to "received", "வந்து" to "received", "கிடைச்ச" to "received", "கிடைத்த" to "received", "எடுத்தே" to "withdrew", "ஏடிஎம" to "ATM", "கடன" to "loan", "திருப்பி" to "back", "திரும்ப" to "back",
        "நேற்று" to "yesterday", "நேத்து" to "yesterday", "முந்தாநாள" to "day before yesterday", "முந்தாநேத்து" to "day before yesterday", "இன்று" to "today", "இன்னைக்கு" to "today", "இன்னிக்கு" to "today",
        "நாளை" to "tomorrow", "ரூபா" to "rupees", "ரூவா" to "rupees", "மற்றும" to "and", "மேலும" to "and", "அப்புற" to "and", "பிறகு" to "and",
        "நான்" to "", "என்" to "", "எனக்கு" to "", "என்னோட" to "", "இருந்து" to "", "பணம" to "", "காசு" to "",
    ).sortedByDescending { it.first.length }
    /** Short words that also start names and other words. */
    private val TA_WHOLE = setOf("டீ", "பால்", "பில்", "மீன்", "காய்", "படம்")
    private val TA_FAMILY = listOf("அப்பா" to "Appa", "அம்மா" to "Amma", "அண்ணா" to "Anna", "அண்ணன்" to "Anna", "அண்ணன" to "Anna", "அக்கா" to "Akka", "தம்பி" to "Thambi", "தங்கச்சி" to "Thangachi", "மாமா" to "Mama", "தாத்தா" to "Thatha", "பாட்டி" to "Paati")
    private val TA_FROM = Regex("(?:கிட்டயிருந்து|கிட்டேருந்து|கிட்டருந்து|கிட்ட|யிடமிருந்து|யிடம்|ிடமிருந்து|ிடம்)$")
    private val TA_TO = Regex("(?:வுக்கு|ுக்கு|க்கு)$")
    /** "petrol-ku 500 selavu": Tamil said with the phone set to English. */
    private val TANGLISH = listOf(
        """\s?-?\b(?:ku|kku|ukku)\b""" to "", """\b(?:selavu|selavachu)\b""" to "spent", """\b(?:nethu|nethiku|netru)\b""" to "yesterday", """\b(?:innaiku|inniku)\b""" to "today", """\bsambalam\b""" to "salary",
        """\b(?:kudu|kodu)th(?:en|ain|an)\b""" to "gave", """\bkadan\b""" to "loan", """\b(?:roobai|rooba|ruba|rubai)\b""" to "rupees",
    ).map { Regex(it.first, RegexOption.IGNORE_CASE) to it.second }

    private val TA_SOUND = mapOf('க' to 'k', 'ங' to 'n', 'ச' to 's', 'ஞ' to 'n', 'ட' to 't', 'ண' to 'n', 'த' to 't', 'ந' to 'n', 'ப' to 'p', 'ம' to 'm', 'ய' to 'y', 'ர' to 'r', 'ல' to 'l', 'வ' to 'v', 'ழ' to 'l', 'ள' to 'l', 'ற' to 'r', 'ன' to 'n', 'ஜ' to 's', 'ஷ' to 's', 'ஸ' to 's')
    private val EN_SOUND = mapOf('g' to 'k', 'c' to 'k', 'q' to 'k', 'j' to 's', 'z' to 's', 'd' to 't', 'b' to 'p', 'f' to 'p', 'w' to 'v')

    /** The consonants of a name, the same for "குமார்" and "Kumar", so a name said in Tamil finds the person saved in English. */
    fun sound(name: String): String {
        val s = name.lowercase().replace("sh", "s").replace("ch", "s").replace("zh", "l")
        return s.mapNotNull { TA_SOUND[it] ?: EN_SOUND[it] ?: it.takeIf { c -> c in 'a'..'z' && c !in "aeiouh" } }.joinToString("").replace(Regex("""(.)\1+"""), "$1")
    }

    /** A sentence with Tamil letters in English words ("பெட்ரோலுக்கு 500 ரூபாய்" -> "for petrol 500 rupees"). Names stay as they were said. */
    fun tamil(text: String): String {
        if (!isTamil(text)) return if (text.any { it.isDigit() }) TANGLISH.fold(text) { s, (re, to) -> re.replace(s, to) } else text
        val out = mutableListOf<String>()
        for (raw in SPACES.split(text.trim())) {
            val t = END.replace(raw, "")
            val tail = raw.substring(t.length)
            if (!isTamil(t)) { out += raw; continue }
            val from = TA_FROM.containsMatchIn(t)
            val to = !from && TA_TO.containsMatchIn(t)
            val num = TA_NUMBERS[t]
            // short words and family names must be the whole word, so "மீனா" stays a name
            val base = if (from) TA_FROM.replace(t, "") else if (to) TA_TO.replace(t, "") else t
            val fam = TA_FAMILY.find { base == it.first }
            val word = TA_WORDS.find { (a, en) -> if (en.isEmpty() || a in TA_WHOLE) t == a || base == a else t.startsWith(a) }
            val en = when {
                num != null -> num
                t == "கிட்ட" || t == "கிட்டருந்து" -> { if (out.isNotEmpty()) out.add(out.size - 1, "from"); "" }
                fam != null -> (if (from) "from " else if (to) "to " else "") + fam.second
                word != null -> (if (to && word.second !in setOf("", "today", "yesterday")) "for " else "") + word.second
                from -> "from " + TA_FROM.replace(t, "").let { if (it.isNotEmpty() && TA_FROM.find(t)!!.value.startsWith("ி")) "$it\u0BCD" else it }
                to -> "to " + when { t.endsWith("வுக்கு") -> t.removeSuffix("வுக்கு"); t.endsWith("ுக்கு") -> t.removeSuffix("ுக்கு") + "\u0BCD"; else -> t.removeSuffix("க்கு") }
                else -> t
            }
            if (en.isNotEmpty()) out += en + tail else if (tail.isNotEmpty() && out.isNotEmpty()) out[out.size - 1] += tail
        }
        var s = out.joinToString(" ")
        // "Kumar-kitta 500 kuduthen": given to Kumar
        if (Regex("""\bgave\b(?! me)""").containsMatchIn(s) && !s.contains("took")) s = s.replace("from ", "to ")
        return s
    }
}
