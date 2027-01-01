package com.lifora.app.ui.settings

import com.lifora.app.domain.Quick
import com.lifora.app.domain.Edition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** One thing a person wants to do: what it is good for, the [steps] in their order, and one more thing worth knowing. Words between ** are on the screen exactly so. */
internal class Lesson(val title: String, val why: String, val steps: List<String>, val tip: String? = null)

/** What to type, and what Lifora makes of it. GuideTextTest types each one. */
internal class Example(val typed: String, val makes: String, val kind: String)

internal val EXAMPLES = listOf(
    Example("Pay rent 15k on 5th every month", "A bill of 15,000, due on the 5th of every month", "bill"),
    Example("Petrol 500", "An expense of 500, today", "expense"),
    Example("Gym 6am daily", "A habit for every day at 6 in the morning", "habit"),
    Example("Call the plumber tomorrow 4pm", "A task for tomorrow at 4 in the afternoon", "task"),
)

internal val START = Lesson(
    "Start here: add your first thing", "You do not need to set anything up. Write what is on your mind, and Lifora sorts it.",
    listOf(
        "Open **Home** and find the box under the greeting.",
        "Write one thing in your own words, with the day or the amount if there is one.",
        "Lifora shows what it understood. Correct what is wrong.",
        "Press **Save**. It now stands on the right page, and on **Home** when its day comes.",
    ),
)

/** The lessons after the first one, the everyday ones first. [computer]: how it is done with a mouse and keys. */
internal fun lessons(computer: Boolean): List<Lesson> {
    val press = if (computer) "Click" else "Tap"
    val more = if (computer) "in the menu at the left" else "under **More** in the bar"
    fun add(page: String, button: String) = if (computer) "Open **$page** and click **$button** at the top." else "Open **$page** and tap + at the top."
    return listOf(
        Lesson(
            "Every morning: look at Home", "Home shows only what matters today, so you need no other page to start the day.",
            listOf(
                "Read the list under **Today**. What is late is red.",
                "$press the circle in front of a task when it is done.",
                "No time today? Open the three dots beside it and choose **Tomorrow**.",
                "$press **Summary** for the whole day on one page.",
            ),
            "Ticked the wrong one? Press **Undo** in the message that comes up.",
        ),
        Lesson(
            "Remember a task", "For everything you have to do once, or again and again.",
            listOf(
                add("Tasks", "New task"),
                "Write what needs doing, and pick a day. A time is only needed if it matters.",
                "Under **Repeat**, choose how often it comes back. Under **Remind me before**, choose the days. Notes, steps and files are under **More details**.",
                "Press **Save**. When it is done, ${press.lowercase()} its circle. A task that repeats comes back on its next day.",
            ),
            "Something without a day, written on Home, waits in **Tasks** under **To sort** until you have time to give it one.",
        ),
        Lesson(
            "Plan your day on the calendar", "Put tasks into the hours you really have.",
            listOf(
                "Open **Calendar** and choose **Day** or **3 days**.",
                if (computer) "Drag with the mouse over an empty time, from the start to the end." else "Hold a finger on an empty time, then drag down to the end of it.",
                "Press **Add task**, write what it is, and save.",
            ),
            "Lifora can do it for you: open **Tasks**, then the three dots beside the search, then **Auto-plan**. It finds a free time for each task, and nothing changes until you agree.",
        ),
        Lesson(
            "Write down what you spend", "A few seconds each time, and the end of the month holds no surprise.",
            listOf(
                if (computer) "Open **Money** and click **Add to Money** at the top, then **Expense**." else "Open **Money** and tap + at the top, then **Expense**.",
                "Write the amount, choose a category such as food or transport, and save.",
                "**Overview** shows what came in and what went out this month. Where it went is under **Expenses**.",
            ),
            "To see how much cash and bank money is left, add them under **Accounts** first. Then choose one in **Paid from** with each expense, and its balance follows.",
        ),
        Lesson(
            "Never miss a bill", "Rent, EMI, school fees, mobile and everything else that comes back.",
            listOf(
                if (computer) "Open **Money**, then **Bills**, and click **New bill** at the top." else "Open **Money**, then **Bills**, and tap + at the top.",
                "Write the name, the amount and the day it is due. Choose **Once** or **Repeats**. Netflix, a gym or mobile? Choose **Subscription** at the top.",
                "Is it paid by itself? Turn **Autopay** on. If not, Lifora reminds you.",
                "In the week a bill is due, a circle stands beside it. ${press} it when you have paid: the bill goes into your expenses and, if it repeats, moves to its next date.",
            ),
        ),
        Lesson(
            "Keep to a budget", "Lifora warns you while there is still something left.",
            listOf(
                if (computer) "Open **Money**, then **Budgets**, and click **New budget** at the top." else "Open **Money**, then **Budgets**, and tap + at the top.",
                "Choose all spending or one category, and write your limit for the week or the month.",
                "Go on writing down what you spend. The bar fills up, and you get a warning before the limit.",
            ),
        ),
        Lesson(
            "Build a habit", "For what you want to do regularly, like walking, reading or drinking water.",
            listOf(
                "${add("Habits", "New habit").removeSuffix(".")}. You find Habits $more.",
                "Name it, and choose the days. Start with one small habit.",
                "Choose what it **Comes after**: something you already do, like waking up, or another habit. Habits tied together stand one after the other.",
                "$press its circle each day you do it. The streak counts the days in a row.",
            ),
            "Forgot to tick yesterday? $press the letter of that day under the habit.",
        ),
        Lesson(
            "Work without distraction", "A timer for one thing at a time.",
            listOf(
                "Open **Focus**, $more.",
                if (computer) "Turn the ring to the time you want, with the mouse or its wheel." else "Turn the ring to the time you want.",
                "Choose the task you work on, and start.",
                "Lifora tells you when the time is over and adds it to that task.",
            ),
        ),
        Lesson(
            "Reach something bigger", "A trip, an exam or a new bike: the steps, the habits and the money in one place.",
            listOf(
                "${add("Goals", "New goal").removeSuffix(".")}. You find Goals $more.",
                "Name it and choose the day you want to be there. If it costs money, open **More details** and choose a savings goal.",
                "Use **Link tasks** and **Link habits** to add what leads there.",
                "Tick those off as usual. The ring of the goal fills by itself. Ticked one by mistake? Open **Steps done** on the goal and tap its tick.",
            ),
        ),
        Lesson(
            "Keep a bucket list and your top 5", "What you want to do one day, and your favourites in order.",
            listOf(
                "Open **Goals**, $more, then **Bucket list**. " + (if (computer) "Click **Add to bucket list** at the top" else "Tap + at the top") + " and write one on each line.",
                "$press the circle when you have done it. Ready to start on one? Its three dots have **Make it a goal**.",
                "**Top lists** holds short lists in your own order, such as books, places or what matters most this year.",
            ),
        ),
        Lesson(
            "Look after your things and papers", "The bike's next service, the insurance, the licence.",
            listOf(
                "${add("Assets", "New asset").removeSuffix(".")}, for a bike, a car or an AC. A template adds the usual services for you.",
                "After a service, open the asset and ${press.lowercase()} the circle beside the service. Lifora works out the next date.",
                "For papers that run out, such as insurance, open **Renewals** and add the day it expires. You are reminded in time.",
            ),
        ),
        Lesson(
            "Let Lifora remind you, and keep your data safe", "Do this once.",
            listOf(
                "Open **Settings**, then **Reminders**, and turn on **Alerts on this device**.",
                "Under **How early**, choose how many days before a task or a bill you want to know. Under **Quiet hours**, choose when Lifora stays silent.",
                "In **Settings**, press **Connect Google Drive**. Your data is then safe if this device breaks, and the same on your phone and computer.",
            ),
        ),
        if (computer) Lesson(
            "Quicker ways", "When you know your way around.",
            listOf(
                "Click **Add** in the menu at the left from any page, or **Search** to find any task, expense, habit or setting. The keys for them stand beside the names.",
                "Open **Settings**, then **Window and shortcuts**, for all the keys and to start Lifora with the computer.",
                "Open **Settings**, then **AI assistants**, to ask Claude, ChatGPT, Gemini or Grok Bot about your day.",
            ),
            MISSING,
        ) else Lesson(
            "Quicker ways", "When you know your way around.",
            listOf(
                "Tap the microphone beside the box on Home and say it, in English or Tamil: \"Petrol 500 and milk 60\".",
                "Tap the magnifying glass at the top to find any task, expense, habit or setting.",
                "Open **Settings**, then **Widgets and voice**, to put Lifora on your home screen.",
            ),
            MISSING,
        ),
    )
}

/** The first lesson of the app Money. */
internal val MONEY_START = Lesson(
    "Start here: write down what you spend", "A few seconds each time, and the end of the month holds no surprise.",
    listOf(
        "On **Overview**, tap + at the top.",
        "Write it in your own words, with the amount, or choose **Expense**.",
        "Money shows what it understood. Correct what is wrong.",
        "Press **Save**. Where your money went is under **Expenses**.",
    ),
)

/** What the app Money is for, after [MONEY_START]. */
internal fun moneyLessons() = listOf(
    Lesson(
        "Never miss a bill", "Rent, EMI, school fees, mobile and everything else that comes back.",
        listOf(
            "Open **Bills** and tap + at the top.",
            "Write the name, the amount and the day it is due. Choose **Once** or **Repeats**. Netflix, a gym or mobile? Choose **Subscription** at the top.",
            "Is it paid by itself? Turn **Autopay** on. If not, Money reminds you.",
            "In the week a bill is due, a circle stands beside it. Tap it when you have paid: the bill goes into your expenses and, if it repeats, moves to its next date.",
        ),
    ),
    Lesson(
        "Keep to a budget", "Money warns you while there is still something left.",
        listOf(
            "Open **Budgets** and tap + at the top.",
            "Choose all spending or one category, and write your limit for the week or the month.",
            "Go on writing down what you spend. The bar fills up, and you get a warning before the limit.",
        ),
    ),
    Lesson(
        "See how much you have", "Cash, bank, cards and loans in one place.",
        listOf(
            "Open **Accounts** under **More** in the bar, and add your wallet and your bank with what is on them now.",
            "Choose one in **Paid from** with each expense, and its balance follows.",
        ),
    ),
    Lesson(
        "Save for something", "A trip, a new phone or money for a bad day.",
        listOf(
            "Open **Goals** under **More** in the bar, and tap + at the top.",
            "Write what it is for, how much you need and until when. You see how much to put aside each month.",
        ),
    ),
    Lesson(
        "Know who owes whom", "Money you lent, trips with friends and a shared home.",
        listOf(
            "Open **Owed and shared** under **More** in the bar.",
            "Tap + for money you lent or borrowed, or press **New group** for a trip. Write each expense as it happens, and Money works out who pays whom.",
        ),
    ),
    Lesson(
        "Be reminded, and keep your data safe", "Do this once.",
        listOf(
            "Open **Settings**, then **Reminders**, and turn on **Alerts on this device**.",
            "Your data is on this phone only. Open **Settings**, then **Backup and export**, and press **Download backup** now and then.",
        ),
        MISSING,
    ),
)

private const val MISSING = "Is a page missing, or one there you never need? Open **Settings**, then **What you use**."

/** The words between ** in heavier letters, as the person finds them on the screen. */
private fun marked(text: String): AnnotatedString = buildAnnotatedString {
    text.split("**").forEachIndexed { i, part -> if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) } else append(part) }
}

@Composable
private fun LessonCard(l: Lesson, more: (@Composable () -> Unit)? = null) = LCard(Modifier.fillMaxWidth()) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(l.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(l.why, style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        }
        l.steps.forEachIndexed { i, step ->
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Box(Modifier.sizeIn(minWidth = 24.dp, minHeight = 24.dp).background(Lc.pill, CircleShape), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = Lc.ink)
                }
                Text(marked(step), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (l.tip != null) Text(marked("**Good to know:** ${l.tip}"), style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
        more?.invoke()
    }
}

/** Settings > How to use Lifora: a guide to read, what to do step by step. It has no rows that open pages: those are in the bar and the menu already. */
@Composable
internal fun GuidePage() {
    Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        LessonCard(if (Edition.money) MONEY_START else START) {
            Text("For example, write:", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            for (e in EXAMPLES.filter { !Edition.money || it.kind !in Quick.LIFE }) Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("\u201c${e.typed}\u201d", style = MaterialTheme.typography.bodyLarge)
                Text(e.makes, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
            }
    }
        for (l in if (Edition.money) moneyLessons() else lessons(IS_COMPUTER)) LessonCard(l)
    }
}
