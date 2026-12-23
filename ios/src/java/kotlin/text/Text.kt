@file:Suppress("unused", "UNUSED_PARAMETER")

package kotlin.text

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/** Only UTF-8 is ever used. */
class Charset internal constructor()
object Charsets { val UTF_8 = Charset() }

fun String.toByteArray(charset: Charset = Charsets.UTF_8): ByteArray = encodeToByteArray()
/** Damaged bytes become the replacement sign, as in Java. */
fun ByteArray.toString(charset: Charset): String = decodeToString()
fun String(bytes: ByteArray, charset: Charset): String = bytes.decodeToString()

/** Only used for words no language treats in its own way. */
fun String.uppercase(locale: Locale): String = uppercase()
fun String.lowercase(locale: Locale): String = lowercase()

fun String.Companion.format(locale: Locale?, format: String, vararg args: Any?): String = formatted(format, args)
fun String.Companion.format(format: String, vararg args: Any?): String = formatted(format, args)
fun String.format(vararg args: Any?): String = formatted(this, args)
fun String.format(locale: Locale?, vararg args: Any?): String = formatted(this, args)

private val SPEC = Regex("%(0?)(\\d*)(?:\\.(\\d+))?([dfsx%])")

/** %d, %f, %s and %x with a width, zeros in front and a number of decimals: all that is used. Anything else stops with an error instead of printing nonsense. */
private fun formatted(format: String, args: Array<out Any?>): String {
    var next = 0
    val out = SPEC.replace(format) { m ->
        val (zero, width, decimals, kind) = m.destructured
        if (kind == "%") return@replace "%"
        val v = args[next++]
        val s = when (kind) {
            "d" -> (v as Number).toLong().toString()
            "x" -> when (v) { is Byte -> (v.toInt() and 0xff).toString(16); is Int -> v.toUInt().toString(16); else -> (v as Long).toULong().toString(16) }
            "f" -> (v as Number).toDouble().let { d ->
                if (!d.isFinite()) d.toString() else BigDecimal(d.toString()).setScale(decimals.toIntOrNull() ?: 6, RoundingMode.HALF_UP).toPlainString().let { if (d < 0 && !it.startsWith("-")) "-$it" else it }
            }
            else -> v.toString()
        }
        val w = width.toIntOrNull() ?: 0
        if (zero.isEmpty()) s.padStart(w) else if (s.startsWith("-")) "-" + s.drop(1).padStart(w - 1, '0') else s.padStart(w, '0')
    }
    require(SPEC.replace(format, "").none { it == '%' }) { "format not known here: $format" }
    return out
}
