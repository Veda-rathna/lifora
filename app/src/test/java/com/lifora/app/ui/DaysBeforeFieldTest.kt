package com.lifora.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.lifora.app.domain.ImportOptions
import com.lifora.app.domain.Col
import com.lifora.app.domain.PlanImport
import com.lifora.app.domain.Sample
import com.lifora.app.shots.Harness
import com.lifora.app.ui.components.DaysBeforeField
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.tasks.PlanInput
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reminder days, and the day, time and deadline of an imported row, are picked and never typed in a format. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port-mdpi")
class DaysBeforeFieldTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var days by mutableStateOf(listOf<Int>())
    private var cell by mutableStateOf("")

    private fun tap(text: String) { rule.onNodeWithText(text).performClick(); rule.waitForIdle() }
    private fun press(name: String) { rule.onNodeWithContentDescription(name).performClick(); rule.waitForIdle() }

    @Test fun savedDaysAreShownAndSwitched() {
        days = listOf(45, 7, 1)
        rule.setContent { LiforaTheme { DaysBeforeField(days, { days = it }, label = "Remind me before") } }
        press("Remind me before: 45 days, 7 days, 1 day")
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        tap("7 days"); tap("On the day"); tap("OK")
        assertEquals(listOf(45, 1, 0), days)
        press("Remind me before: 45 days, 1 day, on the day")
        tap("1 day"); tap("Cancel")
        assertEquals(listOf(45, 1, 0), days)
    }

    @Test fun anyOtherNumber() {
        rule.setContent { LiforaTheme { DaysBeforeField(days, { days = it }) } }
        press("Remind me before: No reminder")
        tap("7 days"); tap("Other"); press("Decrease Other days before"); tap("OK")
        assertEquals(listOf(7, 4), days)
        press("Remind me before: 7 days, 4 days")
        rule.onAllNodesWithText("4 days").assertCountEquals(1)
        tap("7 days"); tap("4 days"); tap("OK")
        assertEquals(emptyList<Int>(), days)
    }

    private fun reminders(): com.lifora.app.data.StateStore {
        val state = Sample.sampleState().let { it.copy(settings = it.settings.copy(taskReminders = listOf(10, 7, 1), subReminders = listOf(10, 7, 1))) }
        val store = Harness.store(state)
        rule.setContent { LiforaTheme { AppShell(Harness.session(), Harness.user, store, startRoute = "settings") } }
        rule.waitForIdle()
        // on this small screen both stand behind the bar at the bottom at first, where a finger would not reach them
        rule.onNode(hasText("Reminders") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
        return store
    }
    private fun without7(of: String) { rule.onNodeWithContentDescription("Remind me before $of: 10 days, 7 days, 1 day").performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle(); tap("7 days"); tap("OK") }

    @Test fun settingsKeepsWhatWasSaved() {
        val store = reminders(); without7("tasks")
        assertEquals(listOf(10, 1), store.state.value.settings.taskReminders)
        assertEquals("what was chosen for bills is kept", listOf(10, 7, 1), store.state.value.settings.subReminders)
        rule.onNodeWithContentDescription("Remind me before bills", substring = true).assertDoesNotExist()
    }

    @Test fun billsHaveTheirOwnInMoney() = com.lifora.app.inMoney {
        val store = reminders(); without7("bills")
        assertEquals(listOf(10, 1), store.state.value.settings.subReminders)
        assertEquals(listOf(10, 7, 1), store.state.value.settings.taskReminders)
    }

    private fun input(col: Col, start: String) {
        cell = start
        val o: ImportOptions = PlanImport.defaultOptions("2026-12-14")
        rule.setContent { LiforaTheme { PlanInput(col, cell, { cell = it }, o, label = "Cell") } }
    }

    @Test fun deadlineOfARow() {
        input(Col.DEADLINE, "+1 18:00")
        press("Increase number"); assertEquals("+2 18:00", cell)
        press("Clear time"); assertEquals("+2", cell)
        press("Deadline: Days after the task"); tap("On a date"); assertEquals("2026-12-14", cell)
        press("Deadline: On a date"); tap("No deadline"); assertEquals("", cell)
    }

    @Test fun dayOfARow() {
        input(Col.DAY, "Day 3")
        press("Increase number"); assertEquals("4", cell)
        press("Day: Day number"); tap("Saturday"); assertEquals("Sat", cell)
        press("Day: Saturday"); tap("Day number"); assertEquals("1", cell)
    }

    @Test fun whatCannotBeReadStaysUntilSomethingIsPicked() {
        input(Col.DAY, "someday")
        press("Day: someday"); tap("Monday"); assertEquals("Mon", cell)
    }
}
