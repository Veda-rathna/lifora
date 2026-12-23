package java.util.regex

class Pattern private constructor(private val regex: Regex) {
    fun toRegex() = regex
    companion object {
        const val CASE_INSENSITIVE = 2
        fun compile(p: String, flags: Int = 0) = Pattern(if (flags and CASE_INSENSITIVE != 0) Regex(p, RegexOption.IGNORE_CASE) else Regex(p))
    }
}
