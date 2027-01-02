// The Lifora data model. One State document per person lives on the phone, with a copy in their Google Drive (data/). It was
// ported from src/lib/types.ts of the web app, field by field.
//
// Rules (see docs/ARCHITECTURE.md):
//  - Field names must match the JSON exactly. Optional fields are nullable with a null default.
//  - Union types ('low' | 'medium' ...) are plain Strings with constants below, so a value added by a
//    newer web version never breaks the app.
//  - Dates are 'YYYY-MM-DD' strings, times 'HH:mm', instants ISO strings, as on the web.
//  - Fields the web app adds later survive a save: StateStore overlays our edits onto the original JSON
//    (core/JsonOverlay.kt), so unknown keys are never dropped.
@file:Suppress("PropertyName")

package com.lifora.app.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.roundToInt

/** Whole numbers from the web app can arrive as 30.5 or "30"; read them as the nearest Int instead of failing. */
object LenientIntSerializer : KSerializer<Int> {
    override val descriptor = PrimitiveSerialDescriptor("LenientInt", PrimitiveKind.INT)
    override fun serialize(encoder: Encoder, value: Int) = encoder.encodeInt(value)
    override fun deserialize(decoder: Decoder): Int {
        if (decoder is JsonDecoder) {
            val e = decoder.decodeJsonElement()
            val p = e as? JsonPrimitive ?: return 0
            return p.doubleOrNull?.takeIf { it.isFinite() }?.roundToInt() ?: p.content.trim().toDoubleOrNull()?.roundToInt() ?: 0
        }
        return decoder.decodeInt()
    }
}
typealias JInt = @Serializable(with = LenientIntSerializer::class) Int

object Priority { const val LOW = "low"; const val MEDIUM = "medium"; const val HIGH = "high"; const val URGENT = "urgent"; val ALL = listOf(LOW, MEDIUM, HIGH, URGENT) }
object TimeUnit { const val DAY = "day"; const val WEEK = "week"; const val MONTH = "month"; const val YEAR = "year"; val ALL = listOf(DAY, WEEK, MONTH, YEAR) }
object TaskStatus { const val ACTIVE = "active"; const val DONE = "done"; const val ARCHIVED = "archived" }
object Anchor { const val SCHEDULE = "schedule"; const val COMPLETION = "completion" }
object RepeatKind { const val NONE = "none"; const val DAILY = "daily"; const val WEEKLY = "weekly"; const val WEEKDAYS = "weekdays"; const val WEEKENDS = "weekends" }
object MeterUnit { val ALL = listOf("km", "mi", "hours", "litres", "cycles") }
object AssetType { val ALL = listOf("vehicle", "appliance", "electronics", "property", "machine", "other") }
object SubStatus { const val TRIAL = "trial"; const val ACTIVE = "active"; const val PAUSED = "paused"; const val CANCELLED = "cancelled" }
object SubKind { const val EXPENSE = "expense" }
object IncomeType { val ALL = listOf("salary", "business", "freelance", "rent", "interest", "other") }
object ReceivedKind { val ALL = listOf("onetime", "gift", "refund", "cashback", "reimbursed") }
object BudgetPeriod { val ALL = listOf("week", "month", "quarter", "year", "custom") }
object ItemKind { val ALL = listOf("task", "maintenance", "subscription", "warranty", "income", "budget", "renewal", "goal", "account", "backup") }
object PersonEntryKind { const val LENT = "lent"; const val REPAID = "repaid"; const val BORROWED = "borrowed"; const val PAID = "paid" }
object TradeMarket { val ALL = listOf("stocks", "fno", "crypto", "forex", "commodity", "mf", "other") }
object RenewalKind { val ALL = listOf("insurance", "health", "warranty", "licence", "rc", "puc", "passport", "amc", "fastag", "rental", "document", "other") }
object AccountKind { val ALL = listOf("bank", "cash", "fd", "ppf", "gold", "loan", "card", "other") }

/**
 * What was really paid or received when that was not in the main currency: [amount] of [code]. The amount beside it in the entry is what that was worth in the main currency; every
 * total uses that one. [value] is that same figure and [into] the main currency, as they were when this was written: an older Lifora changes the amount without knowing
 * about this, and then the two differ and this no longer counts. Ask [holds]. Rules: domain/Foreigns.kt.
 */
@Serializable data class Foreign(
    val code: String, val amount: Double, val value: Double, val into: String,
    /** worked out without the rate of its day (no internet, or a payment that came by itself); corrected once there is one */
    val about: Boolean? = null,
    /** the person typed what their bank really took: no rate changes it */
    val own: Boolean? = null,
) {
    fun holds(amount: Double?): Boolean = value == amount
}
/** What one of [id] is worth in the currency [into], [on] a day. Only for the currencies in use, so that every page and widget can add accounts up without the internet. */
@Serializable data class Rate(val id: String, val into: String, val rate: Double, val on: String)

@Serializable data class Category(val id: String, val name: String, val color: String)

@Serializable data class Recurrence(
    val every: JInt = 1,
    val unit: String = TimeUnit.DAY,
    /** 'schedule': next = previous due + interval. 'completion': next = done date + interval. */
    val anchor: String = Anchor.SCHEDULE,
    val anchorDay: JInt? = null,
    /** only on these weekdays (0 = Sunday … 6 = Saturday); used with every=1, unit='day' */
    val weekdays: List<JInt>? = null,
)

@Serializable data class Completion(
    val id: String,
    val dueDate: String,
    val doneDate: String,
    val cost: Double? = null,
    val notes: String? = null,
    val skipped: Boolean? = null,
    val missed: JInt? = null,
    val actualMin: JInt? = null,
    val estimateMin: JInt? = null,
    val accountId: String? = null,
    /** in another currency, see [Foreign] */
    val foreign: Foreign? = null,
)

@Serializable data class TaskStep(val id: String, val title: String, val done: Boolean = false)
@Serializable data class Waiting(val who: String, val since: String, val followUp: String? = null)
/** how: 'snooze' | 'edit' | 'drag' | 'tomorrow' | 'review' */
@Serializable data class Push(val from: String? = null, val to: String, val at: String, val how: String? = null)

@Serializable data class LifeArea(val id: String, val name: String, val color: String, val hidden: Boolean? = null, val createdAt: String? = null)

@Serializable data class TaskTemplate(
    val id: String,
    val name: String,
    val title: String,
    val steps: List<String> = emptyList(),
    val notes: String? = null,
    val areaId: String? = null,
    val categoryId: String? = null,
    val tags: List<String>? = null,
    val durationMin: JInt? = null,
    val priority: String = Priority.MEDIUM,
    val createdAt: String = "",
    val starter: Boolean? = null,
)

/** One task a day of a type brings along. */
@Serializable data class DayTask(val id: String, val title: String, val time: String? = null, val durationMin: JInt? = null)

/** A kind of day, such as "College day" (domain/DayTypes.kt). Times are 'HH:mm'. */
@Serializable data class DayType(
    val id: String,
    val name: String,
    val color: String = "#8fbcff",
    /** the hours that are taken, so nothing is planned there */
    val busyFrom: String? = null,
    val busyTo: String? = null,
    /** the hours to plan tasks in; null = the usual ones */
    val planFrom: String? = null,
    val planTo: String? = null,
    /** no tasks are planned at all */
    val noPlan: Boolean? = null,
    val tasks: List<DayTask> = emptyList(),
    /** ids of repeating tasks that do not come on such a day, each with a 1: number maps merge key by key */
    val leaveOut: Map<String, JInt>? = null,
    val createdAt: String = "",
)

/** The date [id] is a day of the type [type]. [made] are the tasks it brought, [left] the repeating ones it took out of that date. */
@Serializable data class DayMark(val id: String, val type: String, val made: Map<String, JInt>? = null, val left: Map<String, JInt>? = null)

@Serializable data class Task(
    val id: String,
    val title: String,
    val notes: String? = null,
    val categoryId: String? = null,
    val priority: String = Priority.MEDIUM,
    val status: String = TaskStatus.ACTIVE,
    val dueDate: String? = null,
    val dueTime: String? = null,
    val recurrence: Recurrence? = null,
    /** dates a repeating task leaves out, each with a 1 (domain/OneDate.kt). A number map, because those merge key by key */
    val skips: Map<String, JInt>? = null,
    val assetId: String? = null,
    /** days before the due date; 0 = on the day */
    val reminders: List<JInt> = emptyList(),
    val snoozedUntil: String? = null,
    val history: List<Completion> = emptyList(),
    val createdAt: String = "",
    val durationMin: JInt? = null,
    /** 'YYYY-MM-DD' or 'YYYY-MM-DDTHH:mm' */
    val deadline: String? = null,
    val planId: String? = null,
    val planRepeat: String? = null,
    val planOrder: JInt? = null,
    val tags: List<String>? = null,
    val goalId: String? = null,
    val attachments: List<Attachment>? = null,
    val amount: Double? = null,
    /** a bill paid from this account */
    val accountId: String? = null,
    val autopay: Boolean? = null,
    /** 'google' when it came from Google Calendar */
    val source: String? = null,
    val sample: Boolean? = null,
    val steps: List<TaskStep>? = null,
    val doneWithSteps: Boolean? = null,
    val inbox: Boolean? = null,
    val waiting: Waiting? = null,
    val pushes: List<Push>? = null,
    val blockedBy: List<String>? = null,
    val areaId: String? = null,
    val someday: Boolean? = null,
    val stuckOkUntil: String? = null,
    /** kept out of every page, reminder and widget; only the pages behind the lock show it (domain/Hidden.kt) */
    val hidden: Boolean? = null,
    /** in another currency, see [Foreign] */
    val foreign: Foreign? = null,
    /** people of Social Link this is about (domain/Together.kt) */
    val people: List<PersonRef>? = null,
)

/** Someone in Social Link, by the id they have there. [name] is the last one Lifora saw. [gone]: no longer shared, so only the name is left. */
@Serializable data class PersonRef(val id: String, val name: String, val gone: Boolean? = null)

@Serializable data class Attachment(val id: String, val name: String, val type: String, val size: Long, val addedAt: String, val pending: Boolean? = null)

@Serializable data class Plan(
    val id: String,
    val name: String,
    val startDate: String,
    val loop: Boolean = false,
    val cycleDays: JInt = 1,
    val repeatsOn: Boolean = true,
    val paused: Boolean = false,
    val createdAt: String = "",
    val areaId: String? = null,
)

@Serializable data class Reading(val id: String, val date: String, val value: Double, val reset: Boolean? = null)

@Serializable data class Asset(
    val id: String,
    val name: String,
    val type: String = "other",
    val categoryId: String? = null,
    val make: String? = null,
    val model: String? = null,
    val identifier: String? = null,
    val purchaseDate: String? = null,
    val purchasePrice: Double? = null,
    val currentValue: Double? = null,
    val valueAsOf: String? = null,
    val noDepreciation: Boolean? = null,
    val warrantyUntil: String? = null,
    val meterUnit: String? = null,
    val readings: List<Reading> = emptyList(),
    val notes: String? = null,
    val createdAt: String = "",
)

@Serializable data class ServiceRecord(val id: String, val date: String, val reading: Double? = null, val cost: Double? = null, val provider: String? = null, val notes: String? = null)

@Serializable data class Schedule(
    val id: String,
    val assetId: String,
    val title: String,
    val timeEvery: JInt? = null,
    val timeUnit: String? = null,
    val meterEvery: Double? = null,
    val baselineDate: String,
    val baselineReading: Double? = null,
    val reminderDays: JInt = 7,
    val reminderUnits: Double? = null,
    val snoozedUntil: String? = null,
    val records: List<ServiceRecord> = emptyList(),
)

@Serializable data class Payment(val id: String, val date: String, val amount: Double, val accountId: String? = null, val foreign: Foreign? = null)

@Serializable data class Subscription(
    val id: String,
    val name: String,
    val amount: Double,
    val cycleEvery: JInt = 1,
    val cycleUnit: String = TimeUnit.MONTH,
    val nextRenewal: String,
    val anchorDay: JInt? = null,
    val trialEnds: String? = null,
    val status: String = SubStatus.ACTIVE,
    val categoryId: String? = null,
    val paymentLabel: String? = null,
    val notes: String? = null,
    val reminders: List<JInt> = emptyList(),
    val snoozedUntil: String? = null,
    val cancelledAt: String? = null,
    val autopay: Boolean? = null,
    val payments: List<Payment> = emptyList(),
    val createdAt: String = "",
    /** paid from this account; each payment keeps its own */
    val accountId: String? = null,
    /** null = a subscription. 'expense' = any other expense that repeats (rent, school fees); each payment is a [ManualExpense] of its own */
    val kind: String? = null,
    /** the last day a repeating expense can fall on; null = until it is ended by hand */
    val ends: String? = null,
    /** in another currency, see [Foreign] */
    val foreign: Foreign? = null,
) {
    val isExpense: Boolean get() = kind == SubKind.EXPENSE
}

@Serializable data class IncomeSource(
    val id: String,
    val name: String,
    val type: String = "salary",
    val amount: Double,
    val every: JInt? = null,
    val unit: String? = null,
    val nextDate: String? = null,
    val anchorDay: JInt? = null,
    val active: Boolean = true,
    val receipts: List<Payment> = emptyList(),
    val notes: String? = null,
    val snoozedUntil: String? = null,
    val createdAt: String = "",
    /** comes into this account; each receipt keeps its own */
    val accountId: String? = null,
    /** in another currency, see [Foreign] */
    val foreign: Foreign? = null,
)

@Serializable data class ReceivedMoney(
    val id: String,
    val date: String,
    val amount: Double,
    val kind: String = "onetime",
    val from: String? = null,
    val note: String? = null,
    val createdAt: String = "",
    val accountId: String? = null,
    /** in another currency, see [Foreign] */
    val foreign: Foreign? = null,
)

@Serializable data class ManualExpense(val id: String, val date: String, val amount: Double, val categoryId: String? = null, val note: String? = null, val accountId: String? = null,
    /** the repeating expense (a [Subscription] of kind expense) that made this one */
    val repeatId: String? = null,
    /** in another currency, see [Foreign] */
    val foreign: Foreign? = null,
)

@Serializable data class Budget(
    val id: String,
    val name: String,
    val categoryId: String? = null,
    val amount: Double,
    val period: String = "month",
    val start: String? = null,
    val end: String? = null,
    val warnAt: Double? = null,
    val rollover: Boolean? = null,
    val createdAt: String = "",
)

@Serializable data class ItemRef(val kind: String, val id: String)

@Serializable data class AppNotification(
    val id: String,
    val key: String,
    val ref: ItemRef,
    val title: String,
    val body: String,
    val createdAt: String,
    val read: Boolean = false,
    val snoozedUntil: String? = null,
)

@Serializable data class Settings(
    val currency: String = "INR",
    /** Settings > Money and currency; null = the usual way for the currency (see domain/Money.kt). "code": INR instead of the sign. */
    val moneySign: String? = null,
    /** "before" or "after" the number */
    val moneyPlace: String? = null,
    /** a NumberStyle id */
    val moneyNumbers: String? = null,
    /** "always" or "never"; null = only when an amount has them */
    val moneyDecimals: String? = null,
    val taskReminders: List<JInt> = listOf(0),
    val subReminders: List<JInt> = listOf(7, 1),
    val dismissedWarranty: List<String> = emptyList(),
    val onboarded: Boolean = false,
    val lastBackup: String? = null,
    val defaultDurationMin: JInt? = null,
    val timezone: String? = null,
    val briefMorning: String? = null,
    val briefEvening: String? = null,
    val leadMin: JInt? = null,
    /** what Lifora sends no reminder of: names of [com.lifora.app.notify.Reminders.About] */
    val quiet: List<String>? = null,
    /** The hours without reminders, "HH:mm"; null = 22:00 and 07:00. An empty [quietFrom] = no quiet hours. */
    val quietFrom: String? = null,
    val quietTo: String? = null,
    /** true = tasks and habits with a time are silent in the quiet hours too */
    val quietTimed: Boolean? = null,
    val workStart: String? = null,
    val workEnd: String? = null,
    val workDays: List<JInt>? = null,
    val gapMin: JInt? = null,
    val focusMin: JInt? = null,
    val shortBreakMin: JInt? = null,
    val longBreakMin: JInt? = null,
    val guideDone: Boolean? = null,
    val guideStep: JInt? = null,
    val areas: List<String>? = null,
    /** The ids of what "Try with sample data" added, so it can be taken away without touching the person's own entries (domain/Sample.kt). */
    val sampleIds: List<String>? = null,
    /** the day the sample data was filled in: what Social Link shares in it counts from there (domain/SampleLink.kt) */
    val sampleDay: String? = null,
    val voiceLang: String? = null,
    val briefMoney: Boolean? = null,
    val lastExport: String? = null,
    val backupEvery: JInt? = null,
    val netWorthDepreciation: Boolean? = null,
    val bufferDays: JInt? = null,
    val estimatePad: Boolean? = null,
    val areaNudge: Boolean? = null,
    val monthReport: Boolean? = null,
    val areasMapped: Boolean? = null,
    val hiddenStarters: List<String>? = null,
    /** What Lifora calls the person, typed in Settings; null = the name of their Google account. */
    val myName: String? = null,
    /** Ids of the categories that have a slice of their own in the spending charts, at most five; null = the largest ones. */
    val chartCategories: List<String>? = null,
    /** Ids of the pages the person does not use (domain/Uses.kt); null = never asked, everything is shown. */
    val unused: List<String>? = null,
)

@Serializable data class Habit(
    val id: String,
    val name: String,
    val color: String,
    /** weekdays it is planned on (0 = Sunday); empty or missing = every day */
    val days: List<JInt>? = null,
    val target: JInt = 1,
    val time: String? = null,
    val durationMin: JInt? = null,
    /** date -> count done that day */
    val log: Map<String, JInt> = emptyMap(),
    val goalId: String? = null,
    val areaId: String? = null,
    val archived: Boolean? = null,
    val createdAt: String = "",
    /** as [Task.hidden] */
    val hidden: Boolean? = null,
    /** habit stacking: the id of the habit it comes after. It may be gone, hidden or archived: ask `Habits.before` */
    val after: String? = null,
    /** habit stacking: what it comes after when that is not a habit, in the person's words ("After waking up"). Never together with [after] */
    val cue: String? = null,
    val note: String? = null,
)

@Serializable data class FocusSession(
    val id: String,
    val taskId: String? = null,
    val title: String,
    val categoryId: String? = null,
    val start: String,
    val minutes: JInt,
    val completed: Boolean = true,
    val areaId: String? = null,
)

@Serializable data class SavingsGoal(
    val id: String,
    val name: String,
    val target: Double,
    val targetDate: String? = null,
    val color: String,
    val deposits: List<Payment> = emptyList(),
    val accountId: String? = null,
    val createdAt: String = "",
)

@Serializable data class MoneyPerson(val id: String, val name: String, val dueDate: String? = null, val note: String? = null, val entries: List<PersonEntry> = emptyList(), val createdAt: String = "",
    /** the same person in Social Link: their id there (domain/Together.kt) */
    val person: String? = null,
)
@Serializable data class PersonEntry(val id: String, val date: String, val kind: String, val amount: Double, val note: String? = null, val groupId: String? = null)

@Serializable data class ExpenseGroup(
    val id: String,
    val name: String,
    val members: List<GroupMember> = emptyList(),
    val expenses: List<GroupExpense> = emptyList(),
    val countMyShare: Boolean = true,
    /** for the expenses in it that have no category of their own */
    val categoryId: String? = null,
    val archived: Boolean? = null,
    val createdAt: String = "",
) {
    fun categoryOf(x: GroupExpense): String? = x.categoryId ?: categoryId
}
@Serializable data class GroupMember(val id: String, val name: String, /** as [MoneyPerson.person] */ val person: String? = null)
@Serializable data class GroupExpense(
    val id: String,
    val date: String,
    val title: String,
    val amount: Double,
    val paidBy: String,
    /** 'expense' | 'settle' */
    val kind: String = "expense",
    val among: List<String>? = null,
    val shares: Map<String, Double>? = null,
    val to: String? = null,
    /** what this one was for; null = the category of its group. Ask [ExpenseGroup.categoryOf]. */
    val categoryId: String? = null,
    val foreign: Foreign? = null,
    /** the parts of [shares] as they were typed, in the currency of [foreign] */
    val parts: Map<String, Double>? = null,
)

@Serializable data class Trade(
    val id: String,
    val symbol: String,
    val market: String = "stocks",
    /** 'long' | 'short' */
    val side: String = "long",
    val qty: Double,
    val entryPrice: Double,
    val entryDate: String,
    val exitPrice: Double? = null,
    val exitDate: String? = null,
    val fees: Double? = null,
    val lastPrice: Double? = null,
    val strategy: String? = null,
    val notes: String? = null,
    val createdAt: String = "",
)

@Serializable data class WeekReview(val id: String, val notes: String = "")

@Serializable data class RenewalRecord(val id: String, val date: String, val expires: String, val cost: Double? = null)
@Serializable data class Renewal(
    val id: String,
    val title: String,
    val kind: String = "other",
    val assetId: String? = null,
    val provider: String? = null,
    val number: String? = null,
    val expires: String,
    val cost: Double? = null,
    val reminders: List<JInt> = emptyList(),
    val every: JInt? = null,
    val unit: String? = null,
    val history: List<RenewalRecord> = emptyList(),
    val attachments: List<Attachment>? = null,
    val notes: String? = null,
    val snoozedUntil: String? = null,
    val notRenewing: Boolean? = null,
    val createdAt: String = "",
)
/** [balance] is the figure typed in for [asOf]; [counted] is the sum of that day's linked entries already in it, valid while [countedOn] is [asOf]. See domain/Accounts. */
@Serializable data class Account(val id: String, val name: String, val kind: String = "bank", val balance: Double, val asOf: String, val liability: Boolean = false, val archived: Boolean? = null, val createdAt: String = "", val counted: Double? = null, val countedOn: String? = null,
    /** the currency the account is kept in; null = the main one */
    val currency: String? = null)
/** What arrived of a transfer of [of], when the other account is in another currency. It counts only while [of] is still the amount sent. */
@Serializable data class Arrived(val amount: Double, val of: Double)
/** Money moved between two of your own accounts: cash from the ATM, a card bill paid. Not spending, not income. [amount] is in the currency of [from]. */
@Serializable data class Transfer(val id: String, val date: String, val amount: Double, val from: String, val to: String, val note: String? = null, val createdAt: String = "", val arrived: Arrived? = null)
@Serializable data class NetWorthSnap(val id: String, val date: String, val total: Double, val assets: Double, val liabilities: Double, val parts: Map<String, Double> = emptyMap(), val manual: Boolean? = null)
@Serializable data class Goal(val id: String, val name: String, val color: String, val targetDate: String? = null, val savingsGoalId: String? = null, val note: String? = null, val done: Boolean? = null, val doneAt: String? = null, val areaId: String? = null, val createdAt: String = "", /** what is measured for it (domain/GoalNumbers.kt) */ val numbers: List<GoalNumber>? = null, /** how many weeks its weekly score looks back; null = the usual ones (domain/GoalWeeks.kt) */ val scoreWeeks: JInt? = null)
/** A number that should get from [start] to [target], which may be lower. [log]: a date and how it was then. */
@Serializable data class GoalNumber(val id: String, val name: String, val unit: String? = null, val start: Double = 0.0, val target: Double, val log: Map<String, Double> = emptyMap())

/** Something the person wants to do one day (the bucket list, domain/Lists.kt). [goalId]: the goal it became. [year]: meant for that year, null = someday. [cost]: about how much, in the main currency. */
@Serializable data class Wish(
    val id: String, val name: String, val note: String? = null, val year: JInt? = null, val cost: Double? = null, val attachments: List<Attachment>? = null,
    val goalId: String? = null, val doneAt: String? = null, val createdAt: String = "",
)
/** A short list in an order, such as the top 5 books. */
@Serializable data class TopList(val id: String, val name: String, val size: JInt = 5, val items: List<TopItem> = emptyList(), val createdAt: String = "")
@Serializable data class TopItem(val id: String, val name: String, val rank: JInt = 0)

/**
 * A calendar Lifora made in the person's Google Calendar ([com.lifora.app.data.CalendarSync]). It is a list with ids, not a setting, so that two devices never lose sight of one:
 * without its id Lifora could not take it away again.
 */
@Serializable data class GoogleCalendar(
    val id: String,
    /** Only for Lifora before 3.11 (computer 1.9, iPhone 1.6): there false means paused. Those versions write events without reminders, so as soon as a newer one looks after the calendar this is false and [live] counts. */
    val on: Boolean = true,
    /** false = paused: what is there stays, nothing is changed. Null: [on] still counts. Ask [running]. */
    val live: Boolean? = null,
    /** everything in it is to be deleted; stays true until Google has done it */
    val remove: Boolean? = null,
    /** tasks with a date but no time, too */
    val days: Boolean = true,
    /** bills, renewals, services and warranties, too */
    val bills: Boolean = false,
    /** Google reminds of what has a time; Lifora then leaves out the same reminder where Google's arrives ([com.lifora.app.data.GoogleRings]) */
    val remind: Boolean = true,
    /** the time zone of the times in it. Fixed, so that two devices in different zones do not keep moving everything. */
    val zone: String,
    /** events somebody else put there that the person does not want as tasks ([com.lifora.app.domain.CalendarIn]): their ids in Google, each with a 1. A number map, because those merge key by key */
    val left: Map<String, JInt>? = null,
) {
    val running: Boolean get() = live ?: on
    fun keep(yes: Boolean) = copy(on = false, live = yes)
}

/**
 * What an AI assistant deleted in one go ([com.lifora.app.domain.Bin]), until the person puts it back or deletes it for good. [who] is the assistant's name, [at] an instant.
 * [places]: where each thing stood in its list. [links]: what pointed to one of them and no longer does.
 */
@Serializable data class Binned(
    val id: String, val at: String, val who: String,
    val tasks: List<Task> = emptyList(), val habits: List<Habit> = emptyList(), val goals: List<Goal> = emptyList(), val plans: List<Plan> = emptyList(),
    val places: Map<String, JInt> = emptyMap(), val links: List<BinLink> = emptyList(),
)
/** The task or habit [from] named [to] as its [field]: "goal", "plan" or "blocker". */
@Serializable data class BinLink(val id: String, val from: String, val field: String, val to: String)

/**
 * The connection with the app Social Link: two files in a folder of the person's Google Drive (docs/TOGETHER.md). [id] is its "pair". A list with ids, like [GoogleCalendar],
 * so that two devices never lose sight of one: without the ids of the files Lifora could not say that it ended.
 */
@Serializable data class TogetherLink(
    val id: String,
    /** file ids in Drive: the one Lifora writes, and the one it only reads */
    val mine: String,
    val theirs: String,
    /** what Lifora puts in its file */
    val people: Boolean = true,
    val tasks: Boolean = true,
    val money: Boolean = true,
    val at: String = "",
    /** ended by the person; stays until the file says so too */
    val ending: Boolean? = null,
)
/** Something Lifora asks Social Link to do. Shown as done at once, and dropped when the answer is there. */
@Serializable data class TogetherAsk(val id: String, val pair: String, val at: String, val what: String, val of: String, val date: String = "", val title: String = "")
/** What Lifora did with a request of Social Link ([id]), so that it is never done twice. */
@Serializable data class TogetherDone(val id: String, val pair: String, val ok: Boolean, val why: String? = null, val at: String)

@Serializable data class State(
    val version: JInt = 1,
    val categories: List<Category> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val assets: List<Asset> = emptyList(),
    val schedules: List<Schedule> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val incomes: List<IncomeSource> = emptyList(),
    val manualExpenses: List<ManualExpense> = emptyList(),
    val received: List<ReceivedMoney> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val plans: List<Plan> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val focusSessions: List<FocusSession> = emptyList(),
    val savingsGoals: List<SavingsGoal> = emptyList(),
    val people: List<MoneyPerson> = emptyList(),
    val groups: List<ExpenseGroup> = emptyList(),
    val trades: List<Trade> = emptyList(),
    val reviews: List<WeekReview> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val renewals: List<Renewal> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val transfers: List<Transfer> = emptyList(),
    val netWorthSnaps: List<NetWorthSnap> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val bucket: List<Wish> = emptyList(),
    val topLists: List<TopList> = emptyList(),
    val lifeAreas: List<LifeArea> = emptyList(),
    val templates: List<TaskTemplate> = emptyList(),
    val dayTypes: List<DayType> = emptyList(),
    val days: List<DayMark> = emptyList(),
    val googleCalendars: List<GoogleCalendar> = emptyList(),
    val rates: List<Rate> = emptyList(),
    /** what AI assistants deleted */
    val bin: List<Binned> = emptyList(),
    val together: List<TogetherLink> = emptyList(),
    val togetherAsks: List<TogetherAsk> = emptyList(),
    val togetherDone: List<TogetherDone> = emptyList(),
    val settings: Settings = Settings(),
    /** Choices each device keeps for itself but passes on to the others (ui/shell/SharedChoices.kt). */
    val choices: List<Choice> = emptyList(),
    /** What hidden tasks cost, without their names, so totals stay right where the tasks are left out. Filled by domain/Hidden.kt, never saved. */
    @kotlinx.serialization.Transient val hiddenCosts: List<HiddenCost> = emptyList(),
)

/** One such choice; an empty [value] means the usual. A list of these and not a map, because lists with ids are merged one by one. */
@Serializable data class Choice(val id: String, val value: String = "")

data class HiddenCost(val id: String, val date: String, val amount: Double, val categoryId: String?, val accountId: String?, val foreign: Foreign? = null)

/** Whose data this is: [id] names it on this phone only, [email] is the connected Google account (empty without one). */
@Serializable data class User(val id: String, val email: String, val name: String = "")
