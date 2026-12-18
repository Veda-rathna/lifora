package com.lifora.app.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lifora.app.ui.add.LocalInlineSheets
import com.lifora.app.ui.components.WIDE_DP
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/**
 * The shell every global sheet uses (the web Modal): phones get a bottom sheet, 600dp and wider a centred dialog
 * (at most 560dp, [maxWidth] to change it). Screenshots draw it inline ([LocalInlineSheets]). Header with [title] and
 * close, a scrolling body, and an optional sticky [footer] row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SheetFrame(
    title: String, onClose: () -> Unit, subtitle: String? = null, maxWidth: Int = 560,
    footer: (@Composable FlowRowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    val wide = LocalConfiguration.current.screenWidthDp >= WIDE_DP
    val h = LocalConfiguration.current.screenHeightDp
    when {
        LocalInlineSheets.current -> Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter) {
            Surface(Modifier.widthIn(max = maxWidth.dp).fillMaxWidth().then(if (wide) Modifier.heightIn(max = (h * 0.9f).dp) else Modifier), color = Lc.panel, contentColor = Lc.ink, shape = MaterialTheme.shapes.extraLarge) {
                SheetBody(title, subtitle, onClose, footer, fill = !wide, content)
            }
        }
        wide -> Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Surface(Modifier.widthIn(max = maxWidth.dp).fillMaxWidth(0.92f).heightIn(max = (h * 0.9f).dp).imePadding(), shape = RoundedCornerShape(24.dp), color = Lc.panel, contentColor = Lc.ink) {
                SheetBody(title, subtitle, onClose, footer, fill = false, content)
            }
        }
        else -> ModalBottomSheet(
            onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Lc.panel, contentColor = Lc.ink,
            dragHandle = null, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        ) { SheetBody(title, subtitle, onClose, footer, fill = true, content) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetBody(title: String, subtitle: String?, onClose: () -> Unit, footer: (@Composable FlowRowScope.() -> Unit)?, fill: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column((if (fill) Modifier.fillMaxHeight(0.96f) else Modifier).fillMaxWidth().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.xs).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = Space.sm)) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
            IconButton(onClick = onClose, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Close, contentDescription = "Close") }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
        Column(
            Modifier.weight(1f, fill = fill).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg, vertical = Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.lg), content = content,
        )
        if (footer != null) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
            FlowRow(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.lg, vertical = Space.sm),
                horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End), verticalArrangement = Arrangement.spacedBy(Space.xs),
                itemVerticalAlignment = Alignment.CenterVertically, content = footer,
            )
        }
    }
}
