package java.math

enum class RoundingMode { HALF_UP, HALF_EVEN, DOWN }

/** Whole numbers of any length, only as far as they are read and turned into a Double. */
class BigInteger(private val digits: String, private val radix: Int = 10) {
    fun toDouble(): Double = digits.fold(0.0) { n, c -> n * radix + c.digitToInt(radix) }
    override fun toString() = digits
}

/** An exact decimal number: [digits] without its sign, the last [scale] of them after the point (below zero: that many zeros follow). */
class BigDecimal private constructor(private val negative: Boolean, private val digits: String, private val scale: Int) {
    private constructor(p: Triple<Boolean, String, Int>) : this(p.first, p.second, p.third)
    constructor(s: String) : this(read(s))

    fun scale() = scale
    fun unscaledValue() = BigInteger((if (negative) "-" else "") + digits)
    fun abs() = BigDecimal(false, digits, scale)
    fun signum() = if (digits == "0") 0 else if (negative) -1 else 1

    fun stripTrailingZeros(): BigDecimal {
        if (digits == "0") return BigDecimal(false, "0", 0)
        val d = digits.trimEnd('0')
        return BigDecimal(negative, d, scale - (digits.length - d.length))
    }

    fun setScale(n: Int, mode: RoundingMode = RoundingMode.HALF_UP): BigDecimal {
        if (n >= scale) return if (digits == "0") BigDecimal(false, "0", n) else BigDecimal(negative, digits + "0".repeat(n - scale), n)
        val cut = scale - n
        val all = digits.padStart(cut + 1, '0')
        val keep = all.dropLast(cut); val rest = all.takeLast(cut)
        val half = rest[0] == '5' && rest.drop(1).all { it == '0' }
        val up = when (mode) { RoundingMode.DOWN -> false; RoundingMode.HALF_UP -> rest[0] >= '5'; RoundingMode.HALF_EVEN -> if (half) (keep.last() - '0') % 2 == 1 else rest[0] >= '5' }
        val d = if (up) plusOne(keep) else keep.trimStart('0').ifEmpty { "0" }
        return BigDecimal(negative && d != "0", d, n)
    }

    fun toPlainString(): String {
        val body = if (scale <= 0) (if (digits == "0") "0" else digits + "0".repeat(-scale)) else digits.padStart(scale + 1, '0').let { it.dropLast(scale) + "." + it.takeLast(scale) }
        return if (negative) "-$body" else body
    }
    fun toDouble() = toPlainString().toDouble()
    override fun toString() = toPlainString()

    private companion object {
        val FORM = Regex("([+-]?)(\\d*)(?:\\.(\\d*))?(?:[eE]([+-]?\\d+))?")
        fun read(s: String): Triple<Boolean, String, Int> {
            val (sign, whole, part, e) = (FORM.matchEntire(s) ?: throw NumberFormatException("not a number: $s")).destructured
            if (whole.isEmpty() && part.isEmpty()) throw NumberFormatException("not a number: $s")
            val d = (whole + part).trimStart('0').ifEmpty { "0" }
            return Triple(sign == "-" && d != "0", d, part.length - (e.ifEmpty { "0" }.toInt()))
        }
        fun plusOne(d: String): String {
            val nines = d.length - d.trimEnd('9').length
            val head = d.dropLast(nines)
            return ((if (head.isEmpty()) "1" else head.dropLast(1) + (head.last() + 1)) + "0".repeat(nines)).trimStart('0').ifEmpty { "0" }
        }
    }
}
