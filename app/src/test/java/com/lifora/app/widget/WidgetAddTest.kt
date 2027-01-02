package com.lifora.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.view.View
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.lifora.app.MainActivity
import com.lifora.app.R
import com.lifora.app.data.Session
import com.lifora.app.data.StateStore
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Sample
import com.lifora.app.session
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** The add buttons of the widgets: a form over the home screen that saves and closes, without the app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class WidgetAddTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun signedIn(): StateStore { ctx.session.startOnPhone(); return (ctx.session.auth.value as Session.Auth.SignedIn).store }

    @Test fun `add buttons open the box, the rest opens the app`() {
        val mgr = AppWidgetManager.getInstance(ctx)
        val st = Sample.sampleState()
        fun tap(kind: WidgetKind, view: Int): String {
            val id = shadowOf(mgr).createWidget(kind.provider, R.layout.w_loading)
            WidgetViews.update(ctx, mgr, kind, id, WidgetInput(st, Focus.newTimer(st.settings)))
            shadowOf(mgr).getViewFor(id).findViewById<View>(view).performClick()
            return shadowOf(ctx).nextStartedActivity.let { "${it.component!!.className.substringAfterLast('.')} ${it.data!!.encodedQuery}" }
        }
        assertEquals("WidgetAddActivity action=quick", tap(WidgetKind.QUICK, R.id.w_field))
        assertEquals("WidgetAddActivity action=task", tap(WidgetKind.TODAY, R.id.w_add))
        assertEquals("the big button, which was for an expense", "WidgetAddActivity action=task", tap(WidgetKind.QUICK, R.id.w_expense))
        com.lifora.app.inMoney {
            assertEquals("WidgetAddActivity action=expense", tap(WidgetKind.MONEY, R.id.w_add))
            assertEquals("WidgetAddActivity action=sub", tap(WidgetKind.BILLS, R.id.w_add))
            assertEquals("MainActivity tab=money&focus=bills", tap(WidgetKind.BILLS, R.id.w_head))
        }
    }

    @Test fun `an expense is saved and the box closes, the app stays shut`(): Unit = com.lifora.app.inMoney {
        val store = signedIn()
        ActivityScenario.launch<WidgetAddActivity>(WidgetAddActivity.open(ctx, "action=expense")).use { s ->
            rule.onNode(hasText("Add expense")).assertExists()
            rule.onAllNodes(isFocused() and hasSetTextAction()).fetchSemanticsNodes().let { assertTrue("the keyboard waits for a tap", it.isEmpty()) }
            rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("250")
            rule.onNode(hasText("Save")).performClick()
            rule.waitForIdle()
            assertEquals(250.0, store.state.value.manualExpenses.single().amount, 0.0)
            assertEquals("Expense added", ShadowToast.getTextOfLatestToast())
            s.onActivity { assertTrue(it.isFinishing) }
        }
        assertEquals(null, generateSequence { shadowOf(ctx).nextStartedActivity }.firstOrNull { it.component?.className == MainActivity::class.java.name })
    }

    @Test fun `the add menu leads to a form in the same box`(): Unit = com.lifora.app.inMoney {
        val store = signedIn()
        ActivityScenario.launch<WidgetAddActivity>(WidgetAddActivity.open(ctx, "action=quick")).use { s ->
            rule.onAllNodes(isFocused() and hasSetTextAction()).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
            rule.onNode(hasText("Income")).performClick(); rule.waitForIdle()
            rule.onNode(hasText("Received money") and hasClickAction()).performClick()
            rule.waitForIdle()
            s.onActivity { assertTrue(!it.isFinishing) }
            rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("500")
            rule.onNode(hasText("Save")).performClick()
            rule.waitForIdle()
            assertEquals(500.0, store.state.value.received.single().amount, 0.0)
            s.onActivity { assertTrue(it.isFinishing) }
        }
    }

    @Test fun `signed out it opens the app`() {
        val a = Robolectric.buildActivity(WidgetAddActivity::class.java, WidgetAddActivity.open(ctx, "action=expense")).create().get()
        assertEquals(MainActivity::class.java.name, shadowOf(a).nextStartedActivity.component!!.className)
        assertTrue(a.isFinishing)
    }
}
