package com.lifora.app.ui

import com.lifora.app.domain.Edition
import com.lifora.app.domain.named

// One helpful tip for every empty place: what it is for, an example, and a button label.
// Ported from remember-app/src/tips.ts. `icon` is the web LineName key as a plain string.
data class Tip(
    val title: String,
    val text: String,
    val example: String? = null,
    val icon: String,
    val actionLabel: String? = null,
)

object Tips {
    /** The tip as this app says it: Money has no tasks and no things one owns. */
    fun of(key: String): Tip {
        val tip = TIPS.getValue(key)
        if (!Edition.money) return tip
        return when (key) {
            "money-bills" -> tip.copy(text = "Rent, loans, subscriptions and everything else you have to pay are listed here with their due dates.")
            "search" -> tip.copy(text = "Try a shorter word, or type a sentence like 'Petrol 500' to add it.", example = "Petrol 500")
            "notifications" -> tip.copy(text = "Reminders, bill alerts and your morning brief are kept here.", example = "Home loan EMI is due tomorrow")
            else -> tip.copy(text = tip.text.named())
        }
    }

    val TIPS: Map<String, Tip> = mapOf(
        "home-today" to Tip(title = "Nothing due today", text = "Things due today show up here. Add a task and Lifora reminds you.", example = "Call the bank on the 10th", icon = "check", actionLabel = "New task"),
        "calendar" to Tip(title = "Nothing in this view", text = "Tasks with a date and time appear on the calendar.", example = "Doctor appointment tomorrow 4:30pm", icon = "calendar", actionLabel = "New task"),
        "tasks-active" to Tip(title = "No tasks yet", text = "Keep chores, errands and calls in one list, and get reminded before they are due.", example = "Water the plants every Sunday", icon = "tasks", actionLabel = "New task"),
        "tasks-plans" to Tip(title = "No plans yet", text = "A plan is a schedule of many tasks, like a study or training plan. Ask ChatGPT or Claude for a CSV, then import it.", example = "A 30-day DSA practice plan", icon = "scroll", actionLabel = "Import schedule"),
        "track-habits" to Tip(title = "Build a habit", text = "Add something you want to do regularly. Tap it each day to keep your streak going.", example = "Gym 6am daily", icon = "repeat", actionLabel = "New habit"),
        "track-review" to Tip(title = "No reviews yet", text = "Once a week, look back at what you finished and plan the next week.", icon = "chart", actionLabel = "Add task"),
        "track-goals" to Tip(title = "Set a goal", text = "A goal brings together the steps to take and the habits that help.", example = "Japan 2027", icon = "target", actionLabel = "New goal"),
        "bucket" to Tip(title = "Your bucket list", text = "Write down what you want to do one day, big or small. Tick it off when you have done it, or make it a goal when you are ready to start.", example = "See the northern lights", icon = "target", actionLabel = "Add to bucket list"),
        "top-lists" to Tip(title = "Your top 5 of anything", text = "Short lists in your own order: favourite books, places to visit, or what matters most this year.", example = "Books: 1. Ponniyin Selvan", icon = "scroll", actionLabel = "New list"),
        "assets" to Tip(title = "No assets yet", text = "Add your bike, car, AC or water purifier. Templates set up the usual service schedules for you.", example = "Splendor bike, oil change every 3,000 km", icon = "assets", actionLabel = "New asset"),
        "asset-schedules" to Tip(title = "No service schedules", text = "A schedule reminds you when a service is due, by kilometres or by date.", example = "Splendor service every 3,000 km or 6 months", icon = "wrench", actionLabel = "New schedule"),
        "renewals" to Tip(title = "No renewals yet", text = "Never miss insurance, PUC or a licence renewal. Lifora reminds you 30, 7 and 1 day before.", example = "Bike insurance, expires 12 March", icon = "shield", actionLabel = "New renewal"),
        "money-overview" to Tip(title = "Nothing here yet", text = "Add your salary and what you spend, and this page shows where your money goes.", example = "Petrol 500", icon = "money", actionLabel = "Add expense"),
        "money-accounts" to Tip(title = "Your cash and bank accounts", text = "Add your wallet cash and each bank account. The balance moves by itself when you add an expense, income or a transfer.", example = "Wallet 2,000, HDFC savings 45,000", icon = "bank", actionLabel = "Add account"),
        "money-report" to Tip(title = "No spending to report", text = "The report shows spending by category once you add a few expenses.", example = "Groceries 2400", icon = "chart", actionLabel = "Add expense"),
        "money-bills" to Tip(title = "No bills yet", text = "Repeating expenses, subscriptions and tasks with an amount are listed here with their due dates.", example = "Home loan EMI 18,500 on 5th every month", icon = "receipt", actionLabel = "Add a bill"),
        "money-budgets" to Tip(title = "No budgets yet", text = "Set a spending limit for a week or month, for everything or one category.", example = "Food and groceries 3,500 a month", icon = "chart", actionLabel = "New budget"),
        "money-savings" to Tip(title = "No savings goals", text = "Save towards something. Add money each time you put some aside and see how much to save each month.", example = "Ooty trip 40,000 by October", icon = "target", actionLabel = "New savings goal"),
        "money-owed" to Tip(title = "Nobody owes you yet", text = "Keep track of money you lent or borrowed, and when it should come back.", example = "Ravi borrowed 2,000 for petrol", icon = "users", actionLabel = "Add money owed"),
        "money-groups" to Tip(title = "No groups yet", text = "Split trip or flat expenses with friends and see who owes whom.", example = "Ooty trip with 4 friends", icon = "users", actionLabel = "New group"),
        "money-trading" to Tip(title = "No trades yet", text = "Note your buys and sells to see profit and loss in one place.", example = "Bought 10 Infosys at 1,450", icon = "chart", actionLabel = "New trade"),
        "money-income" to Tip(title = "No income added", text = "Add your salary so Lifora can show what you save each month.", example = "Salary 65,000 on the 1st", icon = "income", actionLabel = "Add income"),
        "money-received" to Tip(title = "No received money yet", text = "Note money you got one time, from anyone, that does not repeat. It is kept apart from your regular income.", example = "Dad sent me 5,000", icon = "gift", actionLabel = "Add received money"),
        "money-expenses" to Tip(title = "No expenses in this period", text = "Write down what you spend, and see it by day and by category.", example = "Petrol 500", icon = "receipt", actionLabel = "Add expense"),
        "money-subscriptions" to Tip(title = "No subscriptions yet", text = "Keep streaming, mobile, broadband and gym payments in one place, with a reminder before each renewal.", example = "Mobile postpaid 399 a month", icon = "repeat", actionLabel = "New subscription"),
        "notifications" to Tip(title = "No notifications", text = "Reminders and your morning brief are kept here.", example = "Bike insurance expires in 7 days", icon = "bell"),
        "search" to Tip(title = "Nothing found", text = "Try a shorter word, or type a sentence like 'Call the bank tomorrow' to add it.", example = "Call the bank tomorrow", icon = "search"),
    )
}
