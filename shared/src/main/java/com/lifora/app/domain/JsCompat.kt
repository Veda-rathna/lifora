package com.lifora.app.domain

import java.text.Collator
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Small helpers that reproduce JavaScript behaviour the web code relies on. Pure Kotlin/JDK. */
internal object JsCompat {
    private val collator: Collator = Collator.getInstance(Locale.ENGLISH)
    private val ISO_MILLIS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    /** a.localeCompare(b): case-insensitive first, lower case before upper case on ties. */
    fun localeCompare(a: String, b: String): Int = collator.compare(a, b)

    /** Math.round: halves round up (towards +infinity). */
    fun round(x: Double): Long = Math.floor(x + 0.5).toLong()

    /** `${n}` for a JS number: whole numbers print without ".0". */
    fun num(x: Double): String = if (x == Math.floor(x) && !x.isInfinite() && Math.abs(x) < 1e15) x.toLong().toString() else x.toString()

    /** new Date().toISOString() */
    fun nowIso(): String = ISO_MILLIS.format(java.time.Instant.now())

    /** instant.toISOString() */
    fun iso(i: java.time.Instant): String = ISO_MILLIS.format(i)
}
