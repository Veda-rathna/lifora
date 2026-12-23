@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package java.text

import platform.Foundation.NSLocale
import platform.Foundation.NSMakeRange
import platform.Foundation.NSString
import platform.Foundation.compare
import platform.Foundation.create
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.decomposedStringWithCompatibilityMapping
import java.util.Locale

private fun ns(s: String): NSString = NSString.create(string = s)

object Normalizer {
    enum class Form { NFD, NFKD }
    fun normalize(s: String, f: Form): String = ns(s).let { if (f == Form.NFD) it.decomposedStringWithCanonicalMapping else it.decomposedStringWithCompatibilityMapping }
}

/** The order of words in a language: small and capital letters together, small first. */
class Collator private constructor(language: String) {
    private val locale = NSLocale(language)
    fun compare(a: String, b: String): Int = ns(a).compare(b, options = 0uL, range = NSMakeRange(0uL, a.length.toULong()), locale = locale).toInt()
    companion object { fun getInstance(l: Locale) = Collator(l.language) }
}
