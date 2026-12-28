package com.lifora.app.ui.add

import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.screen
import com.lifora.app.domain.MoneyStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Accounts
import com.lifora.app.model.Account
import com.lifora.app.model.State
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.components.WIDE_DP
import com.lifora.app.ui.components.FormFooter
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.pressRow

/** Screenshots draw the sheets inline (a real sheet is a separate window). Set true there. */
internal val LocalInlineSheets = compositionLocalOf { false }

/** The web Modal for every add/edit form: a sheet with title, scrolling body and Cancel / Save footer (optional Delete). [actions] sit beside the title. [missing]: what is still needed while Save is off. */
@Composable
internal fun AddSheet(
    title: String, onClose: () -> Unit, onSave: () -> Unit, saveEnabled: Boolean = true,
    deleteLabel: String? = null, onDelete: (() -> Unit)? = null, saveLabel: String = "Save",
    actions: (@Composable () -> Unit)? = null, missing: String? = null, content: @Composable ColumnScope.() -> Unit,
) {
    com.lifora.app.ui.components.GlassForm(title, onClose, inline = LocalInlineSheets.current, footer = {
        FormFooter(onClose, saveLabel, onSave, saveEnabled, deleteLabel, onDelete, true, "Cancel", missing)
    }, actions = actions, asks = true, content = content)
}

/** What one form puts into its sheet, so that a form with two kinds ([MoneyKinds.kt]) changes only the inside and the sheet stays open. [draft]: what was typed so far. */
internal class FormParts(
    val title: String, val onSave: () -> Unit, val saveEnabled: Boolean, val missing: String?, val deleteLabel: String?, val onDelete: (() -> Unit)?,
    val draft: Any, val content: @Composable ColumnScope.() -> Unit,
)

/** The sheet of [p]; [kinds] is the choice between its kinds, above the fields. */
@Composable
internal fun PartsSheet(p: FormParts, onClose: () -> Unit, kinds: (@Composable () -> Unit)? = null) =
    AddSheet(p.title, onClose, p.onSave, p.saveEnabled, p.deleteLabel, p.onDelete, missing = p.missing) { kinds?.invoke(); p.content(this) }

/** Two fields side by side from 600dp, stacked below it (the web's .grid2). */
@Composable
internal fun Grid2(a: (@Composable () -> Unit)?, b: (@Composable () -> Unit)? = null, c: (@Composable () -> Unit)? = null, d: (@Composable () -> Unit)? = null) {
    Grid2List(listOfNotNull(a, b, c, d))
}

/** [Grid2] for any number of fields. */
@Composable
internal fun Grid2List(items: List<@Composable () -> Unit>) {
    if (screen().screenWidthDp >= WIDE_DP) {
        for (pair in items.chunked(2)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            for (it in pair) Column(Modifier.weight(1f)) { it() }
            // a lone field: half the width beside pairs, all of it when it is the only one
            if (pair.size == 1 && (!IS_COMPUTER || items.size > 1)) Column(Modifier.weight(1f)) {}
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) { for (it in items) it() }
    }
}

/** A plain text row that opens and closes a group of fields. [sub], shown while it is closed, tells what is inside. */
@Composable
internal fun MoreDetails(open: Boolean, onToggle: (Boolean) -> Unit, label: String = "More details", sub: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Space.tap).pressRow(Modifier.clickable(role = Role.Button) { onToggle(!open) }.semantics { stateDescription = if (open) "Open" else "Closed" })
                .padding(end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge)
                if (!open && sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
            Icon(if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, null, tint = Lc.muted)
        }
        if (open) Column(verticalArrangement = Arrangement.spacedBy(Space.lg), content = content)
    }
}

/** A little muted paragraph (the web's .muted.small / .hint). */
@Composable
internal fun Note(text: String, modifier: Modifier = Modifier, bad: Boolean = false) {
    Text(text, modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = if (bad) Lc.bad else Lc.muted)
}

/** Category select: "No category" (or [emptyLabel]) plus every category. Value "" means none. */
@Composable
internal fun CategoryField(state: State, value: String?, onChange: (String?) -> Unit, label: String = "Category", emptyLabel: String = "No category") {
    SelectField(
        listOf("" to emptyLabel) + state.categories.map { it.id to it.name }, value ?: "", { onChange(it.ifEmpty { null }) },
        label = label, placeholder = emptyLabel,
    )
}

/**
 * "Paid from" / "Into": which account the money left or reached. Nothing when there are no accounts yet. [options] are the accounts to
 * choose from; the chosen one stays in the list even when it is of another kind. [date] of the entry, to say when it leaves the balance alone.
 */
@Composable
internal fun AccountField(state: State, value: String?, onChange: (String?) -> Unit, label: String, options: List<Account>, none: String = "Not from an account", date: String? = null) {
    val chosen = state.accounts.find { it.id == value }
    val list = if (chosen == null || options.any { it.id == chosen.id }) options else options + chosen
    if (list.isEmpty()) return
    SelectField(listOf("" to none) + list.map { it.id to if (it.currency == null || it.currency == state.settings.currency) it.name else "${it.name} (${it.currency})" }, chosen?.id ?: "", { onChange(it.ifEmpty { null }) }, label = label)
    if (chosen != null && date != null && Accounts.beforeBalance(chosen, date)) Note("Dated before the balance you set for ${Dates.nice(chosen.asOf)}, so that balance stays as it is.")
}

internal fun money(n: Double?, currency: MoneyStyle): String = currency.format(n)

internal fun today(): String = Dates.today()

/** The item a form saves, together with what changed in it while the form was open ([com.lifora.app.core.StateMerge.edit]). */
internal inline fun <reified T : Any> formEdit(opened: T?, edited: T, live: T?): T = com.lifora.app.core.StateMerge.edit(opened, edited, live, kotlinx.serialization.serializer<T>())

internal fun <T> List<T>.replaceOrAddFirst(match: (T) -> Boolean, item: T): List<T> {
    val i = indexOfFirst(match)
    return if (i >= 0) toMutableList().also { it[i] = item } else listOf(item) + this
}
