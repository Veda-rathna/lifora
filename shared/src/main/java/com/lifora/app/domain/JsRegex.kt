package com.lifora.app.domain

import java.util.regex.Pattern

/**
 * Builds java.util.regex patterns that behave like JavaScript regex literals (non-unicode mode):
 *  - \s is the JS whitespace set (incl. NBSP, BOM, U+2028/9), \b is ASCII word boundary, \w \d stay ASCII,
 *  - `.` does not match \n \r U+2028 U+2029, `$` means end of input only (Java would also match before a final newline),
 *  - the i flag folds ASCII only.
 * Write the pattern exactly as in the TypeScript source (use raw strings).
 */
internal object JsRegex {
    private const val WS = " \\t\\n\\u000B\\f\\r\\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff"
    private const val WORD = "A-Za-z0-9_"
    private const val BOUNDARY = "(?:(?<=[$WORD])(?![$WORD])|(?<![$WORD])(?=[$WORD]))"
    private const val NOT_BOUNDARY = "(?:(?<=[$WORD])(?=[$WORD])|(?<![$WORD])(?![$WORD]))"

    fun translate(p: String): String {
        val sb = StringBuilder()
        var inClass = false
        var i = 0
        while (i < p.length) {
            val c = p[i]
            if (c == '\\' && i + 1 < p.length) {
                val n = p[i + 1]
                when {
                    n == 's' -> sb.append(if (inClass) WS else "[$WS]")
                    n == 'S' && !inClass -> sb.append("[^$WS]")
                    n == 'b' && !inClass -> sb.append(BOUNDARY)
                    n == 'B' && !inClass -> sb.append(NOT_BOUNDARY)
                    else -> sb.append(c).append(n)
                }
                i += 2
                continue
            }
            when {
                inClass -> { if (c == ']') inClass = false; sb.append(c) }
                c == '[' -> { inClass = true; sb.append(c) }
                c == '.' -> sb.append("[^\\n\\r\\u2028\\u2029]")
                c == '$' -> sb.append("\\z")
                else -> sb.append(c)
            }
            i++
        }
        return sb.toString()
    }

    /** flags: 'i' ignore case (ASCII), 'u' unicode property classes allowed (nothing else changes). */
    fun re(pattern: String, flags: String = ""): Regex {
        // Pattern.toRegex() keeps the flags as given; Regex(String, IGNORE_CASE) would add UNICODE_CASE (not what JS does).
        val f = if ('i' in flags) Pattern.CASE_INSENSITIVE else 0
        return Pattern.compile(translate(pattern), f).toRegex()
    }

    fun isSpace(c: Char): Boolean = c in " \t\n\u000B\u000C\r\u00a0\u1680\u2028\u2029\u202f\u205f\u3000\ufeff" || c in '\u2000'..'\u200a'

    /** String.prototype.trim */
    fun trim(s: String): String {
        var a = 0
        var b = s.length
        while (a < b && isSpace(s[a])) a++
        while (b > a && isSpace(s[b - 1])) b--
        return s.substring(a, b)
    }

    /** Escapes text for use inside a pattern: text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') */
    fun escape(s: String): String {
        val sb = StringBuilder()
        for (c in s) { if (c in ".*+?^\${}()|[]\\") sb.append('\\'); sb.append(c) }
        return sb.toString()
    }
}
