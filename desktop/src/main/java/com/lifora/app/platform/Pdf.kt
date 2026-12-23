package com.lifora.app.platform

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDFont
import org.apache.pdfbox.pdmodel.font.PDType0Font
import java.awt.Color
import java.io.OutputStream

/*
 * The few calls of Android's PdfDocument, Canvas and Paint that the reports use, drawn with PDFBox. y counts from the top, as on Android.
 */

enum class PaintStyle { FILL, STROKE }
class Typeface private constructor(val bold: Boolean) {
    companion object { val DEFAULT = Typeface(false); val DEFAULT_BOLD = Typeface(true) }
}

class Paint() {
    constructor(from: Paint) : this() { color = from.color; textSize = from.textSize; typeface = from.typeface; style = from.style; strokeWidth = from.strokeWidth }
    var color: Int = 0xFF000000.toInt()
    var textSize = 12f
    var isAntiAlias = true
    var typeface: Typeface? = null
    var style = PaintStyle.FILL
    var strokeWidth = 1f
    fun measureText(s: String): Float = PdfFonts.width(s, typeface?.bold == true, textSize)
}

/** Inter for the letters it has; what no font of the app can write is shown as "?". */
internal object PdfFonts {
    private fun bytes(bold: Boolean) = PdfFonts::class.java.getResourceAsStream(if (bold) "/font/inter-pdf-bold.ttf" else "/font/inter-pdf.ttf")!!
    fun load(doc: PDDocument, bold: Boolean): PDFont = bytes(bold).use { PDType0Font.load(doc, it, true) }
    private val measuring = PDDocument()
    private val fonts = HashMap<Boolean, PDFont>()
    @Synchronized fun width(s: String, bold: Boolean, size: Float): Float { val f = fonts.getOrPut(bold) { load(measuring, bold) }; return f.getStringWidth(clean(f, s)) / 1000 * size }
    fun clean(f: PDFont, s: String): String = buildString {
        s.codePoints().forEach { c -> val ch = String(Character.toChars(c)); append(if (runCatching { f.encode(ch) }.isSuccess) ch else if (Character.isWhitespace(c)) " " else "?") }
    }
}

class PdfDocument {
    private val doc = PDDocument()
    private val fonts = HashMap<Boolean, PDFont>()

    fun page(w: Int, h: Int, no: Int) = Page(PDPage(PDRectangle(w.toFloat(), h.toFloat())).also { doc.addPage(it) }, h.toFloat())
    fun finishPage(p: Page) = p.canvas.out.close()
    fun writeTo(out: OutputStream) = doc.save(out)
    fun close() = doc.close()

    inner class Page(page: PDPage, height: Float) { val canvas = Canvas(PDPageContentStream(doc, page), height) }

    inner class Canvas(internal val out: PDPageContentStream, private val height: Float) {
        private fun paint(p: Paint) { val c = Color(p.color, true); if (p.style == PaintStyle.STROKE) { out.setStrokingColor(c.red / 255f, c.green / 255f, c.blue / 255f); out.setLineWidth(p.strokeWidth) } else out.setNonStrokingColor(c.red / 255f, c.green / 255f, c.blue / 255f) }

        fun drawText(s: String, x: Float, y: Float, p: Paint) {
            val f = fonts.getOrPut(p.typeface?.bold == true) { PdfFonts.load(doc, p.typeface?.bold == true) }
            val c = Color(p.color, true)
            out.setNonStrokingColor(c.red / 255f, c.green / 255f, c.blue / 255f)
            out.beginText(); out.setFont(f, p.textSize); out.newLineAtOffset(x, height - y); out.showText(PdfFonts.clean(f, s)); out.endText()
        }
        fun drawLine(x1: Float, y1: Float, x2: Float, y2: Float, p: Paint) {
            val c = Color(p.color, true)
            out.setStrokingColor(c.red / 255f, c.green / 255f, c.blue / 255f); out.setLineWidth(p.strokeWidth)
            out.moveTo(x1, height - y1); out.lineTo(x2, height - y2); out.stroke()
        }
        fun drawRect(left: Float, top: Float, right: Float, bottom: Float, p: Paint) {
            paint(p); out.addRect(left, height - bottom, right - left, bottom - top)
            if (p.style == PaintStyle.STROKE) out.stroke() else out.fill()
        }
    }
}
fun PdfDocument.page(w: Int, h: Int, no: Int): PdfDocument.Page = this.page(w, h, no)
