package com.lifora.app.ui.tasks

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.lifora.app.domain.CalendarIn
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Offline
import com.lifora.app.domain.ScheduleRules
import com.lifora.app.ui.components.FoldHeader
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.MoreItem
import com.lifora.app.ui.components.MoreMenu
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import kotlinx.coroutines.flow.MutableStateFlow

/** The heading in To do for events that somebody else put into the Lifora calendar. */
internal const val OFFERS = "From Google Calendar"

/** What can be taken over from the Lifora calendar in Google now ([CalendarIn]). */
@Composable
internal fun calendarOffers(): List<CalendarIn.Offer> {
    val app = LocalApp.current
    // with hidden tasks: one that was taken over and then hidden must not show up here again
    val state by app.store.state.collectAsState()
    val all by remember(app.user, app.session.calendar) { app.session.calendar?.offers ?: MutableStateFlow(emptyList()) }.collectAsState()
    return remember(all, state.tasks, state.googleCalendars) { CalendarIn.open(all, state) }
}

/** The offers above the tasks: nothing becomes a task before the person says so. */
internal fun LazyListScope.offerItems(offers: List<CalendarIn.Offer>, app: AppController, open: Boolean, onToggle: () -> Unit) {
    if (offers.isEmpty()) return
    item("head-$OFFERS", contentType = "head") { FoldHeader(OFFERS, offers.size, open, onToggle = onToggle) }
    if (!open) return
    val usable = offers.filter { !it.odd }
    if (usable.size > 1) item("offers-all") {
        GhostButton("Add ${Offline.plural(usable.size, "task")}", { app.update { CalendarIn.take(it, usable) }; app.toast("${Offline.plural(usable.size, "task")} added") })
    }
    items(offers, key = { "offer-${it.id}" }, contentType = { "offer" }) { o ->
        ListRow(o.title, meta = whenText(o), metaLines = 2, trailing = {
            if (!o.odd) GhostButton("Add task", { app.update { CalendarIn.take(it, listOf(o)) }; app.toast("Added to your tasks") })
            MoreMenu("More actions for ${o.title}", listOf(
                MoreItem("Keep only in Google", Icons.Outlined.Close, {
                    app.session.calendar?.leave(o.id)
                    app.toast("It stays in Google Calendar") { app.session.calendar?.leave(o.id, false) }
                }),
            ))
        })
    }
}

private fun whenText(o: CalendarIn.Offer): String =
    listOfNotNull(Dates.nice(o.date), o.time?.let(ScheduleRules::niceTime), if (o.odd) "stays in Google, a task cannot show its guests, days or repeat" else if (o.repeat != null) "repeats" else null).joinToString(", ")
