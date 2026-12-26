package com.lifora.app.ui.components

import androidx.compose.ui.unit.Dp
import com.lifora.app.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * The header of a page on a computer: its title and its own add button, written out because there is room. Search, notifications and the state of
 * Google Drive are always in view in the side bar, so they are not repeated here ([showBell], [voice] and [width] are for phones and tablets).
 * [extra]: a button only this page has, before the add button.
 */
@Composable
fun PageHeader(title: String, addLabel: String? = null, onAdd: (() -> Unit)? = null, @Suppress("UNUSED_PARAMETER") showBell: Boolean = true, onBack: (() -> Unit)? = null, @Suppress("UNUSED_PARAMETER") voice: Boolean = false, @Suppress("UNUSED_PARAMETER") width: Dp = Dp.Infinity, extra: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = Space.pageX, end = Space.pageX, top = if (com.lifora.app.platform.LocalFrame.current.height > 0.dp) 2.dp else 20.dp, bottom = 10.dp).heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (onBack != null) GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
        Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
        extra?.invoke()
        if (addLabel != null && onAdd != null) PrimaryButton(addLabel, onAdd, icon = Icons.Outlined.Add)
    }
}
