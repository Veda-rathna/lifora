package com.lifora.app.ui.components

import com.lifora.app.ui.theme.cardFace
import com.lifora.app.platform.screen
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** One place in a [TileSheet]: a picture and one word. */
data class Tile(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** The sheet behind every "More" with places in it: big tiles, three in a row (two with large text). [below] is for what is not a place of its own. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TileSheet(title: String, tiles: List<Tile>, onDismiss: () -> Unit, below: (@Composable () -> Unit)? = null) {
    GlassSheet(onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = Space.lg, end = Space.lg, bottom = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = Space.xs, vertical = Space.xs).semantics { heading() })
            val columns = if (screen().screenWidthDp / LocalDensity.current.fontScale < 300) 2 else 3
            for (row in tiles.chunked(columns)) Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                for (t in row) TileBox(t, Modifier.weight(1f))
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
            below?.invoke()
        }
    }
}

@Composable
private fun TileBox(t: Tile, modifier: Modifier) = Column(
    modifier.clip(RoundedCornerShape(20.dp)).cardFace(Lc, RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = t.onClick).heightIn(min = 88.dp).padding(horizontal = Space.xs, vertical = Space.md),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterVertically),
) {
    Icon(t.icon, null, Modifier.size(24.dp), tint = Lc.ink)
    Text(t.label, style = MaterialTheme.typography.labelLarge, color = Lc.ink, maxLines = 1, softWrap = false)
}
