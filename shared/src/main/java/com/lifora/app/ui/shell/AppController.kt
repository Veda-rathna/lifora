package com.lifora.app.ui.shell

import com.lifora.app.domain.Edition
import com.lifora.app.domain.APP
import com.lifora.app.domain.Use
import com.lifora.app.domain.Uses
import com.lifora.app.platform.DEVICE
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.prefs
import com.lifora.app.ui.calendar.CalPrefs
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.platform.systemToast
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.lifora.app.core.StateMerge
import com.lifora.app.data.ApiError
import com.lifora.app.domain.UrlActions
import com.lifora.app.ui.together.SOCIAL_LINK
import com.lifora.app.ui.together.newTaskWith
import com.lifora.app.data.CalendarSync
import com.lifora.app.data.Session
import com.lifora.app.data.StateStore
import com.lifora.app.model.State
import com.lifora.app.model.User
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The main places. Home, Calendar and Tasks are in the bar, [MONEY] is all there is in the app Money; the rest is reached through the [Place]s under More. */
enum class Tab(val route: String, val label: String) {
    HOME("home", "Home"), CALENDAR("calendar", "Calendar"), TASKS("tasks", "Tasks"), MONEY("money", "Money"),
    TRACK("track", "Track"), ASSETS("assets", "Assets"), SETTINGS("settings", "Settings"), NOTIFICATIONS("notifications", "Notifications");

    companion object {
        /** The page the app opens with. */
        val START get() = if (Edition.money) MONEY else HOME
        /** What the app Money does not have. */
        val LIFE = setOf(HOME, CALENDAR, TASKS, TRACK, ASSETS)
        /** The tabs that are always in reach. */
        val MAIN get() = if (Edition.money) listOf(MONEY) else listOf(HOME, CALENDAR, TASKS)
        val MORE = listOf(TRACK, ASSETS, SETTINGS)
        fun of(route: String?): Tab? = entries.firstOrNull { route?.substringBefore('?') == it.route }
    }
}

/** What the Add menu and page add buttons can open (App.tsx AddKind). */
enum class AddKind { MENU, TASK, ASSET, SUB, EXPENSE, INCOME, RECEIVED, IMPORT, TEMPLATE, HABIT, MONEY_MENU, TRANSFER, ACCOUNT, REPEAT, BILL, BUDGET, GOAL, RENEWAL, WISH, TOP_LIST }

/** How long a ticked row stays to show its tick, cross out its title and fold away. */
const val LEAVE_MS = 620L

/** A question in the app's own dialog (ask() in the web app's ui.tsx). */
data class Ask(val title: String, val body: String? = null, val ok: String = "OK", val cancel: String? = "Cancel", val danger: Boolean = false, val answer: CompletableDeferred<Boolean> = CompletableDeferred())

/** Global modal sheets opened from anywhere (search, today summary, auto-plan...). Screens add their own. */
sealed interface ShellModal {
    data object Search : ShellModal
    data object Today : ShellModal
    data class Quick(val text: String) : ShellModal
    /** Speak to add; [money] on the money pages, where every sentence is about money. */
    data class Voice(val money: Boolean = false) : ShellModal
    data class AutoPlan(val taskIds: List<String>? = null, val days: Int? = null) : ShellModal
    /** Kinds of days; [date] is the one to set first, today when null. */
    data class DayTypes(val date: String? = null) : ShellModal
}

/**
 * Everything a screen needs from the app, given through [LocalApp]:
 * the data ([state], [update]), navigation ([go]), messages ([toast], [ask]) and the shared sheets.
 */
@Stable
class AppController(
    val session: Session,
    user: User,
    val store: StateStore,
    private val nav: NavHostController?,
    val snackbar: SnackbarHostState,
    val scope: CoroutineScope,
    private val context: com.lifora.app.platform.PlatformContext? = null,
    private val leave: (Tab, String?) -> Unit = { _, _ -> },
) {
    /** False in the box a widget opens over the home screen (widget/WidgetAddActivity): it has the forms but no pages, so [go] leaves for the app. */
    val inApp: Boolean get() = nav != null

    /** Whose data this is; changes when Google Drive is connected. */
    var user by mutableStateOf(user)

    /** On-device UI preferences (what the web keeps in localStorage). */
    val prefs = UiPrefs(context)

    /** Where the person put the tiles of the pages (ui/components/MoveWall.kt). */
    val tiles = TileOrder(prefs)

    /** The global focus timer; survives tab switches. */
    val focus = FocusController(this, prefs)

    /** The timer alone on the screen while nobody touches anything (ui/shell/FocusCalm.kt). */
    val calm = CalmTimer(prefs)

    /** The look, colours, tiles and other choices this device has in common with the person's other ones. */
    val choices = SharedChoices(prefs, context?.prefs(CalPrefs.FILE), user.id) { Appearance.load(prefs); tiles.load(); focus.loadSaved() }

    /** What the menu of a task opened over the page (its form, a date, who it waits for), or null. */
    var taskAsk by mutableStateOf<com.lifora.app.ui.tasks.TaskAsk?>(null)

    /** The task the "This keeps slipping" sheet is about, or null. */
    var pushOffer by mutableStateOf<com.lifora.app.model.Task?>(null)

    /** Call right after a push, snooze or move was saved, with the task as saved (PushOffer.tsx offerAfterPush). */
    fun offerAfterPush(task: com.lifora.app.model.Task) { if (com.lifora.app.domain.Pushes.shouldOffer(task)) pushOffer = task }

    /** Connection state (the browser's online / offline events). */
    val net = com.lifora.app.data.NetWatch(context)

    /** Opens Google's page to connect Google Drive or to sign in again, with the permission for Google Calendar when true; set by ShellHooks, which then calls [connected]. */
    var connectGoogle: (calendar: Boolean) -> Unit = {}
    fun connectDrive() = connectGoogle(session.usesCalendar)
    private var waitingForGoogle: CompletableDeferred<ApiError?>? = null

    /** Google's page is done; [e] is what went wrong. */
    fun connected(e: ApiError?) {
        val w = waitingForGoogle
        waitingForGoogle = null
        // more than a line, from a version for trying out: it has to stay until it is read
        val long = e?.message?.takeIf { '\n' in it }
        if (w != null) w.complete(e)
        else if (long != null) scope.launch { ask(Ask("Google Drive was not connected", long, cancel = null)) }
        else toast(e?.message ?: "Google Drive connected")
    }

    /** Runs [what] with Google Calendar. When Lifora has no permission for it yet, Google's page asks first. Throws [ApiError]. */
    suspend fun <T> withCalendar(what: suspend (CalendarSync) -> T): T {
        session.calendar?.let { c -> try { return what(c) } catch (e: ApiError) { if (e.status != ApiError.SIGN_IN) throw e } }
        if (connecting) throw ApiError(ApiError.CANCELLED, "Google's page is open already.")
        val answer = CompletableDeferred<ApiError?>().also { waitingForGoogle = it }
        connectGoogle(true)
        answer.await()?.let { throw it }
        val c = session.calendar ?: throw ApiError.signIn()
        // Google's page has a tick box for each permission
        return try { what(c) } catch (e: ApiError) { throw if (e.status == ApiError.SIGN_IN) ApiError(403, "$APP was not allowed to make its calendar. Try again and leave that box ticked.") else e }
    }

    /** Social Link made these two shared files and sent the person here to connect them (Settings, Social Link). */
    var sharedFiles by mutableStateOf<List<String>>(emptyList())

    /** Opens Google's page for the two files shared with Social Link, with the ids to pick or none when Lifora makes them; set by ShellHooks, which then calls [shared]. */
    var askShared: (files: List<String>) -> Unit = { shared(Result.failure(ApiError(501, "This $APP cannot be connected with Social Link."))) }
    private var waitingForShared: CompletableDeferred<Result<List<String>>>? = null
    fun shared(answer: Result<List<String>>) { waitingForShared?.complete(answer); waitingForShared = null }

    /** Asks for the permission for the shared files and returns the picked ones. Throws [ApiError]. */
    suspend fun allowShared(files: List<String>): List<String> {
        if (waitingForShared != null) throw ApiError(ApiError.CANCELLED, "Google's page is open already.")
        val answer = CompletableDeferred<Result<List<String>>>().also { waitingForShared = it }
        askShared(files)
        return answer.await().getOrThrow()
    }

    /** Connects Google Drive first when the data is only on this device. Throws [ApiError]. */
    suspend fun needDrive() {
        if (session.drive != null) return
        if (connecting) throw ApiError(ApiError.CANCELLED, "Google's page is open already.")
        val answer = CompletableDeferred<ApiError?>().also { waitingForGoogle = it }
        connectDrive()
        answer.await()?.let { throw it }
    }

    /** True while [connectGoogle] runs. */
    var connecting by mutableStateOf(false)

    /** Opens what a link, shortcut or notification asked for (App.tsx takeUrl). */
    fun handleLaunch(r: com.lifora.app.domain.LaunchRequest) {
        r.tab?.let { name -> Tab.of(name)?.let { go(it, r.focus) } }
        when (r.action) {
            "quick" -> if (r.voice) modal = ShellModal.Voice() else add = AddKind.MENU
            "task" -> if (Edition.money) add = AddKind.BILL else {
                // only a person Social Link really shares; anybody can write a link
                val p = session.together?.file?.value?.people?.find { it.id == r.person }
                if (p != null) newTaskWith(listOf(com.lifora.app.model.PersonRef(p.id, p.name))) else add = AddKind.TASK
            }
            UrlActions.CONNECT -> if (com.lifora.app.domain.Together.on) { sharedFiles = r.files; go(Tab.SETTINGS, SOCIAL_LINK) }
            // Lifora itself has nothing about money: an old link or button then opens what can be added
            "expense" -> add = if (Edition.money) AddKind.EXPENSE else AddKind.MENU
            "income" -> add = if (Edition.money) AddKind.INCOME else AddKind.MENU
            "asset" -> add = if (Edition.money) AddKind.MONEY_MENU else AddKind.ASSET
            "sub" -> add = if (Edition.money) AddKind.SUB else AddKind.MENU
        }
        if (r.view == "today") modal = ShellModal.Today
    }

    /** All of the data, hidden tasks and habits too: for finding a thing by its id and for saving. What is shown or said comes from [seen]. */
    val state: State get() = store.state.value

    /** The data without what the person hid. */
    val seen: State get() = store.seen.value

    /** The person's name: the one they typed in Settings, else the one of their Google account; empty when there is none. */
    val myName: String get() = (state.settings.myName ?: user.name).trim()

    /** Changes the data; saved on this phone at once and in Google Drive shortly after. */
    fun update(fn: (State) -> State) = store.update { was -> Uses.woken(was, fn(was)) }

    /** The person opened a page that stood under "Not used yet": it goes back to its place. */
    fun bringBack(u: Use) {
        if (Uses.used(state.settings, u)) return
        update { it.copy(settings = Uses.set(it.settings, u, true)) }
        toast("Back in ${if (u.inMoney) "More" else if (IS_COMPUTER) "the menu" else "More"}: ${u.label}") { update { it.copy(settings = Uses.set(it.settings, u, false)) } }
    }

    /** Deletes those of [files] that nothing uses any more. Call it once the change that let go of them is saved, never from an open form. */
    fun dropFiles(files: List<com.lifora.app.model.Attachment>?) {
        val used = com.lifora.app.data.DriveFiles.ids(state)
        for (a in files.orEmpty()) if (a.id !in used) session.files.remove(a.id)
    }

    private val openTab: Tab? get() = Tab.of(nav?.currentDestination?.route)

    /** Goes to a tab, optionally to a section or item in it (`focus`, as in the web app's go(tab, focus)). Home clears the trail. The tab that is open stays as it is and only gets the new [focus]. */
    fun go(tab: Tab, focus: String? = null) {
        // a link, a notification or a widget may still name one of them: a bill that comes once is a task
        if (Edition.money && tab in Tab.LIFE) return go(Tab.MONEY, focus ?: "overview")
        // the same the other way round: what was about money, such as an old reminder, opens Home
        if (!Edition.money && tab == Tab.MONEY) return go(Tab.HOME)
        if (nav == null) return leave(tab, focus)
        Place.entries.find { it.tab == tab && it.focus == focus }?.use?.let(::bringBack)
        // never navigate to the tab that is open: NavHost then draws the page anew from nothing, which looks like it disappears and comes back
        if (openTab == tab) { nav.currentBackStackEntry?.savedStateHandle?.let { it["go"] = FocusSent.next(it["go"], focus) }; return }
        val route = if (focus != null) "${tab.route}?focus=${java.net.URLEncoder.encode(focus, "UTF-8").replace("+", "%20")}" else tab.route
        nav.navigate(route) {
            if (tab == Tab.START) popUpTo(nav.graph.findStartDestination().id) { inclusive = true }
        }
    }

    /** The place on screen, null when it is not at its start (a page of Settings, one asset). Kept by the screens behind More through [Showing]. */
    internal var showing by mutableStateOf<Place?>(null)

    /** The tab on screen, told by the shell. */
    var tab by mutableStateOf(Tab.START)

    /** The page of Money on screen, told by MoneyScreen: the app Money has them in its bar. */
    var moneyView by mutableStateOf("overview")

    /** The focus timer is in use and the person is not on its page: the small bar shows it ([FocusFloat], on a computer a window of its own). */
    val focusAway: Boolean get() = focus.active && !(tab == Tab.TRACK && showing == Place.FOCUS)

    /** Opens a place picked under More, always from its start: a page of the same tab that is open now is left first. Nothing happens when it is on screen already. */
    fun open(place: Place) {
        if (openTab == place.tab && showing == place) return
        if (nav?.previousBackStackEntry != null && openTab == place.tab) nav.popBackStack()
        go(place.tab, place.focus)
    }

    fun back() { nav?.popBackStack() }

    /**
     * Waits until the screens exist. The NavHost is drawn inside the Scaffold, after the shell's own effects have started,
     * so a link handled at start (app opened from a notification or shortcut) must wait for it before [go]. While Lifora is locked it waits until it is opened.
     */
    suspend fun awaitScreens() { AppLock.awaitOpen(); nav?.currentBackStackEntryFlow?.first() }

    /** Week notes being written, by the Monday of their week: kept when the person looks at another week or page before Save. */
    val noteDrafts = androidx.compose.runtime.mutableStateMapOf<String, String>()

    /** Tasks ticked a moment ago: their rows show the tick and leave (ListRow leaving) before the data changes. */
    val finishing = androidx.compose.runtime.mutableStateMapOf<String, Unit>()

    /** Shows [id] as done for a moment, then runs [save]. A second tap while it leaves does nothing. */
    fun finish(id: String, save: () -> Unit) {
        if (id in finishing) return
        finishing[id] = Unit
        scope.launch { try { kotlinx.coroutines.delay(LEAVE_MS) } finally { save(); finishing.remove(id) } }
    }

    /** A short message at the bottom; with [undo] it offers an Undo button for 6 seconds. Outside the app it is Android's own, which stays when the box has closed. */
    fun toast(msg: String, undo: (() -> Unit)? = null) = toast(msg, undo) {}

    /**
     * Deletes something: [change] takes it out of the data, [msg] says so and offers Undo, which puts back exactly what was taken out and keeps what was changed
     * meanwhile. Its [files] go once Undo is no longer offered. Every delete uses this.
     */
    fun delete(msg: String, files: List<com.lifora.app.model.Attachment>? = null, change: (State) -> State) {
        val before = state
        update(change)
        val after = state
        toast(msg, { update { StateMerge.back(before, after, it) } }) { dropFiles(files) }
    }

    /** [gone] runs once the message has left without Undo being pressed. */
    private fun toast(msg: String, undo: (() -> Unit)?, gone: () -> Unit) {
        if (!inApp) { systemToast(context, msg); gone(); return }
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(msg, actionLabel = if (undo != null) "Undo" else null, duration = if (undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) undo?.invoke() else gone()
        }
    }

    var asking by mutableStateOf<Ask?>(null)
        private set

    /** Asks in the app's own dialog; true when the person picks [Ask.ok]. */
    suspend fun ask(q: Ask): Boolean { asking = q; return try { q.answer.await() } finally { if (asking === q) asking = null } }
    suspend fun ask(title: String, body: String? = null, ok: String = "OK", cancel: String = "Cancel", danger: Boolean = false) = ask(Ask(title, body, ok, cancel, danger))

    var add by mutableStateOf<AddKind?>(null)

    /** A ready draft for the form [add] opens (a Task, ManualExpense, IncomeSource or ReceivedMoney); AddHost uses and clears it. */
    var addPrefill by mutableStateOf<Any?>(null)
    var modal by mutableStateOf<ShellModal?>(null)

    fun signOut() = scope.launch {
        if (!ask("Sign out?", "$APP is removed from this $DEVICE. Everything stays in the Google Drive of ${user.email}; sign in again to get it back.", ok = "Sign out")) return@launch
        if (session.signOut()) AppLock.clear(prefs) else {
            val ok = ask("Sign out and lose unsaved changes?", com.lifora.app.domain.Offline.lostChangesBody(store.pending.value), ok = "Sign out anyway", cancel = "Stay signed in", danger = true)
            if (ok) { session.signOut(force = true); AppLock.clear(prefs) }
        }
    }
}

/** What [AppController.go] asked the open tab to show. Each one has its own number, so asking for the same item again is a new one. */
data class FocusSent(val no: Int, val focus: String?) {
    companion object {
        /** Kept as text ("3|goals") because it is saved with the page. */
        fun next(last: String?, focus: String?) = "${(last?.substringBefore('|')?.toIntOrNull() ?: 0) + 1}|${focus.orEmpty()}"
        /** [route]: the focus the page was opened with, used until [sent] says something newer. */
        fun of(sent: String?, route: String?) = if (sent == null) FocusSent(0, route) else FocusSent(sent.substringBefore('|').toIntOrNull() ?: 0, sent.substringAfter('|').ifEmpty { null })
    }
}

/** The number of the [FocusSent] the screen is showing; [OnFocus] reads it. */
val LocalFocusNo = androidx.compose.runtime.compositionLocalOf { 0 }

/** Runs [handle] once for every time the screen is asked to show [focus], and not again when the screen comes back (Back, a rotated phone). */
@Composable
fun OnFocus(focus: String?, handle: suspend (String) -> Unit) {
    val no = LocalFocusNo.current
    var handled by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(-1) }
    androidx.compose.runtime.LaunchedEffect(focus, no) { if (focus != null && handled != no) { handled = no; handle(focus) } }
}

val LocalApp = staticCompositionLocalOf<AppController> { error("No AppController") }

/** A screen behind More says which [Place] it shows, so picking that place again changes nothing. */
@Composable
fun Showing(place: Place?) {
    val app = LocalApp.current
    androidx.compose.runtime.LaunchedEffect(place) { app.showing = place }
}

/** True on the pages behind the lock (ui/tasks/HiddenPage.kt), where hidden tasks and habits are shown as well. */
val LocalShowHidden = staticCompositionLocalOf { false }

/** The current data, refreshed on every change, without what the person hid (except on the page made for it). */
@Composable
fun appState(): State {
    val app = LocalApp.current
    val s by (if (LocalShowHidden.current) app.store.all else app.store.seen).collectAsState()
    return s
}
