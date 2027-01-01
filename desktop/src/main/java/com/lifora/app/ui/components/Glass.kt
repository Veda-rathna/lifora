package com.lifora.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lifora.app.platform.screen
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.glass

/*
 * The computer's side of the glass look (the phone's is in app/). A window has room, so nothing floats over a moving page: headers stand above
 * their page, controls are painted glass, and what is a bottom sheet on a phone is a box in the middle of the window.
 */

/** Always null here: there is no moving page behind a control. */
val LocalGlassBackdrop = compositionLocalOf<Any?> { null }

@Composable
fun Modifier.liquidGlass(shape: CornerBasedShape = CircleShape, tint: Color = Lc.glassClear, blur: Dp = 10.dp, bend: Dp = 8.dp): Modifier = glass(Lc, shape, Lc.glass)

/** A page with its [header] on top and sections that fade into each other. The header does not cover the content, so the given padding is only air. */
@Composable
fun <T> GlassPage(section: T, modifier: Modifier = Modifier, header: @Composable ColumnScope.() -> Unit, content: @Composable BoxScope.(T, PaddingValues) -> Unit) {
    Column(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, content = header)
        Box(Modifier.weight(1f).fillMaxWidth()) { PageFade(section) { at -> content(at, PaddingValues(top = 4.dp, bottom = LocalBottomBar.current)) } }
    }
}

/** Nothing is blurred here, but every box over the page calls this: the top of the window must stay in reach. */
@Composable
fun BlurBehind(@Suppress("UNUSED_PARAMETER") radius: Dp = 22.dp, @Suppress("UNUSED_PARAMETER") shown: Float = 1f, @Suppress("UNUSED_PARAMETER") leaving: Boolean = false) = com.lifora.app.ui.shell.WindowBarOverDialog()

@Composable
fun popupColor(): Color = Lc.sheet

/** On a computer a sheet is a box in the middle of the window, as wide as a form. Esc or a click beside it closes it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(
    onDismissRequest: () -> Unit, @Suppress("UNUSED_PARAMETER") stays: () -> Boolean = { false }, @Suppress("UNUSED_PARAMETER") sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    @Suppress("UNUSED_PARAMETER") dragHandle: (@Composable () -> Unit)? = null, @Suppress("UNUSED_PARAMETER") fullHeight: Boolean = false, content: @Composable ColumnScope.() -> Unit,
) = GlassDialog(onDismissRequest, Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(max = (screen().screenHeightDp * .85f).dp)) { Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), content = content) }

/** The app's centred pop-up. [modifier] sizes the panel. */
@Composable
fun GlassDialog(onDismissRequest: () -> Unit, modifier: Modifier = Modifier, properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false), content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) { GlassPanel(modifier, content = content); com.lifora.app.ui.shell.OverPage(); com.lifora.app.ui.shell.WindowBarOverDialog() }
}
