package com.lifora.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

const val NOT_USED = "Not used yet"

/** One page under [NotUsed]: its name and what it is for. Opening it puts it back in its place (AppController.bringBack). */
class NotUsedPage(val label: String, val about: String, val icon: ImageVector, val open: () -> Unit)

/** The pages the person said they do not need (domain/Uses.kt), folded at the end of a list of pages. Nothing when they use them all. */
@Composable
fun NotUsed(pages: List<NotUsedPage>) {
    if (pages.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        FoldHeader(NOT_USED, pages.size, open) { open = !open }
        if (open) for (p in pages) ListRow(p.label, meta = p.about, onClick = p.open, leading = { Icon(p.icon, null, Modifier.size(20.dp), tint = Lc.muted) })
    }
}
