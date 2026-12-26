package com.lifora.app.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Areas
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Inbox
import com.lifora.app.model.TaskStatus
import com.lifora.app.platform.BackHandler
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.ScrollBar
import com.lifora.app.platform.rememberUnlock
import com.lifora.app.ui.add.CompleteModal
import com.lifora.app.ui.add.TaskForm
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.GlassPage
import com.lifora.app.ui.components.PageHeader
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.shell.AppLock
import com.lifora.app.ui.shell.DeviceUnlock
import com.lifora.app.ui.shell.HiddenAt
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.LocalShowHidden
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.shell.finishAsking
import com.lifora.app.ui.shell.whenFree
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.track.HabitForm
import com.lifora.app.ui.track.HabitRow
import kotlinx.coroutines.launch

/** Shows the hidden things on the page [at], after asking who is there. A device without any lock has nothing to ask with. */
internal suspend fun DeviceUnlock.showHidden(at: HiddenAt) { if (!ready || ask("Show ${at.what.lowercase()}")) AppLock.hiddenAt = at }

/** The eye at the top of Tasks and Habits, there only while something of that page is hidden. */
@Composable
internal fun HiddenButton(at: HiddenAt) {
    val app = LocalApp.current
    val all by app.store.state.collectAsState()
    if (if (at == HiddenAt.HABITS) all.habits.none { it.hidden == true } else all.tasks.none { it.hidden == true }) return
    val unlock = rememberUnlock()
    val show: () -> Unit = { app.scope.launch { unlock.showHidden(at) } }
    if (IS_COMPUTER) SecondaryButton("Hidden", show, icon = Icons.Outlined.Visibility) else GlassIconButton(Icons.Outlined.Visibility, "Show ${at.what.lowercase()}", show)
}

/** What is hidden on Tasks or Habits, as a page of its own over that page. It closes by itself when the person goes elsewhere or leaves Lifora. */
@Composable
internal fun HiddenPage(at: HiddenAt, width: Dp) {
    val close = { AppLock.hiddenAt = null }
    BackHandler(true, close)
    DisposableEffect(Unit) { onDispose { if (AppLock.hiddenAt == at) AppLock.hiddenAt = null } }
    GlassPage(header = { PageHeader(at.what, onBack = close, width = width) }) { pad ->
        val rows = rememberLazyListState()
        ScrollBar(rows)
        LazyColumn(
            Modifier.widthIn(max = width).fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter), rows,
            contentPadding = PaddingValues(start = Space.pageX, end = Space.pageX, top = pad.calculateTopPadding() + Space.sm, bottom = pad.calculateBottomPadding() + 32.dp),
        ) { item { CompositionLocalProvider(LocalShowHidden provides true) { HiddenList(at) } } }
    }
}

/** The hidden things of [at], with everything their rows can do elsewhere. */
@Composable
internal fun HiddenList(at: HiddenAt) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    val tasks = state.tasks.filter { at != HiddenAt.HABITS && it.hidden == true }.sortedWith(compareBy({ it.status != TaskStatus.ACTIVE }, { it.dueDate.isNullOrEmpty() }, { it.dueDate }))
    val habits = state.habits.filter { at != HiddenAt.TASKS && it.hidden == true }
    val stepsOpen = remember { mutableStateListOf<String>() }
    var task by remember { mutableStateOf<String?>(null) }
    var wait by remember { mutableStateOf<String?>(null) }
    var complete by remember { mutableStateOf<String?>(null) }
    var habit by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(bottom = Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (tasks.isEmpty() && habits.isEmpty()) Text("Nothing is hidden.", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        for (t in tasks) androidx.compose.runtime.key(t.id) {
            TaskRow(
                t, if (t.waiting != null) Inbox.TAB_WAITING else if (t.someday == true) Inbox.TAB_SOMEDAY else Inbox.TAB_ACTIVE, state, ref, paused = false, critReason = null, isCrit = false,
                areaLabel = Areas.visibleAreas(state).find { it.id == t.areaId }?.name.orEmpty(), stepsOpen = t.id in stepsOpen, onToggleSteps = { if (!stepsOpen.remove(t.id)) stepsOpen.add(t.id) },
                onOpen = { task = t.id }, onDone = { app.finishAsking(t) }, onDetails = { app.whenFree(t) { complete = t.id } }, onWait = { wait = t.id },
            )
        }
        val week = (6 downTo 0).map { Dates.addDays(ref, -it) }
        for (h in habits) androidx.compose.runtime.key(h.id) { HabitRow(h, ref, week) { habit = it } }
    }
    state.tasks.find { it.id == task }?.let { TaskForm(it, { task = null }) }
    state.tasks.find { it.id == wait }?.let { WaitingDialog(it) { wait = null } }
    state.tasks.find { it.id == complete }?.let { CompleteModal(it) { complete = null } }
    state.habits.find { it.id == habit }?.let { HabitForm(it, { habit = null }) }
}
