package com.lifora.app.widget

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.lifora.app.R
import com.lifora.app.data.Session
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Focus
import com.lifora.app.model.State
import com.lifora.app.notify.RefreshWorker
import com.lifora.app.session
import com.lifora.app.ui.home.minuteNow
import com.lifora.app.ui.shell.FocusStore
import com.lifora.app.ui.shell.UiPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Where Settings lists a widget. */
enum class WidgetGroup(val label: String) { DAY("Your day"), PLAN("Tasks and plans"), TRACK("Habits, goals and focus"), MONEY("Money"), THINGS("Things you own") }

/**
 * The home screen widgets, in the order Settings lists them. [cells] is the size each is placed in; every one can be made
 * wider or narrower. [opts] are its own settings, [days] and [shows] the choices for two of them.
 */
enum class WidgetKind(
    val provider: Class<out AppWidgetProvider>, val group: WidgetGroup, val label: String, val about: String, val cells: String, @DrawableRes val preview: Int,
    val opts: List<Opt> = emptyList(), val days: List<Int> = emptyList(), val usualDays: Int = 0, val shows: List<Pair<String, String>> = emptyList(),
    val usualButtons: List<String> = emptyList(), val maxButtons: Int = 0,
) {
    OVERVIEW(OverviewWidget::class.java, WidgetGroup.DAY, "Overview", "Your day, habits, money and next bill in one row", "5 x 2", R.drawable.w_preview_overview, listOf(Opt.TILES, Opt.HIDE_MONEY)),
    TODAY(TodayWidget::class.java, WidgetGroup.DAY, "Today", "Tick off what is due, or show another task list", "4 x 3", R.drawable.w_preview_today, listOf(Opt.TASKS, Opt.HIDE_MONEY)),
    BOARD(BoardWidget::class.java, WidgetGroup.DAY, "Tasks and habits", "Two lists side by side", "5 x 3", R.drawable.w_preview_board, listOf(Opt.TASKS, Opt.SIDE, Opt.HIDE_MONEY)),
    QUICK(QuickWidget::class.java, WidgetGroup.DAY, "Quick add", "Type or say it, or add an expense or task", "4 x 1", R.drawable.w_preview_quick, listOf(Opt.BUTTONS), usualButtons = listOf("voice", "expense", "task"), maxButtons = 3),
    SHORTCUTS(ShortcutsWidget::class.java, WidgetGroup.DAY, "Shortcuts", "Buttons you choose yourself", "5 x 1", R.drawable.w_preview_shortcuts, listOf(Opt.BUTTONS), usualButtons = listOf("add", "voice", "task", "expense", "calendar"), maxButtons = 7),
    DAY(DayWidget::class.java, WidgetGroup.DAY, "My day", "How much is done and what is next", "2 x 2", R.drawable.w_preview_day, listOf(Opt.SHOW), shows = listOf("all" to "Tasks and plans", "habits" to "Habits")),
    AGENDA(AgendaWidget::class.java, WidgetGroup.PLAN, "Coming up", "What is ahead, day by day", "4 x 3", R.drawable.w_preview_agenda, listOf(Opt.DAYS, Opt.CAL_HABITS), listOf(3, 7, 14, 30), 14),
    DAYS(DaysWidget::class.java, WidgetGroup.PLAN, "This week", "Seven days with your plans under them", "5 x 3", R.drawable.w_preview_days, listOf(Opt.START, Opt.CAL_HABITS)),
    PLANNER(PlannerWidget::class.java, WidgetGroup.PLAN, "Calendar and plans", "The month on the left, what is coming on the right", "5 x 3", R.drawable.w_preview_planner, listOf(Opt.DAYS, Opt.CAL_HABITS), listOf(3, 7, 14, 30), 14),
    MONTH(MonthWidget::class.java, WidgetGroup.PLAN, "Calendar", "This month at a glance", "4 x 4", R.drawable.w_preview_month, listOf(Opt.CAL_HABITS)),
    HABITS(HabitsWidget::class.java, WidgetGroup.TRACK, "Habits", "Check in, with the last 7 days", "4 x 3", R.drawable.w_preview_habits, listOf(Opt.WEEK_DOTS, Opt.HIDE_DONE)),
    HEAT(HeatWidget::class.java, WidgetGroup.TRACK, "Habit map", "Your check-ins, week by week", "5 x 2", R.drawable.w_preview_heat, listOf(Opt.HABIT)),
    GOALS(GoalsWidget::class.java, WidgetGroup.TRACK, "Goals", "How far each goal has come", "4 x 2", R.drawable.w_preview_goals, listOf(Opt.SHOW, Opt.HIDE_MONEY), shows = listOf("all" to "All", "goals" to "Goals", "savings" to "Savings")),
    FOCUSBAR(FocusBarWidget::class.java, WidgetGroup.TRACK, "Focus bar", "The focus timer in one line", "5 x 1", R.drawable.w_preview_focusbar),
    FOCUS(FocusWidget::class.java, WidgetGroup.TRACK, "Focus", "Start or pause the timer", "2 x 2", R.drawable.w_preview_focus),
    MONEY(MoneyWidget::class.java, WidgetGroup.MONEY, "Money", "Spent, income and budget", "4 x 2", R.drawable.w_preview_money, listOf(Opt.PERIOD, Opt.HIDE_MONEY)),
    SPENDING(SpendingWidget::class.java, WidgetGroup.MONEY, "Spending", "Where your money went", "5 x 2", R.drawable.w_preview_spending, listOf(Opt.CHART, Opt.HIDE_MONEY)),
    BUDGETS(BudgetsWidget::class.java, WidgetGroup.MONEY, "Budgets", "How much of each budget is left", "4 x 2", R.drawable.w_preview_budgets, listOf(Opt.HIDE_MONEY)),
    BILLS(BillsWidget::class.java, WidgetGroup.MONEY, "Bills", "Bills and renewals ahead", "4 x 3", R.drawable.w_preview_bills, listOf(Opt.DAYS, Opt.HIDE_MONEY), listOf(7, 30, 90), 30),
    OWED(OwedWidget::class.java, WidgetGroup.MONEY, "Owed", "Who owes you and whom you owe", "4 x 2", R.drawable.w_preview_owed, listOf(Opt.SHOW, Opt.HIDE_MONEY), shows = listOf("all" to "Both", "me" to "Owed to you", "them" to "You owe")),
    NETWORTH(NetWorthWidget::class.java, WidgetGroup.MONEY, "Net worth", "What you own less what you owe, over time", "4 x 2", R.drawable.w_preview_networth, listOf(Opt.MONTHS, Opt.HIDE_MONEY)),
    RENEWALS(RenewalsWidget::class.java, WidgetGroup.THINGS, "Renewals and upkeep", "What runs out or needs a service", "4 x 2", R.drawable.w_preview_renewals, listOf(Opt.SHOW, Opt.DAYS, Opt.HIDE_MONEY), listOf(30, 90, 365), 90, listOf("all" to "All", "renewals" to "Renewals", "upkeep" to "Upkeep"));

    companion object { fun of(provider: String?): WidgetKind? = entries.find { it.provider.name == provider } }
}

/** What the widgets are drawn from: the data of the signed-in person and the focus timer. */
data class WidgetInput(val state: State, val timer: Focus.Timer)

/**
 * Keeps the widgets in step with the data: a moment after every change, at midnight, when something timed ends, and once an
 * hour with the server's copy while any widget is placed. Without widgets it does nothing.
 */
object Widgets {
    private const val TAG = "LiforaWidgets"
    private const val HOURLY = "lifora.widgets.refresh"
    private const val SAVE = "lifora.widgets.save"
    private const val DEBOUNCE_MS = 400L

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val drawing = Mutex()
    private var started = false

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    @Synchronized
    fun start(app: Application, session: Session) {
        if (started) return
        started = true
        scope.launch {
            session.auth.flatMapLatest { a -> if (a is Session.Auth.SignedIn) a.store.state.debounce(DEBOUNCE_MS) else flowOf(null) }.collect { refresh(app) }
        }
    }

    fun ids(ctx: Context, kind: WidgetKind): IntArray =
        runCatching { AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, kind.provider)) }.getOrNull() ?: IntArray(0)

    fun any(ctx: Context) = WidgetKind.entries.any { ids(ctx, it).isNotEmpty() }

    fun refreshSoon(ctx: Context) { val app = ctx.applicationContext; scope.launch { refresh(app) } }

    /** Null when nobody is signed in or their data has not arrived on this phone yet. */
    fun input(ctx: Context): WidgetInput? {
        val a = ctx.session.auth.value as? Session.Auth.SignedIn ?: return null
        if (!a.store.ready.value) return null
        val st = a.store.state.value
        return WidgetInput(st, FocusStore.load(UiPrefs(ctx), a.user.id, st.settings))
    }

    /** Draws every placed widget from the data as it is now. */
    suspend fun refresh(ctx: Context) = drawing.withLock {
        val app = ctx.applicationContext
        val placed = WidgetKind.entries.associateWith { ids(app, it) }.filterValues { it.isNotEmpty() }
        if (placed.isEmpty()) return@withLock
        val mgr = AppWidgetManager.getInstance(app)
        val input = input(app)
        for ((kind, ids) in placed) for (id in ids) {
            try { WidgetViews.update(app, mgr, kind, id, input, WidgetOptionStore.load(app, id)) } catch (e: Exception) { Log.w(TAG, "could not draw $kind", e) }
        }
        runCatching { setAlarm(app, input?.state) }
    }

    /** The next moment the widgets would say something else without the data changing: a new day, or something timed today being over. */
    private fun setAlarm(ctx: Context, st: State?) {
        val zone = ZoneId.systemDefault()
        val day = LocalDate.now(zone)
        val midnight = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = st?.let { WidgetData.nextEnd(it, minuteNow()) }?.let { day.atStartOfDay(zone).plusMinutes(it.toLong()).toInstant().toEpochMilli() }
        val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, WidgetReceiver::class.java).setAction(WidgetReceiver.REFRESH), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // RTC, not RTC_WAKEUP: nobody looks at a widget while the phone sleeps, so it waits until the screen comes on
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).set(AlarmManager.RTC, minOf(midnight, end ?: midnight) + 2_000, pi)
    }

    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Fresh data from the server once an hour while a widget is placed (changes made on the web or another phone). */
    fun keepFresh(ctx: Context) {
        runCatching {
            val wm = WorkManager.getInstance(ctx)
            if (any(ctx)) wm.enqueueUniquePeriodicWork(HOURLY, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<RefreshWorker>(1, TimeUnit.HOURS).setConstraints(online).build())
            else wm.cancelUniqueWork(HOURLY)
        }
    }

    /** A tick made offline is kept on the phone and sent when the connection is back, without opening the app. */
    internal fun saveWhenOnline(ctx: Context) {
        runCatching { WorkManager.getInstance(ctx).enqueueUniqueWork(SAVE, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(online).build()) }
    }
}

/** One class per widget: Android tells them apart by it. */
abstract class LiforaWidget : AppWidgetProvider() {
    private fun redraw(ctx: Context) {
        val app = ctx.applicationContext
        val r = goAsync()
        Widgets.scope.launch { try { withTimeoutOrNull(8_000) { Widgets.refresh(app) } } finally { r?.finish() } }
    }

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) { Widgets.keepFresh(ctx); redraw(ctx) }
    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle?) = redraw(ctx)
    override fun onDeleted(ctx: Context, ids: IntArray) = WidgetOptionStore.delete(ctx, ids)
    override fun onRestored(ctx: Context, old: IntArray, new: IntArray) = WidgetOptionStore.move(ctx, old, new)
    override fun onDisabled(ctx: Context) = Widgets.keepFresh(ctx)
}

class TodayWidget : LiforaWidget()
class QuickWidget : LiforaWidget()
class DayWidget : LiforaWidget()
class FocusWidget : LiforaWidget()
class HabitsWidget : LiforaWidget()
class MoneyWidget : LiforaWidget()
class BillsWidget : LiforaWidget()
class AgendaWidget : LiforaWidget()
class MonthWidget : LiforaWidget()
class OverviewWidget : LiforaWidget()
class BoardWidget : LiforaWidget()
class ShortcutsWidget : LiforaWidget()
class DaysWidget : LiforaWidget()
class PlannerWidget : LiforaWidget()
class HeatWidget : LiforaWidget()
class GoalsWidget : LiforaWidget()
class FocusBarWidget : LiforaWidget()
class SpendingWidget : LiforaWidget()
class BudgetsWidget : LiforaWidget()
class OwedWidget : LiforaWidget()
class NetWorthWidget : LiforaWidget()
class RenewalsWidget : LiforaWidget()

/** Taps that change something without opening the app, and the alarm that redraws the widgets. */
class WidgetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            REFRESH -> hold { Widgets.refresh(app) }
            FOCUS -> { FocusRemote.toggle(app); hold { Widgets.refresh(app) } }
            TICK -> read(intent)?.let { a -> tick(app, a) }
        }
    }

    private fun tick(app: Context, a: Act) {
        val store = (app.session.auth.value as? Session.Auth.SignedIn)?.store ?: return Widgets.refreshSoon(app)
        val undoable = WidgetTicks.tap(store, a)
        hold {
            Widgets.refresh(app)
            Widgets.scope.launch {
                val saved = withTimeoutOrNull(7_000) { withContext(Dispatchers.Main) { store.flush() } }
                if (saved != true) Widgets.saveWhenOnline(app)
            }
            if (undoable) {
                delay(WidgetTicks.UNDO_MS)
                WidgetTicks.forget(a.key)
                Widgets.refresh(app)
            }
        }
    }

    /** Keeps the process alive while [work] runs (Android allows a tapped broadcast about 10 seconds). */
    private fun hold(work: suspend () -> Unit) {
        val r = goAsync()
        Widgets.scope.launch { try { withTimeoutOrNull(9_000) { work() } } finally { r?.finish() } }
    }

    companion object {
        const val REFRESH = "com.lifora.app.widget.REFRESH"
        const val TICK = "com.lifora.app.widget.TICK"
        const val FOCUS = "com.lifora.app.widget.FOCUS"

        fun Intent.putAct(a: Act): Intent = putExtra("kind", a.kind).putExtra("id", a.id).putExtra("was", a.was).putExtra("undo", a.undo)

        fun read(i: Intent): Act? {
            val kind = i.getStringExtra("kind") ?: return null
            val id = i.getStringExtra("id") ?: return null
            return Act(kind, id, i.getStringExtra("was").orEmpty(), i.getBooleanExtra("undo", false))
        }
    }
}
