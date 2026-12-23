package org.xml.sax.helpers

import org.xml.sax.Attributes
import org.xml.sax.InputSource

open class DefaultHandler {
    open fun startElement(uri: String?, localName: String?, qName: String, a: Attributes) {}
    open fun endElement(uri: String?, localName: String?, qName: String) {}
    open fun characters(ch: CharArray, start: Int, length: Int) {}
    open fun resolveEntity(publicId: String?, systemId: String?): InputSource? = null
}
