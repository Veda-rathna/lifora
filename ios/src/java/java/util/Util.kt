@file:Suppress("unused")

package java.util

import platform.Foundation.NSLocale
import platform.Foundation.ISOCountryCodes
import platform.Foundation.NSLocaleCountryCode
import platform.Foundation.NSLocaleCurrencyCode
import platform.Foundation.NSUUID
import platform.Foundation.countryCode
import platform.Foundation.currentLocale
import platform.Foundation.languageCode
import kotlin.native.identityHashCode

data class Locale(val language: String, val country: String = "") {
    enum class Category { FORMAT, DISPLAY }
    /** The name of [country] in the language of [l]. */
    fun getDisplayCountry(l: Locale): String = NSLocale(l.language).displayNameForKey(NSLocaleCountryCode, country) ?: country
    companion object {
        val ROOT = Locale("")
        val ENGLISH = Locale("en")
        fun getISOCountries(): Array<String> = NSLocale.ISOCountryCodes.map { it as String }.filter { it.length == 2 }.toTypedArray()
        fun getDefault(): Locale = NSLocale.currentLocale.let { Locale(it.languageCode, it.countryCode.orEmpty()) }
        fun getDefault(@Suppress("UNUSED_PARAMETER") c: Category): Locale = getDefault()
    }
}

class Currency private constructor(val currencyCode: String) {
    companion object {
        /** The money of [l]'s country; null when it is not known, or when there is none ("XXX", Antarctica). */
        fun getInstance(l: Locale): Currency? = (NSLocale("en_${l.country}").objectForKey(NSLocaleCurrencyCode) as? String)?.takeIf { it != "XXX" }?.let(::Currency)
    }
}

class UUID private constructor(private val s: String) {
    override fun toString() = s
    override fun equals(other: Any?) = other is UUID && other.s == s
    override fun hashCode() = s.hashCode()
    companion object { fun randomUUID() = UUID(NSUUID().UUIDString.lowercase()) }
}

/** Finds by the very same object, not by an equal one. */
class IdentityHashMap<K : Any, V> {
    private class Key(val o: Any) {
        override fun equals(other: Any?) = other is Key && other.o === o
        @OptIn(kotlin.experimental.ExperimentalNativeApi::class)
        override fun hashCode() = o.identityHashCode()
    }
    private val map = HashMap<Key, V>()
    operator fun get(k: K): V? = map[Key(k)]
    operator fun set(k: K, v: V) { map[Key(k)] = v }
    fun containsKey(k: K) = Key(k) in map
    fun getValue(k: K): V = map.getValue(Key(k))
}
