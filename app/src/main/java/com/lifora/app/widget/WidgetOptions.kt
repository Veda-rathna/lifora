package com.lifora.app.widget

import android.content.Context
import androidx.annotation.DrawableRes
import com.lifora.app.R
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** A setting a widget can have; [WidgetKind.opts] says which ones it has. Look and text size are for every widget. */
enum class Opt { TASKS, SIDE, DAYS, SHOW, PERIOD, CHART, START, HABIT, MONTHS, WEEK_DOTS, HIDE_DONE, CAL_HABITS, HIDE_MONEY, TILES, BUTTONS }

/** The options of one placed widget. What is saved is only ever read with these defaults, so a new field needs no migration. */
@Serializable
data class WidgetOptions(
    val look: String = GLASS,
    val text: String = NORMAL,
    /** which tasks a task list holds: a value of [TASK_LISTS] or "area:<id>" */
    val tasks: String = "today",
    /** the second list of [WidgetKind.BOARD] */
    val side: String = "habits",
    val days: Int? = null,
    val show: String = "all",
    val period: String = "month",
    val chart: String = "category",
    val start: String = "week",
    /** null: all habits together */
    val habit: String? = null,
    val months: Int = 12,
    val weekDots: Boolean = true,
    val hideDone: Boolean = false,
    val calHabits: Boolean = true,
    val hideMoney: Boolean = false,
    val tiles: List<String> = listOf("today", "habits", "next", "money", "bill"),
    val buttons: List<String>? = null,
) {
    val scale: Float get() = when (text) { SMALL -> .9f; LARGE -> 1.18f; else -> 1f }

    fun daysFor(kind: WidgetKind): Int = days?.takeIf { it in kind.days } ?: kind.usualDays

    /** The buttons in the order they are offered, so the bar stays the same whatever order they were chosen in. */
    fun buttonsFor(kind: WidgetKind): List<Shortcut> = (buttons ?: kind.usualButtons).let { on -> Shortcut.entries.filter { it.key in on } }.take(kind.maxButtons)

    companion object {
        const val GLASS = "glass"; const val SOLID = "solid"; const val CLEAR = "clear"
        const val SMALL = "small"; const val NORMAL = "normal"; const val LARGE = "large"

        val LOOKS = listOf(GLASS to "Glass", SOLID to "Solid", CLEAR to "See-through")
        val SIZES = listOf(SMALL to "Small", NORMAL to "Normal", LARGE to "Large")
        val TASK_LISTS = listOf("today" to "Today", "week" to "Next 7 days", "overdue" to "Overdue", "all" to "All tasks", "inbox" to "Inbox", "waiting" to "Waiting")
        val SIDES = listOf("habits" to "Habits", "agenda" to "Coming up", "bills" to "Bills")
        val PERIODS = listOf("week" to "Week", "month" to "Month", "year" to "Year")
        val CHARTS = listOf("category" to "Categories", "day" to "Days", "month" to "Months")
        val STARTS = listOf("week" to "Monday to Sunday", "today" to "From today")
        val TILES = listOf(
            "today" to "Done today", "habits" to "Habits", "next" to "Next plan", "money" to "Money left", "bill" to "Next bill",
            "spent" to "Spent", "overdue" to "Overdue", "inbox" to "Inbox", "focus" to "Focus time", "networth" to "Net worth",
        )
    }
}

/** What a button of the shortcut bar opens, in the form of a link the app understands. */
enum class Shortcut(val key: String, val label: String, val link: String, @DrawableRes val icon: Int) {
    ADD("add", "Add", "action=quick", R.drawable.w_ic_add),
    VOICE("voice", "Say it", "action=quick&voice=1", R.drawable.w_ic_mic),
    EXPENSE("expense", "Expense", "action=expense", R.drawable.w_ic_receipt),
    TASK("task", "Task", "action=task", R.drawable.w_ic_task),
    INCOME("income", "Income", "action=income", R.drawable.w_ic_payments),
    BILL("bill", "Bill", "action=sub", R.drawable.w_ic_repeat),
    ASSET("asset", "Asset", "action=asset", R.drawable.w_ic_asset),
    TODAY("today", "Today", "tab=home", R.drawable.w_ic_today),
    CALENDAR("calendar", "Calendar", "tab=calendar", R.drawable.w_ic_calendar),
    INBOX("inbox", "Inbox", "tab=tasks&focus=inbox", R.drawable.w_ic_inbox),
    HABITS("habits", "Habits", "tab=track", R.drawable.w_ic_habits),
    GOALS("goals", "Goals", "tab=track&focus=goals", R.drawable.w_ic_flag),
    FOCUS("focus", "Focus", "tab=track&focus=timer", R.drawable.w_ic_timer),
    MONEY("money", "Money", "tab=money", R.drawable.w_ic_wallet),
}

/** Keeps the options of each placed widget on this phone, by the number Android gave the widget. */
object WidgetOptionStore {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("lifora.widgets", Context.MODE_PRIVATE)

    fun load(ctx: Context, id: Int): WidgetOptions =
        prefs(ctx).getString("$id", null)?.let { s -> runCatching { json.decodeFromString<WidgetOptions>(s) }.getOrNull() } ?: WidgetOptions()

    fun save(ctx: Context, id: Int, o: WidgetOptions) = prefs(ctx).edit().putString("$id", json.encodeToString(o)).apply()

    fun delete(ctx: Context, ids: IntArray) = prefs(ctx).edit().apply { ids.forEach { remove("$it") } }.apply()

    /** After the phone was restored from a backup the widgets have new numbers. */
    fun move(ctx: Context, old: IntArray, new: IntArray) {
        val was = old.map { prefs(ctx).getString("$it", null) }
        prefs(ctx).edit().apply { old.forEach { remove("$it") }; new.forEachIndexed { n, id -> was.getOrNull(n)?.let { putString("$id", it) } } }.apply()
    }
}
