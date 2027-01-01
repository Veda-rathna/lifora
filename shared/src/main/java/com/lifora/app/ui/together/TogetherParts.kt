package com.lifora.app.ui.together

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.CalendarRules
import com.lifora.app.domain.Dates
import com.lifora.app.domain.InputsParse
import com.lifora.app.domain.SampleLink
import com.lifora.app.domain.SocialLink
import com.lifora.app.domain.Together
import com.lifora.app.model.PersonRef
import com.lifora.app.model.Priority
import com.lifora.app.model.Task
import com.lifora.app.ui.components.Field
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassCheck
import com.lifora.app.ui.components.GlassForm
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.SectionHeader
import com.lifora.app.ui.home.rowCheck
import com.lifora.app.ui.login.Setup
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.Tab
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.net.URLEncoder

/*
 * What other pages show of Social Link while the two apps are connected (docs/TOGETHER.md): its people to choose from, and its birthdays, reminders and events.
 * All of it is silent: only Social Link reminds of them. Without a connection none of this is drawn.
 */

private val SocialLink.sample get() = pair == SampleLink.PAIR
private val NOTHING = MutableStateFlow<SocialLink?>(null)

/** What Social Link shares now, with the reminders ticked here; with the sample data what it would share. Null without both. */
@Composable
internal fun socialLink(): SocialLink? {
    if (!Together.on) return null
    val app = LocalApp.current
    val sync = app.session.together
    val state by app.store.state.collectAsState()
    val file by (sync?.file ?: NOTHING).collectAsState()
    return remember(file, state.together, state.togetherAsks, state.settings.sampleIds, state.settings.sampleDay) { (file?.takeIf { it.pair == Together.link(state)?.id } ?: SampleLink.of(state))?.let { Together.shown(it, state) } }
}

/** Says what the other app answered, and opens the connection for who asked for it at the first start. Draws nothing. */
@Composable
internal fun TogetherHooks() {
    val app = LocalApp.current
    val sync = app.session.together ?: return
    val lines by sync.lines.collectAsState()
    LaunchedEffect(lines) { if (lines.isNotEmpty()) { app.toast(lines.takeLast(2).joinToString(" ")); sync.told() } }
    LaunchedEffect(app) { if (Setup.social) { Setup.social = false; app.awaitScreens(); app.go(Tab.SETTINGS, SOCIAL_LINK) } }
}

/** The page in Settings, as a link names it. */
internal const val SOCIAL_LINK = "social-link"

/** Opens a page of Social Link ("person/ID"); it gets what was just changed here first. */
internal fun AppController.openSocialLink(place: String, open: (String) -> Unit) {
    scope.launch {
        session.hurry()
        try { open("${Together.SCHEME}://open/$place") } catch (_: Exception) { toast(if (Together.test) "Social Link Test is not on this device" else "Social Link is not on this device") }
    }
}
private fun enc(id: String) = URLEncoder.encode(id, "UTF-8").replace("+", "%20")

internal fun AppController.tickReminder(r: SocialLink.Plan, done: Boolean) {
    update { Together.ask(it, r, done) }
    toast(if (done) "Done" else "Reopened") { update { Together.ask(it, r, !done) } } // takes it back when it is not sent yet, else asks for the opposite
}

// ---- people to choose ----

/** People of Social Link for a task: the chosen ones, and a box that finds others. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PeopleField(value: List<PersonRef>, onChange: (List<PersonRef>) -> Unit) {
    val from = socialLink() ?: return
    val people = from.people ?: return
    val state by LocalApp.current.store.state.collectAsState()
    var q by remember { mutableStateOf("") }
    val chosen = value.mapTo(HashSet()) { it.id }
    Field("People", hint = if (from.sample) "Sample people. Connect Social Link in Settings to find your own." else if (Together.link(state)?.tasks == true) "From Social Link. It shows this task too, unless it is hidden." else "From Social Link, which does not get this task.") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            for (p in value) Row(Modifier.fillMaxWidth().clip(Corners.Box).clickable(role = Role.Button) { onChange(value - p) }.semantics(mergeDescendants = true) { contentDescription = "Remove ${p.name}" }.heightIn(min = Space.tap), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.bodyLarge)
                    if (p.gone == true) Text("No longer in Social Link", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
                Icon(Icons.Outlined.Close, null, Modifier.padding(horizontal = Space.md).size(20.dp), tint = Lc.muted)
            }
            LTextField(q, { q = it }, placeholder = if (value.isEmpty()) "Find a person" else "Add another person", description = "Find a person in Social Link")
            PersonHits(people, q, chosen) { onChange(value + PersonRef(it.id, it.name)); q = "" }
        }
    }
}

/** The people whose name or nickname holds [q], six at most; nothing until something is typed, unless there are only a few. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonHits(people: List<SocialLink.Person>, q: String, chosen: Set<String>, onPick: (SocialLink.Person) -> Unit) {
    val hits = remember(people, q, chosen) {
        val p = Together.plain(q)
        if (p.isEmpty() && people.size > MOST) emptyList() else people.asSequence().filter { it.id !in chosen && (p.isEmpty() || p in Together.plain(it.name) || it.nick?.let { n -> p in Together.plain(n) } == true) }.take(MOST).toList()
    }
    if (hits.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) { for (p in hits) com.lifora.app.ui.components.LChip(p.name, false, { onPick(p) }, role = Role.Button) }
    else if (q.isNotBlank()) Text("Nobody with this name in Social Link.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
}
private const val MOST = 6

/** The one person of Social Link that somebody in Money owed is. [suggest]: a name to look for, offered but never taken by itself. */
@Composable
internal fun PersonField(value: String?, suggest: String, onChange: (SocialLink.Person?) -> Unit) {
    val from = socialLink() ?: return
    val people = from.people ?: return
    val now = people.find { it.id == value }
    var q by remember { mutableStateOf("") }
    Field("In Social Link", hint = if (from.sample) "Sample people. Connect Social Link in Settings to find your own." else if (now != null) "${now.name} sees nothing of this. It only shows in your own Social Link." else null) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            if (now != null) Row(Modifier.fillMaxWidth().heightIn(min = Space.tap), verticalAlignment = Alignment.CenterVertically) {
                Text(now.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                IconButton({ onChange(null) }, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Close, "Not ${now.name}", tint = Lc.muted) }
            } else {
                LTextField(q, { q = it }, placeholder = "Find a person", description = "Find a person in Social Link")
                PersonHits(people, q.ifBlank { suggest.trim() }, emptySet()) { onChange(it); q = "" }
            }
        }
    }
}

// ---- birthdays, reminders and events ----

/** One of them, for a row or a sheet. */
internal sealed interface FromSocial {
    val key: String
    data class Birthday(val b: SocialLink.Birthday) : FromSocial { override val key get() = "birthday:${b.person.id}:${b.date}" }
    data class Reminder(val r: SocialLink.Plan) : FromSocial { override val key get() = "reminder:${r.id}" }
    data class Event(val e: SocialLink.Plan) : FromSocial { override val key get() = "event:${e.id}" }
}

internal const val SOCIAL_KIND = "social-link"

private fun day(d: String, ref: String) = if (d == ref) "Today" else if (d == Dates.addDays(ref, 1)) "Tomorrow" else Dates.nice(d)
private fun turns(b: SocialLink.Birthday) = b.age?.let { "turns $it" }

/** What of Social Link matters on Home: birthdays of the next seven days, reminders that are due, today's events. */
internal fun homeItems(f: SocialLink, ref: String): List<FromSocial> =
    f.reminders.orEmpty().filter { !it.done && it.date <= ref }.sortedWith(compareBy({ it.date }, { it.time ?: "~" })).map { FromSocial.Reminder(it) } +
        f.events.orEmpty().filter { it.date == ref }.sortedBy { it.time ?: "" }.map { FromSocial.Event(it) } +
        Together.birthdays(f, ref, Dates.addDays(ref, 6)).map { FromSocial.Birthday(it) }

/** The tile on Home. */
@Composable
internal fun SocialHome(f: SocialLink, items: List<FromSocial>, ref: String) {
    val app = LocalApp.current
    var open by remember { mutableStateOf<FromSocial?>(null) }
    var all by rememberSaveable { mutableStateOf(false) }
    SectionHeader(if (f.sample) "From Social Link (sample)" else "From Social Link")
    for (i in if (all) items else items.take(MOST)) androidx.compose.runtime.key(i.key) {
        when (i) {
            is FromSocial.Reminder -> ListRow(
                i.r.title, meta = listOfNotNull(if (i.r.date < ref) "Was due ${Dates.nice(i.r.date)}" else i.r.time?.let(InputsParse::formatTime), f.names(i.r.people).ifEmpty { null }).joinToString(" \u00B7 ").ifEmpty { "Today" },
                metaColor = if (i.r.date < ref) Lc.bad else Lc.muted, onClick = { open = i }, leaving = i.key in app.finishing,
                leading = { GlassCheck(i.key in app.finishing, Modifier.rowCheck().semantics { contentDescription = "Mark ${i.r.title} done" }, onChange = { app.finish(i.key) { app.tickReminder(i.r, true) } }) },
            )
            is FromSocial.Event -> ListRow(i.e.title, meta = listOfNotNull(i.e.time?.let(InputsParse::formatTime) ?: "Today", f.names(i.e.people).ifEmpty { null }).joinToString(" \u00B7 "), onClick = { open = i }, leading = { RowIcon(Icons.Outlined.Event) })
            is FromSocial.Birthday -> ListRow("${i.b.person.name}'s birthday", meta = listOfNotNull(day(i.b.date, ref), turns(i.b)).joinToString(" \u00B7 "), onClick = { open = i }, leading = { RowIcon(Icons.Outlined.Cake) })
        }
    }
    if (items.size > MOST) SecondaryButton(if (all) "Show less" else "${items.size - MOST} more", { all = !all }, Modifier.fillMaxWidth())
    open?.let { SocialSheet(f, it, ref) { open = null } }
}

@Composable
private fun RowIcon(i: androidx.compose.ui.graphics.vector.ImageVector) = Icon(i, null, Modifier.size(22.dp), tint = Lc.muted)

/** Social Link's days in the calendar. They are added only where the calendar is drawn: reminders, widgets and Google Calendar never see them. */
internal fun socialEvents(f: SocialLink?, from: String, to: String, ref: String, showDone: Boolean = false): List<CalendarRules.CalEvent> {
    if (f == null) return emptyList()
    val color = CalendarRules.KIND_COLOR.getValue(SOCIAL_KIND)
    fun event(i: FromSocial, title: String, date: String, time: String?, long: Int, names: String, done: Boolean = false, status: String = "ok"): CalendarRules.CalEvent {
        val start = time?.let(InputsParse::hmToMin)
        return CalendarRules.CalEvent("$SOCIAL_KIND:${i.key}", SOCIAL_KIND, i.key, title, date, start, start?.let { minOf(it + long, 24 * 60) }, color, status = status, recurring = false, done = done, detail = listOfNotNull(names.ifEmpty { null }, "Social Link").joinToString(" \u00B7 "))
    }
    return Together.birthdays(f, from, to).map { event(FromSocial.Birthday(it), "${it.person.name}'s birthday", it.date, null, 0, turns(it).orEmpty()) } +
        f.reminders.orEmpty().filter { it.date in from..to && (showDone || !it.done) }.map { event(FromSocial.Reminder(it), it.title, it.date, it.time, 30, f.names(it.people), it.done, if (!it.done && it.date < ref) "overdue" else "ok") } +
        f.events.orEmpty().filter { it.date in from..to }.map { event(FromSocial.Event(it), it.title, it.date, it.time, 60, f.names(it.people)) }
}

/** The thing behind an event of [socialEvents]. */
internal fun socialItem(f: SocialLink, refId: String): FromSocial? {
    val id = refId.substringAfter(':')
    return when (refId.substringBefore(':')) {
        "reminder" -> f.reminders?.find { it.id == id }?.let { FromSocial.Reminder(it) }
        "event" -> f.events?.find { it.id == id }?.let { FromSocial.Event(it) }
        else -> id.takeLast(10).let { d -> Together.birthdays(f, d, d).find { it.person.id == id.dropLast(11) } }?.let { FromSocial.Birthday(it) }
    }
}

/** One birthday, reminder or event, with what can be done from here. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SocialSheet(f: SocialLink, i: FromSocial, ref: String, onClose: () -> Unit) {
    val app = LocalApp.current
    val web = LocalUriHandler.current
    val who = when (i) { is FromSocial.Birthday -> listOf(i.b.person.id); is FromSocial.Reminder -> i.r.people; is FromSocial.Event -> i.e.people }
    val title = when (i) { is FromSocial.Birthday -> "${i.b.person.name}'s birthday"; is FromSocial.Reminder -> i.r.title; is FromSocial.Event -> i.e.title }
    val date = when (i) { is FromSocial.Birthday -> i.b.date; is FromSocial.Reminder -> i.r.date; is FromSocial.Event -> i.e.date }
    val time = when (i) { is FromSocial.Birthday -> null; is FromSocial.Reminder -> i.r.time; is FromSocial.Event -> i.e.time }
    GlassForm(title, onClose, asks = false, footer = {
        if (!f.sample) GhostButton("Open in Social Link", { onClose(); app.openSocialLink("person/" + enc(who.first()), web::openUri) })
        Spacer(Modifier.weight(1f))
        when (i) {
            is FromSocial.Reminder -> if (i.r.done) SecondaryButton("Reopen", { app.tickReminder(i.r, false); onClose() }) else PrimaryButton("Done", { app.tickReminder(i.r, true); onClose() }, icon = Icons.Outlined.Check)
            is FromSocial.Birthday -> PrimaryButton("Add a task", { onClose(); app.newTaskWith(listOf(PersonRef(i.b.person.id, i.b.person.name)), "${i.b.person.name}'s birthday", if (date < ref) ref else date) })
            is FromSocial.Event -> {}
        }
    }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(listOfNotNull(day(date, ref), time?.let(InputsParse::formatTime), (i as? FromSocial.Birthday)?.let { turns(it.b) }).joinToString(" \u00B7 "), style = MaterialTheme.typography.bodyLarge)
            if (i !is FromSocial.Birthday) f.names(who).ifEmpty { null }?.let { Text("With $it", style = MaterialTheme.typography.bodyMedium) }
            (i as? FromSocial.Event)?.e?.place?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text(if (f.sample) "Sample: this is how things from the app Social Link show here. Connect the two in Settings, Social Link." else if ((i as? FromSocial.Reminder)?.r?.asked == true) "From Social Link, which will hear of your tick soon." else "From Social Link, which also reminds you of it.", style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
    }
}

/** The form for a new task about [people]. */
internal fun AppController.newTaskWith(people: List<PersonRef>, title: String = "", date: String? = Dates.today()) {
    addPrefill = Task(id = "", title = title, dueDate = date, priority = Priority.MEDIUM, reminders = state.settings.taskReminders, createdAt = Dates.today(), people = people)
    add = AddKind.TASK
}
