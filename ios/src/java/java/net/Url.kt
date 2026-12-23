@file:Suppress("UNUSED_PARAMETER")

package java.net

object URLEncoder {
    fun encode(s: String, charset: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = (b.toInt() and 0xff).toChar()
            when {
                c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in ".-*_" -> append(c)
                c == ' ' -> append('+')
                else -> append('%').append(c.code.toString(16).uppercase().padStart(2, '0'))
            }
        }
    }
}

object URLDecoder {
    fun decode(s: String, charset: String): String {
        val out = ArrayList<Byte>(s.length)
        var i = 0
        while (i < s.length) when (val c = s[i]) {
            '+' -> { out += ' '.code.toByte(); i++ }
            '%' -> { out += (s.substring(minOf(i + 1, s.length), minOf(i + 3, s.length)).takeIf { it.length == 2 }?.toIntOrNull(16) ?: throw IllegalArgumentException("Illegal hex characters in escape (%) pattern")).toByte(); i += 3 }
            else -> { val n = if (c.isHighSurrogate() && i + 1 < s.length) 2 else 1; s.substring(i, i + n).encodeToByteArray().forEach { out += it }; i += n }
        }
        return out.toByteArray().decodeToString()
    }
}
