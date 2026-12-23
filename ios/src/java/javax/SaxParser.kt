@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package javax.xml.parsers

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import platform.Foundation.NSData
import platform.Foundation.NSXMLParser
import platform.Foundation.NSXMLParserDelegateProtocol
import platform.darwin.NSObject
import java.io.IOException
import java.io.InputStream
import java.io.toBytes
import java.io.data

class SAXParserFactory private constructor() {
    var isNamespaceAware = false
    fun setFeature(@Suppress("UNUSED_PARAMETER") name: String, @Suppress("UNUSED_PARAMETER") on: Boolean) {}
    fun newSAXParser() = SAXParser()
    companion object { fun newInstance() = SAXParserFactory() }
}

/** The iPhone's own XML reader. A file with a document type is refused: that is how a small file could grow without end or ask for other files. */
class SAXParser internal constructor() {
    fun parse(from: InputStream, h: DefaultHandler) {
        val b = from.readBytes()
        if (b.decodeToString().contains("<!DOCTYPE", ignoreCase = true)) throw IOException("DOCTYPE is not allowed")
        val parser = NSXMLParser(data = b.data())
        parser.shouldResolveExternalEntities = false
        var failed: Throwable? = null
        /** An error in the handler must not pass through Apple's code. */
        fun safe(f: () -> Unit) { if (failed == null) try { f() } catch (e: Throwable) { failed = e; parser.abortParsing() } }
        val delegate = object : NSObject(), NSXMLParserDelegateProtocol {
            override fun parser(parser: NSXMLParser, didStartElement: String, namespaceURI: String?, qualifiedName: String?, attributes: Map<Any?, *>) =
                safe { h.startElement(namespaceURI, null, didStartElement, Attributes(attributes.map { (k, v) -> k.toString() to v.toString() })) }
            override fun parser(parser: NSXMLParser, didEndElement: String, namespaceURI: String?, qualifiedName: String?) = safe { h.endElement(namespaceURI, null, didEndElement) }
            override fun parser(parser: NSXMLParser, foundCharacters: String) = safe { foundCharacters.toCharArray().let { h.characters(it, 0, it.size) } }
            override fun parser(parser: NSXMLParser, foundCDATA: NSData) = safe { foundCDATA.toBytes().decodeToString().toCharArray().let { h.characters(it, 0, it.size) } }
        }
        parser.delegate = delegate
        val ok = parser.parse()
        failed?.let { throw it }
        if (!ok) throw IOException(parser.parserError?.localizedDescription ?: "Invalid XML")
    }
}
