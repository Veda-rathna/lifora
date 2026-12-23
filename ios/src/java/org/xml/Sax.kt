package org.xml.sax

/** The attributes of one element. */
class Attributes internal constructor(private val list: List<Pair<String, String>>) {
    val length get() = list.size
    fun getQName(i: Int) = list[i].first
    fun getValue(i: Int) = list[i].second
}
class InputSource(@Suppress("UNUSED_PARAMETER") r: java.io.StringReader)
