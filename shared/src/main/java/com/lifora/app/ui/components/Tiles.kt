package com.lifora.app.ui.components

import com.lifora.app.ui.theme.cardFace
import com.lifora.app.platform.screen
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** One place in a [TileSheet]: a picture and its name. */
data class Tile(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** The sheet behind every "More" with places in it: big tiles, three in a row (two with large text), which can be moved ([MoveWall], [place]). [below] is for what is not a place of its own. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TileSheet(place: String, title: String, tiles: List<Tile>, onDismiss: () -> Unit, below: (@Composable () -> Unit)? = null) {
    GlassSheet(onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = Space.lg, end = Space.lg, bottom = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = Space.xs, vertical = Space.xs).semantics { heading() })
            val columns = if (screen().screenWidthDp / LocalDensity.current.fontScale < 300) 2 else 3
            // the sheet itself would take the scrolling
            MoveWall(place, tiles.map { t -> t.label to { TileBox(t, Modifier.fillMaxWidth()) } }, columns, gap = Space.sm, lines = true, scrolls = false)
            below?.invoke()
        }
    }
}

@Composable
private fun TileBox(t: Tile, modifier: Modifier) = Column(
    modifier.clip(Corners.Box).cardFace(Lc, Corners.Box).clickable(role = Role.Button, onClick = t.onClick).heightIn(min = 88.dp).padding(horizontal = Space.xs, vertical = Space.md),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterVertically),
) {
    Icon(t.icon, null, Modifier.size(24.dp), tint = Lc.ink)
    Text(t.label, style = MaterialTheme.typography.labelLarge, color = Lc.ink, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}
