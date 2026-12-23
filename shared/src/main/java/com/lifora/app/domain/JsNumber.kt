package com.lifora.app.domain

import java.math.BigDecimal

/** JavaScript number <-> string rules (Number(s), String(n)) for ports of web code. Pure Kotlin/JDK. */
internal object JsNumber {
    private val DECIMAL = JsRegex.re("""^[+-]?(?:\d+\.?\d*|\.\d+)(?:e[+-]?\d+)?$""", "i")
    private val HEX = JsRegex.re("""^0x[0-9a-f]+$""", "i")
    private val BIN = JsRegex.re("""^0b[01]+$""", "i")
    private val OCT = JsRegex.re("""^0o[0-7]+$""", "i")

    /** Number(s): NaN when the text is not a number. Whitespace around it is ignored; an empty string is 0. */
    fun toNumber(raw: String): Double {
        val s = JsRegex.trim(raw)
        if (s.isEmpty()) return 0.0
        return when {
            s == "Infinity" || s == "+Infinity" -> Double.POSITIVE_INFINITY
            s == "-Infinity" -> Double.NEGATIVE_INFINITY
            HEX.matches(s) -> java.math.BigInteger(s.substring(2), 16).toDouble()
            BIN.matches(s) -> java.math.BigInteger(s.substring(2), 2).toDouble()
            OCT.matches(s) -> java.math.BigInteger(s.substring(2), 8).toDouble()
            DECIMAL.matches(s) -> s.toDouble()
            else -> Double.NaN
        }
    }

    /** String(n) for a JS number (no ".0", exponent form beyond 1e21 / below 1e-6, "NaN", "Infinity"). */
    fun toString(x: Double): String {
        if (x.isNaN()) return "NaN"
        if (x == 0.0) return "0"
        if (x.isInfinite()) return if (x > 0) "Infinity" else "-Infinity"
        val neg = x < 0
        val bd = BigDecimal(java.lang.Double.toString(Math.abs(x))).stripTrailingZeros()
        val digits = bd.unscaledValue().toString()
        val k = digits.length
        val n = k - bd.scale()
        val body = when {
            n in k..21 -> digits + "0".repeat(n - k)
            n in 1..21 -> digits.substring(0, n) + "." + digits.substring(n)
            n in -5..0 -> "0." + "0".repeat(-n) + digits
            else -> {
                val e = n - 1
                val mant = if (k == 1) digits else digits[0] + "." + digits.substring(1)
                mant + "e" + (if (e < 0) "-" else "+") + Math.abs(e)
            }
        }
        return if (neg) "-$body" else body
    }

    /** String(Math.round(x)) */
    fun roundToString(x: Double): String {
        if (x.isNaN() || x.isInfinite()) return toString(x)
        return toString(Math.floor(x + 0.5))
    }

    /** Math.round(x) as an Int (saturating). */
    fun roundInt(x: Double): Int = Math.floor(x + 0.5).coerceIn(Int.MIN_VALUE.toDouble(), Int.MAX_VALUE.toDouble()).toInt()
}
