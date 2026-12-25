package com.lifora.app.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.lifora.app.platform.Zoom
import com.lifora.app.platform.FrameButton
import com.lifora.app.platform.LocalFrame
import com.lifora.app.platform.WindowFrame
import com.lifora.app.platform.WindowFrame.Kind
import com.lifora.app.ui.theme.Lc

/** The top of the window, over the app and without a colour of its own: it can be dragged, and on Windows and Linux the three buttons stand in it. */
@Composable
fun WindowBar(modifier: Modifier = Modifier) {
    val f = LocalFrame.current
    if (f.kind == Kind.SYSTEM) return
    Strip(f, modifier)
    // without a border of the system a dark window would melt into a dark desktop
    if (f.kind == Kind.LINUX && !f.maximised) Box(Modifier.fillMaxSize().border(1.dp, Lc.line2))
}

/** The same once more on top of an open dialog, which otherwise keeps the mouse to itself: the window can still be moved, put away and closed. */
@Composable
fun WindowBarOverDialog() {
    val f = LocalFrame.current
    if (f.kind != Kind.LINUX && f.kind != Kind.MAC) return
    val d = LocalDensity.current
    Popup(TopLeft, properties = PopupProperties(focusable = false, dismissOnBackPress = false, dismissOnClickOutside = false)) {
        CompositionLocalProvider(LocalDensity provides Density(d.density * 100f / Zoom.percent, d.fontScale)) { Strip(f) }
    }
}
private object TopLeft : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

@Composable
private fun Strip(f: WindowFrame, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(f.height).then(if (f.kind == Kind.WINDOWS) Modifier else Modifier.movesWindow(f))) {
        val shown = if (LocalWindowInfo.current.isWindowFocused) Lc.ink else Lc.faint
        when (f.kind) {
            Kind.WINDOWS -> Row(Modifier.align(Alignment.TopEnd), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.onSizeChanged { f.extra = it.width }) { UpdateButton(22.dp, Modifier.padding(end = 6.dp)) }
                for (b in FrameButton.entries) WindowsButton(b, f, shown)
            }
            Kind.LINUX -> Row(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { UpdateButton(22.dp); for (b in FrameButton.entries) LinuxButton(b, f, shown) }
            // beside the three buttons of the Mac
            else -> UpdateButton(20.dp, Modifier.align(Alignment.CenterStart).padding(start = 80.dp))
        }
    }
}

/** "Update", beside the minimise button, only while there is a newer Lifora (Updates.kt). */
@Composable
private fun UpdateButton(height: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val v = Updates.found ?: return
    Box(modifier) { Tip(updateName(v)) { UpdatePill(v, height) } }
}

/** Dragging moves the window, a double click makes it as large as the screen or small again. */
@Composable
private fun Modifier.movesWindow(f: WindowFrame): Modifier {
    val twice = LocalViewConfiguration.current.doubleTapTimeoutMillis
    return pointerInput(f) {
        var last = 0L
        awaitEachGesture {
            val down = awaitFirstDown()
            if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
            if (down.uptimeMillis - last < twice) { last = 0; f.onMaximise(); return@awaitEachGesture }
            last = down.uptimeMillis
            while (true) {
                val p = awaitPointerEvent().changes.first()
                if (!p.pressed) break
                if ((p.position - down.position).getDistance() > 4.dp.toPx()) { last = 0; f.onMove(); break }
            }
        }
    }
}

private fun name(b: FrameButton, f: WindowFrame) = when (b) { FrameButton.MINIMISE -> "Minimise"; FrameButton.MAXIMISE -> if (f.maximised) "Make the window smaller" else "Maximise"; FrameButton.CLOSE -> "Close" }
private fun run(b: FrameButton, f: WindowFrame) = when (b) { FrameButton.MINIMISE -> f.onMinimise(); FrameButton.MAXIMISE -> f.onMaximise(); FrameButton.CLOSE -> f.onClose() }

/** Only drawn here: Windows itself takes the mouse over the buttons (platform/WindowsFrame.kt), so its window layouts come up over the middle one. */
@Composable
private fun WindowsButton(b: FrameButton, f: WindowFrame, ink: Color) {
    val over = f.over == b
    val close = b == FrameButton.CLOSE
    val back by animateColorAsState(if (!over) Color.Transparent else if (close) Color(if (f.pressed == b) 0xFFA52418 else 0xFFC42B1C) else Lc.wash(if (f.pressed == b) .08f else .12f), label = "button")
    Box(Modifier.width(WindowFrame.BUTTON).height(WindowFrame.HEIGHT).background(back).semantics { contentDescription = name(b, f) }, contentAlignment = Alignment.Center) { Mark(b, f.maximised, if (over && close) Color.White else if (over) Lc.ink else ink, 10) }
}

@Composable
private fun LinuxButton(b: FrameButton, f: WindowFrame, ink: Color) {
    val mouse = remember { MutableInteractionSource() }
    val over by mouse.collectIsHoveredAsState()
    val back by animateColorAsState(Lc.wash(if (over) .2f else .1f), label = "button")
    Box(
        Modifier.size(22.dp).clip(CircleShape).background(back).hoverable(mouse).clickable(mouse, null, role = Role.Button, onClickLabel = name(b, f)) { run(b, f) }.semantics { contentDescription = name(b, f) },
        contentAlignment = Alignment.Center,
    ) { Mark(b, f.maximised, ink, 8) }
}

/** The usual signs, as thin lines that stay sharp at every display scale. */
@Composable
private fun Mark(b: FrameButton, small: Boolean, ink: Color, size: Int) = Canvas(Modifier.size(size.dp)) {
    val w = maxOf(1f, kotlin.math.round(1.dp.toPx()))
    val s = this.size.width; val h = w / 2
    when (b) {
        FrameButton.MINIMISE -> { val y = kotlin.math.floor(s / 2) + h; drawLine(ink, Offset(0f, y), Offset(s, y), w) }
        FrameButton.MAXIMISE -> if (!small) drawRect(ink, Offset(h, h), Size(s - w, s - w), style = Stroke(w)) else {
            val d = kotlin.math.round(s * .2f)
            drawRect(ink, Offset(h, d + h), Size(s - d - w, s - d - w), style = Stroke(w))
            drawLine(ink, Offset(d, h), Offset(s, h), w); drawLine(ink, Offset(s - h, 0f), Offset(s - h, s - d), w)
        }
        FrameButton.CLOSE -> { drawLine(ink, Offset(0f, 0f), Offset(s, s), w * 1.05f); drawLine(ink, Offset(s, 0f), Offset(0f, s), w * 1.05f) }
    }
}
