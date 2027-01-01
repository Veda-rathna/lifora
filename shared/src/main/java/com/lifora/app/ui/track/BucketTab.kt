package com.lifora.app.ui.track

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Goals
import com.lifora.app.domain.Ids
import com.lifora.app.domain.Wishes
import com.lifora.app.domain.money
import com.lifora.app.model.State
import com.lifora.app.model.Wish
import com.lifora.app.ui.add.AttachmentsField
import com.lifora.app.ui.add.MoreDetails
import com.lifora.app.ui.add.formEdit
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.FoldHeader
import com.lifora.app.ui.components.FormFooter
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.cardRows
import com.lifora.app.ui.home.fmtMoney
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.shell.deleteWish
import com.lifora.app.ui.shell.planWish
import com.lifora.app.ui.shell.tickWish
import com.lifora.app.ui.tasks.TSheet
import com.lifora.app.ui.tasks.TipEmpty
import com.lifora.app.ui.theme.Lc

/** "Bucket list" on the page Goals: what to do one day, then what is done. [onGoal] gets the wish that becomes a goal, or the goal it became. */
internal fun LazyListScope.bucketItems(
    columns: Int, state: State, app: AppController, focus: String?, showDone: Boolean, setShowDone: (Boolean) -> Unit, onEdit: (String) -> Unit, onGoal: (Wish) -> Unit,
) {
    if (state.bucket.isEmpty()) { item("bucket-empty") { TipEmpty("bucket", { onEdit(NEW) }) }; return }
    val row: @Composable (Wish) -> Unit = { WishRow(it, state, app, focus == it.id, { onEdit(it.id) }) { onGoal(it) } }
    val groups = Wishes.groups(state)
    for ((name, list) in groups) {
        // all of them for someday: that needs no heading
        if (groups.size > 1 || name == Wishes.THIS_YEAR) item("bucket-$name") { SectionHeader(name, count = list.size) }
        cardRows(list, columns, { it.id }, row)
    }
    val done = Wishes.done(state)
    if (done.isNotEmpty()) {
        item("bucket-done") { FoldHeader("Done", done.size, showDone) { setShowDone(!showDone) } }
        if (showDone) cardRows(done, columns, { it.id }, row)
    }
}

@Composable
private fun WishRow(w: Wish, state: State, app: AppController, on: Boolean, onOpen: () -> Unit, onGoal: () -> Unit) {
    val done = !w.doneAt.isNullOrEmpty()
    val goal = state.goals.find { it.id == w.goalId }
    ListRow(
        w.name, onClick = onOpen, metaLines = 2, quiet = done, leaving = w.id in app.finishing, accent = if (on) Lc.accent else null,
        meta = when {
            done -> "Done ${Dates.nice(w.doneAt!!, true)}"
            else -> listOfNotNull(
                goal?.let { "Goal ${Math.round(Goals.goalProgress(state, it, Dates.today()).overall * 100)}%" }, w.cost?.takeIf { it > 0 }?.let { "About ${fmtMoney(it, state.settings.money)}" },
                w.note?.lineSequence()?.firstOrNull { it.isNotBlank() },
            ).joinToString(" \u00b7 ").ifEmpty { null }
        },
        leading = { GlassCheck(done || w.id in app.finishing, Modifier.semantics { contentDescription = if (done) "Reopen ${w.name}" else "Mark ${w.name} done" }, onChange = { app.tickWish(w.id) }) },
        trailing = if (done) null else ({
            MoreMenu("More actions for ${w.name}", listOf(
                MoreItem(if (goal != null) "Open the goal" else "Make it a goal", Icons.Outlined.Flag, onGoal),
                if (Wishes.thisYear(w)) MoreItem("Move to Someday", Icons.Outlined.Bedtime, { app.planWish(w.id, false) }) else MoreItem("Plan for this year", Icons.Outlined.Event, { app.planWish(w.id, true) }),
                MoreItem("Delete", Icons.Outlined.Delete, { app.deleteWish(w.id) }, danger = true),
            ))
        }),
    )
}

/** New ones, one on each line, or [wish] to edit. */
@Composable
fun WishForm(wish: Wish?, onClose: () -> Unit) {
    val app = LocalApp.current
    val state = appState()
    val live = state.bucket.find { it.id == wish?.id }
    var w by remember { mutableStateOf(wish ?: Wish(Ids.uid(), "", createdAt = Dates.today())) }
    var more by remember { mutableStateOf((w.cost ?: 0.0) > 0 || !w.note.isNullOrEmpty() || !w.attachments.isNullOrEmpty()) }
    val names = if (wish == null) Wishes.names(w.name) else listOf(w.name.trim()).filter { it.isNotEmpty() }
    fun save() {
        if (names.isEmpty()) return
        val out = w.copy(name = names[0], note = w.note?.trim()?.ifEmpty { null })
        app.update { st ->
            if (wish != null) st.copy(bucket = st.bucket.map { if (it.id == wish.id) formEdit(wish, out, it) else it })
            else st.copy(bucket = st.bucket + if (names.size == 1) listOf(out) else names.map { Wish(Ids.uid(), it, year = out.year, createdAt = out.createdAt) })
        }
        // several at once have no photos, and one taken off an old one goes now
        app.dropFiles(wish?.attachments.orEmpty() + w.attachments.orEmpty())
        app.toast(if (wish != null) "Saved" else if (names.size == 1) "Added to your bucket list" else "${names.size} added to your bucket list")
        onClose()
    }
    TSheet(if (wish != null) "Edit bucket list item" else "Add to bucket list", onClose, footer = {
        FormFooter(onClose, "Save", { save() }, names.isNotEmpty(), if (wish != null) "Delete" else null, { app.deleteWish(w.id); onClose() }, true, "Cancel", "Write what you want to do")
    }) {
        if (wish != null) LTextField(w.name, { w = w.copy(name = it) }, label = "What you want to do", wraps = true)
        else LTextField(
            w.name, { w = w.copy(name = it) }, label = "What do you want to do one day?", placeholder = "See the northern lights", singleLine = false, minLines = 3,
            hint = "Several at once? Write each on its own line.",
        )
        Field("When") { Segmented(listOf(true to Wishes.THIS_YEAR, false to Wishes.SOMEDAY), Wishes.thisYear(w), { w = Wishes.plan(w, it) }) }
        if (names.size < 2) MoreDetails(more, { more = it }, sub = "Rough cost, note, photo") {
            AmountField(w.cost, { w = w.copy(cost = it) }, label = "Rough cost", currency = state.settings.money)
            LTextField(w.note ?: "", { w = w.copy(note = it.ifEmpty { null }) }, label = "Note", placeholder = "What it needs, or an easier version", singleLine = false, minLines = 2)
            AttachmentsField(w.attachments.orEmpty(), { w = w.copy(attachments = it) }, hint = "A photo of the place, a ticket, a plan.")
        }
        if (!live?.doneAt.isNullOrEmpty() && !w.doneAt.isNullOrEmpty()) DateField(w.doneAt, { w = w.copy(doneAt = it) }, label = "Done on")
    }
}
