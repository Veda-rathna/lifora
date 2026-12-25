package com.lifora.app.domain

import com.lifora.app.model.Settings
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/** How the digits of an amount are written. [mark] is the decimal mark. */
enum class NumberStyle(val id: String, val sep: String, val mark: Char) {
    INDIAN("indian", ",", '.'), COMMA("comma", ",", '.'), DOT("dot", ".", ','), SPACE("space", "\u00a0", ','), APOSTROPHE("apostrophe", "\u2019", '.');

    /** "1234567" -> "12,34,567", "1,234,567", "1.234.567"... */
    fun group(whole: String): String =
        if (whole.length <= 3) whole else whole.dropLast(3).reversed().chunked(if (this == INDIAN) 2 else 3).joinToString(sep).reversed() + sep + whole.takeLast(3)

    companion object { fun of(id: String?): NumberStyle? = entries.find { it.id == id } }
}

/** One currency of the world. [symbol] is its [code] when it has no sign that every phone can draw. */
data class Currency(val code: String, val name: String, val symbol: String, val digits: Int, val numbers: NumberStyle, val after: Boolean)

/** Every currency in use (ISO 4217), with the way amounts are usually written in it. */
object Currencies {
    // code|name|sign (empty: the code)|decimals (empty: 2)|numbers: i Indian, d 1.234,50, s 1 234,50, q 1'234.50|> sign after the number
    private const val TABLE = """
AED|UAE dirham
AFN|Afghan afghani
ALL|Albanian lek|||s|>
AMD|Armenian dram|֏||s|>
AOA|Angolan kwanza|Kz||s|>
ARS|Argentine peso|$||d
AUD|Australian dollar|$
AWG|Aruban florin|Afl.
AZN|Azerbaijani manat|₼||d|>
BAM|Bosnian convertible mark|KM||d|>
BBD|Barbadian dollar|$
BDT|Bangladeshi taka|৳||i
BHD|Bahraini dinar||3
BIF|Burundian franc|FBu|0
BMD|Bermudian dollar|$
BND|Brunei dollar|$
BOB|Bolivian boliviano|Bs||d
BRL|Brazilian real|R$||d
BSD|Bahamian dollar|$
BTN|Bhutanese ngultrum|Nu.||i
BWP|Botswana pula|P
BYN|Belarusian ruble|Br||s|>
BZD|Belize dollar|$
CAD|Canadian dollar|$
CDF|Congolese franc|FC
CHF|Swiss franc|||q
CLP|Chilean peso|$|0|d
CNY|Chinese yuan|¥
COP|Colombian peso|$||d
CRC|Costa Rican colón|₡||s
CUP|Cuban peso|$
CVE|Cape Verdean escudo|||d|>
CZK|Czech koruna|Kč||s|>
DJF|Djiboutian franc|Fdj|0
DKK|Danish krone|kr||d|>
DOP|Dominican peso|$
DZD|Algerian dinar|DA||d|>
EGP|Egyptian pound|E£
ERN|Eritrean nakfa|Nfk
ETB|Ethiopian birr|Br
EUR|Euro|€
FJD|Fijian dollar|$
FKP|Falkland Islands pound|£
GBP|British pound|£
GEL|Georgian lari|₾||s|>
GHS|Ghanaian cedi|GH₵
GIP|Gibraltar pound|£
GMD|Gambian dalasi|D
GNF|Guinean franc|FG|0|s|>
GTQ|Guatemalan quetzal|Q
GYD|Guyanese dollar|$
HKD|Hong Kong dollar|$
HNL|Honduran lempira|L
HTG|Haitian gourde|G
HUF|Hungarian forint|Ft||s|>
IDR|Indonesian rupiah|Rp||d
ILS|Israeli shekel|₪
INR|Indian rupee|₹||i
IQD|Iraqi dinar||3
IRR|Iranian rial
ISK|Icelandic króna|kr|0|d|>
JMD|Jamaican dollar|$
JOD|Jordanian dinar||3
JPY|Japanese yen|¥|0
KES|Kenyan shilling|KSh
KGS|Kyrgyzstani som|||s|>
KHR|Cambodian riel|៛
KMF|Comorian franc|CF|0
KPW|North Korean won|₩
KRW|South Korean won|₩|0
KWD|Kuwaiti dinar||3
KYD|Cayman Islands dollar|$
KZT|Kazakhstani tenge|₸||s|>
LAK|Lao kip|₭
LBP|Lebanese pound|L£
LKR|Sri Lankan rupee|Rs
LRD|Liberian dollar|$
LSL|Lesotho loti|L
LYD|Libyan dinar||3
MAD|Moroccan dirham
MDL|Moldovan leu|||s|>
MGA|Malagasy ariary|Ar
MKD|Macedonian denar|||d|>
MMK|Myanmar kyat|K
MNT|Mongolian tögrög|₮
MOP|Macanese pataca|MOP$
MRU|Mauritanian ouguiya|UM
MUR|Mauritian rupee|Rs
MVR|Maldivian rufiyaa|Rf
MWK|Malawian kwacha|MK
MXN|Mexican peso|$
MYR|Malaysian ringgit|RM
MZN|Mozambican metical|MT||d|>
NAD|Namibian dollar|$
NGN|Nigerian naira|₦
NIO|Nicaraguan córdoba|C$
NOK|Norwegian krone|kr||s|>
NPR|Nepalese rupee|Rs||i
NZD|New Zealand dollar|$
OMR|Omani rial||3
PAB|Panamanian balboa|B/.
PEN|Peruvian sol|S/
PGK|Papua New Guinean kina|K
PHP|Philippine peso|₱
PKR|Pakistani rupee|Rs
PLN|Polish złoty|zł||s|>
PYG|Paraguayan guaraní|₲|0|d
QAR|Qatari riyal|QR
RON|Romanian leu|lei||d|>
RSD|Serbian dinar|||d|>
RUB|Russian ruble|₽||s|>
RWF|Rwandan franc|RF|0
SAR|Saudi riyal
SBD|Solomon Islands dollar|$
SCR|Seychellois rupee|Rs
SDG|Sudanese pound
SEK|Swedish krona|kr||s|>
SGD|Singapore dollar|$
SHP|Saint Helena pound|£
SLE|Sierra Leonean leone|Le
SOS|Somali shilling|Sh
SRD|Surinamese dollar|$
SSP|South Sudanese pound|£
STN|São Tomé and Príncipe dobra|Db
SYP|Syrian pound
SZL|Swazi lilangeni|E
THB|Thai baht|฿
TJS|Tajikistani somoni|||s|>
TMT|Turkmenistani manat|||s|>
TND|Tunisian dinar||3
TOP|Tongan paʻanga|T$
TRY|Turkish lira|₺||d
TTD|Trinidad and Tobago dollar|$
TWD|New Taiwan dollar|$
TZS|Tanzanian shilling|TSh
UAH|Ukrainian hryvnia|₴||s|>
UGX|Ugandan shilling|USh|0
USD|US dollar|$
UYU|Uruguayan peso|$||d
UZS|Uzbekistani som|||s|>
VES|Venezuelan bolívar|Bs||d
VND|Vietnamese đồng|₫|0|d|>
VUV|Vanuatu vatu|VT|0
WST|Samoan tala|WS$
XAF|Central African CFA franc|FCFA|0|s|>
XCD|East Caribbean dollar|$
XCG|Caribbean guilder|Cg
XOF|West African CFA franc|CFA|0|s|>
XPF|CFP franc|||s|>
YER|Yemeni rial
ZAR|South African rand|R
ZMW|Zambian kwacha|K
ZWG|Zimbabwe Gold|ZiG
"""

    val ALL: List<Currency> = TABLE.trim().lines().map { line ->
        val p = line.split('|')
        fun at(i: Int) = p.getOrNull(i).orEmpty()
        val numbers = when (at(4)) { "i" -> NumberStyle.INDIAN; "d" -> NumberStyle.DOT; "s" -> NumberStyle.SPACE; "q" -> NumberStyle.APOSTROPHE; else -> NumberStyle.COMMA }
        Currency(p[0], p[1], at(2).ifEmpty { p[0] }, if (p[0] == "XPF") 0 else at(3).toIntOrNull() ?: 2, numbers, at(5) == ">")
    }.sortedBy { it.name }

    private val BY_CODE = ALL.associateBy { it.code }

    fun find(code: String?): Currency? = BY_CODE[code?.trim()?.uppercase(Locale.ROOT)]

    /** Never fails: a code Lifora does not know is shown as it is. */
    fun of(code: String): Currency = find(code) ?: Currency(code, code, code, 2, NumberStyle.COMMA, false)

    /** Phones that are not up to date still name these for some countries. */
    private val REPLACED = mapOf("BGN" to "EUR", "HRK" to "EUR", "SVC" to "USD", "ANG" to "XCG", "SLL" to "SLE", "ZWL" to "ZWG", "VED" to "VES", "VEF" to "VES", "MRO" to "MRU", "STD" to "STN", "CUC" to "CUP")

    /** The currency of a country ("IN" -> INR), if it is one of ours. */
    fun ofCountry(country: String?): Currency? =
        if (country?.length != 2) null else runCatching { java.util.Currency.getInstance(Locale("", country.uppercase(Locale.ROOT)))?.currencyCode }.getOrNull()?.let { find(REPLACED[it] ?: it) }

    /**
     * The currency to start with, from what the device already knows, so without asking for a permission. [sim] is the country of the SIM card, [regions] what
     * the device is set to, the main one first, [zone] its time zone. "United States" is what devices say when nobody chose a region, so there the time zone decides.
     */
    fun guess(sim: String?, regions: List<String?>, zone: String?): Currency? {
        ofCountry(sim)?.let { return it }
        val known = regions.filter { ofCountry(it) != null }
        fun unsure(c: String?) = c.equals("US", ignoreCase = true)
        known.firstOrNull()?.takeUnless(::unsure)?.let { return ofCountry(it) }
        return ofCountry(Zones.country(zone)) ?: ofCountry(known.firstOrNull { !unsure(it) } ?: known.firstOrNull())
    }

    /** Code -> the names of the countries using it, so that "Germany" finds the euro. */
    private val COUNTRIES: Map<String, String> by lazy {
        val out = HashMap<String, StringBuilder>()
        for (c in Locale.getISOCountries()) ofCountry(c)?.let { out.getOrPut(it.code) { StringBuilder() }.append(' ').append(Locale("", c).getDisplayCountry(Locale.ENGLISH).lowercase(Locale.ROOT)) }
        out.mapValues { it.value.toString() }
    }

    private fun plain(s: String) = java.text.Normalizer.normalize(s.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace('ł', 'l').replace('đ', 'd')

    /** Currencies whose code, name, sign or country starts a word with every word of [q]; a matching code comes first. */
    fun search(q: String): List<Currency> {
        val words = plain(q.trim()).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return ALL
        return ALL.filter { c ->
            val text = " " + plain("${c.code} ${c.name} ${c.symbol} ${COUNTRIES[c.code].orEmpty()}")
            words.all { " $it" in text }
        }.sortedBy { if (it.code.lowercase(Locale.ROOT).startsWith(words[0])) 0 else if (words.all { w -> " $w" in " " + plain(it.name) }) 1 else 2 }
    }
}

/** How amounts are written: the chosen currency and the person's own choices about it (Settings > Money and currency). */
data class MoneyStyle(
    val currency: Currency, val sign: String = currency.symbol, val after: Boolean = currency.after,
    val numbers: NumberStyle = currency.numbers, val decimals: String = WHEN_NEEDED,
) {
    val code get() = currency.code
    /** Decimals an amount may have. At least two, so that nothing typed under another currency is lost. */
    val keep get() = maxOf(2, currency.digits)

    /** Puts the sign on a written number. A sign ending in a letter, and any sign after the number, stands off by a space. */
    private fun wrap(negative: Boolean, number: String): String =
        (if (negative) "-" else "") + when {
            sign.isEmpty() -> number
            after -> "$number\u00a0$sign"
            sign.last().isLetter() || sign.last() == '.' -> "$sign\u00a0$number"
            else -> sign + number
        }

    private fun number(n: Double, digits: Int): Pair<Boolean, String> {
        val bd = BigDecimal(n.toString()).setScale(digits, RoundingMode.HALF_UP)
        val plain = bd.abs().toPlainString()
        return (bd.signum() < 0) to numbers.group(plain.substringBefore('.')) + if ('.' in plain) numbers.mark + plain.substringAfter('.') else ""
    }

    /** "₹1,20,000", "₹99.50", "1.234,50 €"; a dash for nothing. */
    fun format(n: Double?): String {
        if (n == null || n.isNaN()) return "\u2014"
        if (n.isInfinite()) return wrap(n < 0, "\u221e")
        val digits = when (decimals) { ALWAYS -> currency.digits; NEVER -> 0; else -> if (n % 1.0 != 0.0) currency.digits else 0 }
        return number(n, digits).let { wrap(it.first, it.second) }
    }

    /** With all decimals, for columns in a report. */
    fun full(n: Double): String = number(n, currency.digits).let { wrap(it.first, it.second) }

    /** Without decimals. */
    fun whole(n: Double): String = if (!n.isFinite()) format(n) else number(n, 0).let { wrap(it.first, it.second) }

    /** Large amounts said short, the way they are spoken: "₹1.2L", "₹3.4Cr", "$1.2M". */
    fun short(n: Double): String {
        val a = abs(n)
        val (div, unit) = if (numbers == NumberStyle.INDIAN) { if (a >= 1e7) 1e7 to "Cr" else if (a >= 1e5) 1e5 to "L" else 1.0 to "" }
            else if (a >= 1e9) 1e9 to "B" else if (a >= 1e6) 1e6 to "M" else if (a >= 1e5) 1e3 to "K" else 1.0 to ""
        if (unit.isEmpty()) return whole(floor(n + 0.5))
        val v = Math.round(n / div * 10) / 10.0
        return number(v, if (v % 1.0 != 0.0) 1 else 0).let { wrap(it.first, it.second + unit) }
    }

    /** The number alone, as an amount box shows it: "45,00,000", "99.5". */
    fun plain(n: Double?): String {
        if (n == null || !n.isFinite()) return ""
        val digits = BigDecimal(n.toString()).setScale(keep, RoundingMode.HALF_UP).stripTrailingZeros().scale().coerceAtLeast(0)
        return number(n, digits).let { (if (it.first) "-" else "") + it.second }
    }

    /** The number as it is edited: no grouping, the person's decimal mark. */
    fun raw(n: Double?): String = if (n == null || !n.isFinite()) "" else BigDecimal(n.toString()).stripTrailingZeros().toPlainString().replace('.', numbers.mark)

    /**
     * Reads digits with grouping and decimal marks. Many keyboards offer only one of "." and ",", so the other mark is a decimal mark too when
     * it stands once with one or two digits behind it: "12,50" is 12.5, "1,200" is 1200.
     */
    fun read(text: String): Double? {
        val s = text.filterNot { it.isWhitespace() || it == '\u00a0' || it == '\u202f' || it == '\'' || it == '\u2019' }
        val mark = numbers.mark
        val other = if (mark == '.') ',' else '.'
        val marks = s.count { it == mark }
        val others = s.count { it == other }
        val clean = when {
            marks == 1 -> s.replace(other.toString(), "").replace(mark, '.')
            marks > 1 -> if (others == 0 && s.split(mark).drop(1).all { it.length == 3 }) s.replace(mark.toString(), "") else return null
            others == 1 && s.substringAfter(other).length in 1..2 -> s.replace(other, '.')
            else -> s.replace(other.toString(), "")
        }
        return clean.toDoubleOrNull()?.takeIf { it.isFinite() }?.let(::round)
    }

    fun round(n: Double): Double { val p = if (keep == 3) 1000.0 else 100.0; return floor(n * p + 0.5) / p }

    /** The stored text of a reminder ("499 due on 2026-12-22") with its amounts and dates written out (the stored text stays as it is). */
    fun inSentence(body: String): String {
        fun money(v: String) = v.toDoubleOrNull()?.let { format(it) } ?: v
        return body
            .replace(Regex("""^(\d+(?:\.\d+)?)(?= due on | left for | will be charged)""")) { money(it.value) }
            .replace(Regex("""(?<=^Spent |spend )(\d+) of (\d+)$""")) { "${money(it.groupValues[1])} of ${money(it.groupValues[2])}" }
            .replace(Regex("""\d{4}-\d{2}-\d{2}""")) { Dates.nice(it.value) }
    }

    /** The currency's marks in a sentence ("$20", "Rs. 500", "20 euros"): a mark before a number becomes [MARK], one after it goes. */
    fun marked(text: String): String = text.replace(before, MARK).replace(behind, "$1")

    private val letters get() = currency.symbol.trimEnd('.').takeIf { it.isNotEmpty() && it.all(Char::isLetter) }

    private val before: Regex by lazy {
        val out = mutableListOf(MARK)
        val sym = currency.symbol
        if (letters == null) out += (if (sym == "$") "(?<!\\p{L})(?:US|A|C|S|NZ|HK)?" else "") + Regex.escape(sym)
        // a sign of one letter counts only as written: "R 500", not "r 500"
        else out += "(?<!\\p{L})" + (if (letters!!.length == 1) "(?-i:$letters)" else letters) + "\\.?"
        if (sym == "₹") out += "(?<!\\p{L})rs\\.?"
        out += "(?<!\\p{L})" + (if (code in WORDS) "(?-i:$code)" else Regex.escape(code))
        Regex("(?:${out.joinToString("|")})\\s*(?=\\d)", RegexOption.IGNORE_CASE)
    }

    private val behind: Regex by lazy {
        val name = currency.name.lowercase(Locale.ROOT).substringAfterLast(' ')
        val out = mutableListOf(Regex.escape(name) + "s?", if (code in WORDS) "(?-i:$code)" else Regex.escape(code))
        if (letters == null) out += Regex.escape(currency.symbol) else if (letters!!.length > 1) out += letters!!
        if (currency.symbol == "₹") out += "rs"
        Regex("(\\d)\\s*(?:${out.joinToString("|")})(?!\\p{L})\\.?", RegexOption.IGNORE_CASE)
    }

    companion object {
        const val WHEN_NEEDED = "auto"; const val ALWAYS = "always"; const val NEVER = "never"
        const val MARK = "₹"
        /** Codes that are also words: "try 20 pushups" is not Turkish money. */
        private val WORDS = setOf("ALL", "TRY", "TOP", "CUP", "MAD", "PEN", "GEL", "MOP", "BOB", "COP", "BAM", "LAK", "SOS", "RON", "NAD", "CAD")

        val INR = MoneyStyle(Currencies.of("INR"))

        fun of(code: String) = MoneyStyle(Currencies.of(code))

        fun of(s: Settings): MoneyStyle {
            val c = Currencies.of(s.currency)
            return MoneyStyle(
                c, sign = if (s.moneySign == "code") c.code else c.symbol, after = when (s.moneyPlace) { "after" -> true; "before" -> false; else -> c.after },
                numbers = NumberStyle.of(s.moneyNumbers) ?: c.numbers, decimals = s.moneyDecimals ?: WHEN_NEEDED,
            )
        }

        /** A number without a currency (a quantity). */
        val NONE = MoneyStyle(Currency("", "", "", 2, NumberStyle.COMMA, false))
    }
}

/** How this person's amounts are written. Pass it on; never format an amount from [Settings.currency] alone. */
val Settings.money: MoneyStyle get() = MoneyStyle.of(this)

/** Sums of money are kept to a thousandth: some currencies (Kuwaiti dinar) have three decimals. It also clears what floating point adds. */
internal fun roundMoney(n: Double): Double = floor(n * 1000 + 0.5) / 1000
