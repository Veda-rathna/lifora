package com.lifora.app.ui.settings

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.tile.TileKind
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.sheets.SheetFrame
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** Settings > Widgets and voice > Quick Settings buttons: each with Add, which asks the phone to put it into its panel. Before Android 13 an app cannot ask, so it says how. */
@Composable
internal fun TilesSheet(onClose: () -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val canAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    SheetFrame("Quick Settings buttons", onClose, messages = true) {
        Text(
            if (canAsk) "Add one here, or in the panel itself: swipe down twice from the top of the screen, tap the pencil and drag it up."
            else "Swipe down twice from the top of the screen, tap the pencil and drag the ones you want up.",
            style = MaterialTheme.typography.bodyMedium, color = Lc.muted,
        )
        Column(Modifier.fillMaxWidth()) {
            TileKind.entries.forEachIndexed { n, k ->
                val name = stringResource(k.label)
                Row(
                    Modifier.fillMaxWidth().then(if (n > 0) Modifier.topLine() else Modifier).heightIn(min = Space.row).padding(vertical = Space.sm),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    androidx.compose.material3.Icon(painterResource(k.icon), null, Modifier.size(22.dp), tint = Lc.muted)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge)
                        Text(k.about, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                    }
                    if (canAsk) SecondaryButton("Add", { ask(ctx, k, app::toast) }, Modifier.semantics { contentDescription = "Add the $name button" }, icon = Icons.Outlined.Add)
                }
            }
        }
    }
}

/** Android shows its own question with the button in it. After a few refusals it stops asking, and only says that nothing was added. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun ask(ctx: Context, k: TileKind, say: (String) -> Unit) {
    val other = "Your phone did not add it. You can do it in the panel: swipe down twice and tap the pencil."
    runCatching {
        ctx.getSystemService(StatusBarManager::class.java).requestAddTileService(ComponentName(ctx, k.service), ctx.getString(k.label), Icon.createWithResource(ctx, k.icon), ctx.mainExecutor) { r ->
            say(when (r) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Added to Quick Settings"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "It is already in Quick Settings"
                else -> other
            })
        }
    }.onFailure { say(other) }
}
