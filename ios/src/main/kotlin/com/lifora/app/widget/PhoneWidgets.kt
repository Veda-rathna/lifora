package com.lifora.app.widget

import com.lifora.app.data.Session
import com.lifora.app.domain.Dates
import com.lifora.app.model.State
import com.lifora.app.platform.PlatformContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalTime

/*
 * What the home screen widgets say. They are Swift and run apart from the app, so the app writes it all down for them in one file (ios/xcode/Widgets/Snapshot.swift reads
 * it): today and the days after it, so a widget is right in the morning too when Lifora was not opened. The words come from [WidgetData], as on Android.
 */

/** One row. [kind]: "head", "line", "event" or "habit". */
@Serializable
data class SnapRow(
    val kind: String, val title: String, val meta: String? = null, val amount: String? = null, val bad: Boolean = false, val income: Boolean = false,
    val done: Boolean = false, val color: String? = null, val icon: String? = null, val count: String? = null, val week: List<Boolean>? = null, val link: String? = null,
)
@Serializable
data class SnapList(val title: String, val sub: String, val empty: String, val rows: List<SnapRow>)
@Serializable
data class SnapMoney(val spent: String, val income: String, val left: String, val over: Boolean, val budgetPct: Int?, val budgetText: String?)
@Serializable
data class SnapCell(val day: Int, val here: Boolean, val today: Boolean, val dots: List<String>, val link: String)
@Serializable
data class SnapMonth(val name: String, val year: String, val weeks: List<List<SnapCell>>)
@Serializable
data class SnapDay(
    val date: String, val done: Int, val total: Int, val next: String?, val nextAt: String?, val habitsDone: Int, val habitsTotal: Int,
    val today: SnapList, val habits: SnapList, val coming: SnapList, val bills: SnapList, val money: SnapMoney, val month: SnapMonth,
)
@Serializable
data class Snapshot(val days: List<SnapDay>)

object PhoneWidgets {
    private const val DAYS = 7
    private const val ROWS = 12
    private const val DEBOUNCE_MS = 1500L
    private val json = Json { encodeDefaults = false }

    private fun row(r: WRow): SnapRow = when (r) {
        is WRow.Head -> SnapRow("head", r.text)
        is WRow.Event -> SnapRow("event", r.title, meta = r.time, color = r.color, link = r.link)
        is WRow.Bar -> SnapRow("line", r.title, meta = r.meta, amount = r.right, bad = r.bad, color = r.color, link = r.link)
        is WRow.Line -> {
            val tick = r.lead as? Lead.Tick
            SnapRow(
                if (r.week != null) "habit" else "line", r.title, r.meta, r.amount, r.bad, r.income, tick?.done == true, tick?.color,
                (r.lead as? Lead.Icon)?.kind, tick?.count, r.week, r.link,
            )
        }
    }
    private fun list(m: ListModel) = SnapList(m.title, m.sub, m.empty, m.rows.take(ROWS).map(::row))

    /** What the widgets say on [ref]. [nowMin]: minutes since midnight, 0 for a day to come. */
    fun day(st: State, ref: String, nowMin: Int): SnapDay {
        val d = WidgetData.day(st, nowMin, ref); val h = WidgetData.habitDay(st, ref); val m = WidgetData.money(st, ref); val c = WidgetData.month(st, ref)
        return SnapDay(
            ref, d.done, d.total, d.next, d.nextAt, h.done, h.total,
            list(WidgetData.today(st, ref = ref)), list(WidgetData.habits(st, ref)), list(WidgetData.comingUp(st, nowMin, ref)), list(WidgetData.bills(st, ref = ref)),
            SnapMoney(m.spent, m.income, m.left, m.over, m.budgetPct, m.budgetText),
            SnapMonth(c.month, c.year, c.weeks.map { w -> w.map { SnapCell(it.day, it.inMonth, it.today, it.dots, WidgetData.link("calendar", it.date)) } }),
        )
    }

    fun text(st: State?, ref: String = Dates.today(), nowMin: Int = LocalTime.now().let { it.hour * 60 + it.minute }): String =
        json.encodeToString(Snapshot.serializer(), Snapshot(if (st == null) emptyList() else List(DAYS) { n -> day(st, Dates.addDays(ref, n), if (n == 0) nowMin else 0) }))

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun start(ctx: PlatformContext, s: Session) {
        val folder = ctx.swift?.widgetsFolder() ?: return
        var last = ""
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            s.auth.flatMapLatest { a -> if (a is Session.Auth.SignedIn) a.store.state.debounce(DEBOUNCE_MS) else flowOf(null) }.collect { st ->
                val t = withContext(Dispatchers.Default) { runCatching { text(st) }.getOrNull() } ?: return@collect
                if (t == last) return@collect
                if (withContext(Dispatchers.IO) { runCatching { val tmp = File(folder, "widgets.tmp"); tmp.writeText(t); tmp.renameTo(File(folder, "widgets.json")) }.getOrDefault(false) }) { last = t; ctx.swift.reloadWidgets() }
            }
        }
    }
}
