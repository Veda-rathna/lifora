package com.lifora.app.shots

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.SnackbarHostState
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.domain.Dates
import com.lifora.app.model.*
import com.lifora.app.ui.add.*
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

private val DEVICES = Device.entries.toList()

private val CATS = listOf(
    Category("food", "Food and groceries", "#4caf50"), Category("fuel", "Fuel", "#ff9800"), Category("rent", "Rent", "#2196f3"), Category("bills", "Bills", "#9c27b0"),
    Category("shopping", "Shopping", "#e91e63"), Category("entertainment", "Entertainment", "#00bcd4"), Category("vehicle", "Vehicle", "#795548"), Category("home", "Home", "#607d8b"),
)

private val STATE = State(
    categories = CATS,
    tasks = listOf(
        Task(id = "t0", title = "Renew home insurance", dueDate = "2026-12-20"),
        Task(id = "t9", title = "Collect the documents", dueDate = "2026-12-19"),
    ),
    assets = listOf(Asset(id = "a1", name = "My Splendor bike", type = "vehicle", categoryId = "vehicle", createdAt = "2026-01-01")),
    goals = listOf(Goal("g1", "Get fit", "#4caf50")),
    manualExpenses = listOf(ManualExpense("e0", "2026-12-17", 500.0, "food"), ManualExpense("e1", "2026-12-16", 800.0, "fuel")),
    budgets = listOf(Budget(id = "b1", name = "Food", amount = 6000.0, period = "month", categoryId = "food")),
    focusSessions = listOf(FocusSession(id = "f1", taskId = "t1", title = "Pay property tax", start = "2026-12-10T10:00", minutes = 95)),
    settings = Settings(taskReminders = listOf(7, 1, 0), defaultDurationMin = 45),
)

private val FULL_TASK = Task(
    id = "t1", title = "Pay property tax", notes = "Bring the old receipt.\nOffice closes at 5.", categoryId = "bills", priority = Priority.HIGH, dueDate = "2026-12-22", dueTime = "10:30",
    recurrence = Recurrence(1, TimeUnit.YEAR, Anchor.SCHEDULE, 22), assetId = "a1", reminders = listOf(30, 7, 1), durationMin = 60, deadline = "2026-12-31",
    tags = listOf("home", "tax"), goalId = "g1", amount = 12500.0, autopay = true, blockedBy = listOf("t0"),
    steps = listOf(TaskStep("s1", "Find the bill", true), TaskStep("s2", "Pay online", false)), doneWithSteps = true,
    waiting = Waiting("City office", "2026-12-15", "2026-12-24"), createdAt = "2026-12-01",
    history = listOf(Completion("c1", "2025-12-22", "2025-12-20", cost = 11800.0, notes = "Paid at counter")),
    pushes = listOf(Push("2026-12-15", "2026-12-22", "2026-12-14", "edit")),
    attachments = listOf(Attachment("x1", "tax-receipt-2025.pdf", "application/pdf", 245760, "2026-12-01"), Attachment("x2", "photo.jpg", "image/jpeg", 0, "2026-12-02", true)),
)

@Composable
private fun Host(content: @Composable () -> Unit) {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val app = androidx.compose.runtime.remember {
        AppController(Harness.session(), Harness.user, Harness.store(STATE), NavHostController(ctx), SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }
    CompositionLocalProvider(LocalApp provides app, LocalInlineSheets provides true) { content() }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FormShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private fun shoot(name: String, content: @Composable () -> Unit) { for (d in DEVICES) Harness.shoot(d, name) { Host(content) } }

    @Test fun addMenu() = shoot("form_add_menu") { AddMenu({}, {}, {}) }
    @Test fun addMoney() = shoot("form_add_money") { AddMenu({}, {}, {}, money = true) }
    @Test fun billNew() = shoot("form_bill_new") { BillForm(null, {}) }
    @Test fun billOnce() = shoot("form_bill_once") { BillForm(Task(id = "b1", title = "Property tax", dueDate = "2026-12-28", amount = 2400.0, categoryId = "bills"), {}) }
    @Test fun taskNew() = shoot("form_task_new") { TaskForm(null, {}) }
    @Test fun taskEdit() = shoot("form_task_edit") { TaskForm(FULL_TASK, {}) }
    @Test fun taskLength() = shoot("form_task_length") { TaskForm(Task(id = "t2", title = "Site visit", dueDate = "2026-12-18", dueTime = "15:00", durationMin = 100), {}) }
    @Test fun complete() = shoot("form_complete") { CompleteModal(FULL_TASK, {}) }
    @Test fun expenseNew() = shoot("form_expense_new") { ExpenseForm(null, {}, initial = ManualExpense("", "2026-12-18", 1500.0, "food")) }
    @Test fun expenseEdit() = shoot("form_expense_edit") { ExpenseForm(ManualExpense("e0", "2026-12-17", 500.0, "food", "Vegetables"), {}) }
    @Test fun incomeNew() = shoot("form_income_new") { IncomeForm(null, {}) }
    @Test fun incomeEdit() = shoot("form_income_edit") {
        IncomeForm(IncomeSource("i1", "Salary", "salary", 85000.0, 1, TimeUnit.MONTH, "2027-01-01", 1, true, listOf(Payment("p1", "2026-12-01", 85000.0), Payment("p2", "2026-11-01", 85000.0)), createdAt = "2026-01-01"), {})
    }
    @Test fun receivedNew() = shoot("form_received_new") { ReceivedForm(null, {}) }
    @Test fun receivedEdit() = shoot("form_received_edit") { ReceivedForm(ReceivedMoney("r1", "2026-12-10", 2500.0, "gift", "Uncle", "Birthday", "2026-12-10"), {}) }
    @Test fun subNew() = shoot("form_sub_new") { SubscriptionForm(null, {}) }
    @Test fun subEdit() = shoot("form_sub_edit") {
        SubscriptionForm(Subscription("s1", "Netflix", 649.0, 1, TimeUnit.MONTH, "2027-01-05", 5, "2027-01-05", SubStatus.TRIAL, "entertainment", "HDFC card", reminders = listOf(7, 1), autopay = true,
            payments = listOf(Payment("p1", "2026-12-05", 649.0)), createdAt = "2026-01-01"), {})
    }
    @Test fun assetNew() = shoot("form_asset_new") { AssetForm(null, {}) }
    @Test fun assetEdit() = shoot("form_asset_edit") {
        AssetForm(Asset("a1", "My Splendor bike", "vehicle", "vehicle", "Hero", "Splendor+", "KA01AB1234", "2022-03-10", 85000.0, 52000.0, "2026-12-01", null, "2027-03-10", "km", emptyList(), "Parked in B2", "2026-01-01"), {})
    }
}
