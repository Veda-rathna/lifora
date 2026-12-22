package com.lifora.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import com.lifora.app.ui.components.parseHexColor

/** The pictures inside the widgets. Sizes are in dp; a widget cannot draw, so it is sent the finished picture. */
internal class WidgetCharts(ctx: Context, scale: Float) {
    private val d = ctx.resources.displayMetrics.density
    private val small = 10f * ctx.resources.configuration.fontScale.coerceAtMost(1.3f) * scale * d

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private inline fun picture(w: Float, h: Float, draw: Canvas.() -> Unit): Bitmap =
        Bitmap.createBitmap((w * d).toInt().coerceIn(1, 2400), (h * d).toInt().coerceIn(1, 1600), Bitmap.Config.ARGB_8888).also { Canvas(it).draw() }

    /** The app's progress ring: a faint track and a white arc from the top. */
    fun ring(dp: Int, part: Float, thick: Float = .07f): Bitmap = picture(dp.toFloat(), dp.toFloat()) {
        val s = width * thick
        val r = RectF(s / 2, s / 2, width - s / 2, width - s / 2)
        val p = paint(WidgetColors.TRACK).apply { style = Paint.Style.STROKE; strokeWidth = s; strokeCap = Paint.Cap.ROUND }
        drawOval(r, p)
        p.color = WidgetColors.INK
        if (part > 0f) drawArc(r, -90f, 360f * part.coerceAtMost(1f), false, p)
    }

    /** One bar cut into the slices' colours, with a small gap between them. */
    fun stack(w: Int, h: Int, slices: List<Slice>): Bitmap = picture(w.toFloat(), h.toFloat()) {
        clipPath(Path().apply { addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), height / 2f, height / 2f, Path.Direction.CW) })
        val gap = 2 * d
        val total = slices.sumOf { it.amount }
        var x = 0f
        for (s in slices) {
            val sw = (s.amount / total * (width + gap)).toFloat()
            drawRect(x, 0f, x + (sw - gap).coerceAtLeast(d), height.toFloat(), paint(parseHexColor(s.color).toArgb()))
            x += sw
        }
    }

    /** Bars with [now] in white. [named]: few bars, each with its name under it and its amount above; else only some days are named. */
    fun bars(w: Int, h: Int, bars: List<Slice>, now: Int, named: Boolean): Bitmap = picture(w.toFloat(), h.toFloat()) {
        val text = paint(WidgetColors.MUTED).apply { textSize = small; textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
        val top = if (named) small * 1.5f else 0f
        val floor = height - small * 1.5f
        val step = width / bars.size.toFloat()
        val bw = if (named) minOf(step * .56f, 34 * d) else step * .66f
        val most = bars.maxOf { it.amount }.takeIf { it > 0 } ?: 1.0
        bars.forEachIndexed { n, b ->
            val cx = step * (n + .5f)
            val bh = ((b.amount / most) * (floor - top)).toFloat().coerceAtLeast(2 * d)
            val round = minOf(bw / 2, 5 * d)
            drawRoundRect(cx - bw / 2, floor - bh, cx + bw / 2, floor, round, round, paint(if (b.amount <= 0) WidgetColors.TRACK else if (n == now) WidgetColors.INK else BAR))
            text.color = if (n == now) WidgetColors.INK else WidgetColors.MUTED
            val say = named || n == 0 || (n + 1) % 5 == 0
            if (say) { val half = text.measureText(b.name) / 2; drawText(b.name, cx.coerceIn(half, width - half), height - small * .25f, text) }
            if (named && b.text.isNotEmpty()) drawText(b.text, cx, floor - bh - small * .45f, text)
        }
    }

    /** A white line over a soft light that fades downwards, with a dot on the last point. */
    fun line(w: Int, h: Int, points: List<Double>): Bitmap = picture(w.toFloat(), h.toFloat()) {
        val pad = 5 * d
        val lo = points.min(); val hi = points.max()
        val range = (hi - lo).takeIf { it > 0 } ?: 1.0
        val x = { n: Int -> pad + n * (width - 2 * pad) / (points.size - 1) }
        val y = { v: Double -> if (hi == lo) height / 2f else (pad + (hi - v) / range * (height - 2 * pad)).toFloat() }
        val path = Path().apply { points.forEachIndexed { n, v -> if (n == 0) moveTo(x(n), y(v)) else lineTo(x(n), y(v)) } }
        val under = Path(path).apply { lineTo(x(points.lastIndex), height.toFloat()); lineTo(x(0), height.toFloat()); close() }
        drawPath(under, paint(-1).apply { shader = LinearGradient(0f, 0f, 0f, height.toFloat(), 0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP) })
        drawPath(path, paint(WidgetColors.INK).apply { style = Paint.Style.STROKE; strokeWidth = 2 * d; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND })
        drawCircle(x(points.lastIndex), y(points.last()), 4 * d, paint(WidgetColors.INK))
    }

    /** The habit map: a column for each week, Monday on top, brighter for more done. [pitch] is a day with its gap. */
    fun heat(pitch: Float, m: HeatModel): Bitmap = picture(pitch * m.weeks.size, pitch * 7) {
        val ink = m.color?.let { parseHexColor(it).toArgb() } ?: WidgetColors.INK
        val p = pitch * d
        val gap = p * .18f
        m.weeks.forEachIndexed { x, week ->
            week.forEachIndexed { y, c ->
                if (!c.future) {
                    val col = paint(if (c.level == 0) (if (c.planned) EMPTY else 0x14FFFFFF) else ink)
                    if (c.level > 0) col.alpha = when (c.level) { 1 -> 80; 2 -> 130; 3 -> 190; else -> 255 }
                    drawRoundRect(x * p + gap / 2, y * p + gap / 2, (x + 1) * p - gap / 2, (y + 1) * p - gap / 2, p * .22f, p * .22f, col)
                }
            }
        }
    }

    private companion object { val BAR = 0xFF77777F.toInt(); val EMPTY = 0x2EFFFFFF }
}
