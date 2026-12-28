package com.lifora.app.ui.add

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lifora.app.model.IncomeSource
import com.lifora.app.model.ReceivedMoney
import com.lifora.app.model.Subscription
import com.lifora.app.model.Task
import com.lifora.app.ui.components.Segmented

/*
 * Two things that are added with one button of the Add menu and kept in two places: a bill or a subscription, income or received money. The choice stands
 * on top of the form; what was typed stays when it changes.
 */

/** A new bill, or a subscription when it starts with [sub]. */
@Composable
internal fun NewBill(sub: Boolean, onClose: () -> Unit, prefill: Task? = null) {
    var isSub by remember { mutableStateOf(sub) }
    var typed by remember { mutableStateOf<Subscription?>(null) }
    val parts = if (isSub) subscriptionParts(null, onClose, typed) else billParts(null, onClose, prefill, typed)
    PartsSheet(parts, onClose) { Segmented(listOf(false to "Bill", true to "Subscription"), isSub, { if (it != isSub) { typed = parts.draft as Subscription; isSub = it } }) }
}

/** This new entry with what was typed as the other kind. A date nobody touched ([from]'s own first day) is not taken over: a bill is due today, a subscription renews next month. */
internal fun Subscription.typed(from: Subscription?, start: String): Subscription {
    if (from == null) return this
    val untouched = setOf(today(), com.lifora.app.domain.Dates.addMonths(today(), 1))
    return copy(
        name = from.name, amount = from.amount, foreign = from.foreign, accountId = from.accountId, cycleEvery = from.cycleEvery, cycleUnit = from.cycleUnit, notes = from.notes,
        nextRenewal = if (from.nextRenewal in untouched || from.nextRenewal.isEmpty()) start else from.nextRenewal,
    )
}

/** New income, or received money when it starts with [gift]. */
@Composable
internal fun NewIncome(gift: Boolean, onClose: () -> Unit, income: IncomeSource? = null, received: ReceivedMoney? = null) {
    var isGift by remember { mutableStateOf(gift) }
    var asIncome by remember { mutableStateOf(income) }
    var asGift by remember { mutableStateOf(received) }
    val parts = if (isGift) receivedParts(null, onClose, asGift) else incomeParts(null, onClose, asIncome)
    fun change(to: Boolean) {
        when (val d = parts.draft) {
            is IncomeSource -> { asIncome = d; asGift = (asGift ?: ReceivedMoney("", today(), 0.0, "onetime", createdAt = today())).copy(amount = d.amount, foreign = d.foreign, accountId = d.accountId) }
            is ReceivedMoney -> { asGift = d; asIncome = (asIncome ?: IncomeSource(id = "", name = "Salary", type = "salary", amount = 0.0)).copy(amount = d.amount, foreign = d.foreign, accountId = d.accountId) }
        }
        isGift = to
    }
    PartsSheet(parts, onClose) {
        Segmented(listOf(false to "Income", true to "Received money"), isGift, { if (it != isGift) change(it) })
        if (isGift) Note("A gift, a refund, cashback: money that comes once, kept apart from income.")
    }
}
