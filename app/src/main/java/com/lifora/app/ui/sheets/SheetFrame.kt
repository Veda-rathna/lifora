package com.lifora.app.ui.sheets

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.runtime.Composable
import com.lifora.app.ui.add.LocalInlineSheets

/**
 * The shell every global sheet uses (the web Modal): phones get a bottom sheet, 600dp and wider a centred dialog
 * (at most 560dp, [maxWidth] to change it). Screenshots draw it inline ([LocalInlineSheets]). Header with [title] and
 * close, a scrolling body, and an optional sticky [footer] row.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SheetFrame(
    title: String, onClose: () -> Unit, subtitle: String? = null, maxWidth: Int = 560, messages: Boolean = false,
    footer: (@Composable FlowRowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) = com.lifora.app.ui.components.GlassForm(title, onClose, inline = LocalInlineSheets.current, subtitle = subtitle, maxWidth = maxWidth, footer = footer, messages = messages, content = content)

