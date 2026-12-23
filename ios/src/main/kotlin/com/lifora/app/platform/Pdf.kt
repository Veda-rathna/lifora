@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.lifora.app.platform

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGContextAddLineToPoint
import platform.CoreGraphics.CGContextFillRect
import platform.CoreGraphics.CGContextMoveToPoint
import platform.CoreGraphics.CGContextSetLineWidth
import platform.CoreGraphics.CGContextStrokePath
import platform.CoreGraphics.CGContextStrokeRect
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSMutableData
import platform.Foundation.NSString
import platform.Foundation.create
import platform.UIKit.NSFontAttributeName
import platform.UIKit.NSForegroundColorAttributeName
import platform.UIKit.UIColor
import platform.UIKit.UIFont
import platform.UIKit.UIFontWeightBold
import platform.UIKit.UIFontWeightRegular
import platform.UIKit.UIGraphicsBeginPDFContextToData
import platform.UIKit.UIGraphicsBeginPDFPageWithInfo
import platform.UIKit.UIGraphicsEndPDFContext
import platform.UIKit.UIGraphicsGetCurrentContext
import platform.UIKit.drawAtPoint
import platform.UIKit.sizeWithAttributes
import java.io.OutputStream
import java.io.toBytes

/*
 * The few calls of Android's PdfDocument, Canvas and Paint that the reports use, drawn by the iPhone. y counts from the top, as on Android.
 * A document is made in one go on one thread: the iPhone keeps the page being drawn for each thread.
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

    internal val font get() = UIFont.systemFontOfSize(textSize.toDouble(), if (typeface?.bold == true) UIFontWeightBold else UIFontWeightRegular)
    internal val paint get() = color.let { UIColor(red = (it shr 16 and 255) / 255.0, green = (it shr 8 and 255) / 255.0, blue = (it and 255) / 255.0, alpha = (it ushr 24) / 255.0) }
    fun measureText(s: String): Float = NSString.create(string = s).sizeWithAttributes(mapOf<Any?, Any>(NSFontAttributeName to font)).useContents { width }.toFloat()
}

class PdfDocument {
    private val data = NSMutableData()
    init { UIGraphicsBeginPDFContextToData(data, CGRectMake(0.0, 0.0, 595.0, 842.0), null) }
    private var ended = false

    fun page(w: Int, h: Int, @Suppress("UNUSED_PARAMETER") no: Int): Page { UIGraphicsBeginPDFPageWithInfo(CGRectMake(0.0, 0.0, w.toDouble(), h.toDouble()), null); return Page() }
    fun finishPage(@Suppress("UNUSED_PARAMETER") p: Page) = Unit
    fun writeTo(out: OutputStream) { close(); out.write(data.toBytes()) }
    fun close() { if (!ended) { ended = true; UIGraphicsEndPDFContext() } }

    class Page { val canvas = Canvas() }

    class Canvas {
        fun drawText(s: String, x: Float, y: Float, p: Paint) {
            val f = p.font
            NSString.create(string = s).drawAtPoint(CGPointMake(x.toDouble(), y - f.ascender), mapOf<Any?, Any>(NSFontAttributeName to f, NSForegroundColorAttributeName to p.paint))
        }
        fun drawLine(x1: Float, y1: Float, x2: Float, y2: Float, p: Paint) {
            val c = UIGraphicsGetCurrentContext() ?: return
            p.paint.setStroke(); CGContextSetLineWidth(c, p.strokeWidth.toDouble())
            CGContextMoveToPoint(c, x1.toDouble(), y1.toDouble()); CGContextAddLineToPoint(c, x2.toDouble(), y2.toDouble()); CGContextStrokePath(c)
        }
        fun drawRect(left: Float, top: Float, right: Float, bottom: Float, p: Paint) {
            val c = UIGraphicsGetCurrentContext() ?: return
            val r = CGRectMake(left.toDouble(), top.toDouble(), (right - left).toDouble(), (bottom - top).toDouble())
            if (p.style == PaintStyle.STROKE) { p.paint.setStroke(); CGContextSetLineWidth(c, p.strokeWidth.toDouble()); CGContextStrokeRect(c, r) } else { p.paint.setFill(); CGContextFillRect(c, r) }
        }
    }
}
fun PdfDocument.page(w: Int, h: Int, no: Int): PdfDocument.Page = this.page(w, h, no)
