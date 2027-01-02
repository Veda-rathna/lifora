package com.lifora.app.ui.add

import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ShoppingCart
import com.lifora.app.platform.IS_COMPUTER
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Use
import com.lifora.app.domain.Uses
import com.lifora.app.platform.screen
import com.lifora.app.ui.components.GlassDialog
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.GlassPanel
import com.lifora.app.ui.components.GlassSheet
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.SheetHeader
import com.lifora.app.ui.components.WIDE_DP
import com.lifora.app.ui.components.swell
import com.lifora.app.ui.components.typeAtOnce
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.glass
import com.lifora.app.ui.voice.VoiceButton

/** [use] is the page it goes to, when that is one the person can do without: then it is offered only to who uses that page. The search has them all. */
internal class AddItem(val kind: AddKind, val title: String, val sub: String, val icon: ImageVector, val use: Use? = null)

private val EXPENSE = AddItem(AddKind.EXPENSE, "Expense", "Groceries, fuel, shopping", Icons.Outlined.ShoppingCart, Use.MONEY)
private val BILL = AddItem(AddKind.BILL, "Bill", "Rent, electricity, subscriptions", Icons.Outlined.Receipt, Use.MONEY)
private val INCOME = AddItem(AddKind.INCOME, "Income", "Salary, business, gifts, refunds", Icons.Outlined.Payments, Use.INCOME)
private val RECEIVED = AddItem(AddKind.RECEIVED, "Received money", "One-time money from anyone", Icons.Outlined.CardGiftcard)
private val SUB = AddItem(AddKind.SUB, "Subscription", "Streaming, mobile, gym", Icons.Outlined.Subscriptions)

/** What is added most often first. No more than eight: a kind of one of them is a choice inside its form ([MoneyKinds.kt]). */
internal val ITEMS = listOf(
    AddItem(AddKind.TASK, "Task", "Chores, calls, errands", Icons.Outlined.CheckBox),
    AddItem(AddKind.HABIT, "Habit", "Walking, reading, water", Icons.Outlined.CheckCircle, Use.HABITS),
    AddItem(AddKind.GOAL, "Goal", "What you work towards", Icons.Outlined.Flag, Use.GOALS),
    AddItem(AddKind.RENEWAL, "Renewal", "Insurance, licence, passport", Icons.Outlined.Autorenew, Use.RENEWALS),
    AddItem(AddKind.ASSET, "Asset", "Bike, car, AC, purifier", Icons.Outlined.Inventory2, Use.ASSETS),
)

/** The same in the app Money: what moves money, each one tap away. */
internal val MONEY_ITEMS = listOf(
    EXPENSE, BILL, INCOME,
    AddItem(AddKind.TRANSFER, "Transfer", "Between your own accounts", Icons.Outlined.SwapHoriz, Use.ACCOUNTS),
    AddItem(AddKind.BUDGET, "Budget", "A limit for a week or month", Icons.Outlined.DonutLarge, Use.BUDGETS),
    AddItem(AddKind.ACCOUNT, "Account", "Wallet, bank or card", Icons.Outlined.AccountBalance, Use.ACCOUNTS),
)

/** Not in the menu, but found by the search: they stand inside Bill and Income. */
internal val MONEY_INSIDE_ITEMS = listOf(RECEIVED, SUB)

/** The same in Lifora: they stand inside New task, Tasks and Goals. */
internal val INSIDE = listOf(
    AddItem(AddKind.TEMPLATE, "From template", "Packing, cleaning, a checklist", Icons.Outlined.ContentCopy),
    AddItem(AddKind.IMPORT, "Import schedule", "CSV or Excel study plan", Icons.Outlined.UploadFile),
    AddItem(AddKind.WISH, "Bucket list item", "What you want to do one day", Icons.Outlined.Flag, Use.GOALS),
    AddItem(AddKind.TOP_LIST, "Top list", "Top 5 books, places, priorities", Icons.Outlined.FormatListNumbered, Use.GOALS),
)

/**
 * The "Add new" sheet: a box to type it in plain words, then the things you can add. [money] shows only the money ones. [onPick] opens one;
 * [onQuick] gets the typed text.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMenu(onPick: (AddKind) -> Unit, onQuick: (String) -> Unit, onClose: () -> Unit, money: Boolean = false) {
    val wide = screen().screenWidthDp >= WIDE_DP
    when {
        LocalInlineSheets.current -> Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter) {
            GlassPanel(Modifier.widthIn(max = 560.dp).fillMaxWidth()) { AddMenuBody(onPick, onQuick, onClose, money) }
        }
        wide -> GlassDialog(onClose, Modifier.widthIn(max = 560.dp).fillMaxWidth(0.92f).heightIn(max = (screen().screenHeightDp * 0.9f).dp)) { AddMenuBody(onPick, onQuick, onClose, money) }
        else -> GlassSheet(onClose, dragHandle = null, fullHeight = true) { AddMenuBody(onPick, onQuick, onClose, money) }
    }
}

@Composable
internal fun AddMenuBody(onPick: (AddKind) -> Unit, onQuick: (String) -> Unit, onClose: () -> Unit, money: Boolean = false) {
    var text by remember { mutableStateOf("") }
    fun submit() { val v = text.trim(); if (v.isNotEmpty()) onQuick(v) }
    Column(Modifier.fillMaxWidth()) {
        SheetHeader(if (money) "Add to Money" else "Add new", onClose)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = Space.sm)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                LTextField(
                    text, { text = it }, Modifier.weight(1f).typeAtOnce(), placeholder = if (money) "Petrol 500" else "Call the bank tomorrow", description = "Type it", pill = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                if (text.isNotBlank()) GlassIconButton(Icons.Outlined.ArrowUpward, "Add", { submit() }, primary = true) else VoiceButton(money, onOpen = onClose)
            }
            // one tile per row on very small screens and with large text, so no name breaks inside a word
            val cfg = screen()
            val settings = appState().settings
            for (pair in (if (money) MONEY_ITEMS else ITEMS).filter { it.use == null || Uses.used(settings, it.use) }.chunked(if (cfg.fontScale > 1.2f || cfg.screenWidthDp < 340) 1 else 2)) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 5.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (it in pair) AddTile(it, Modifier.weight(1f).fillMaxHeight()) { onPick(it.kind) }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(Space.sm))
    }
}

/** One thing to add: icon, name and what it is for, on a glass tile. */
@Composable
private fun AddTile(item: AddItem, modifier: Modifier, onClick: () -> Unit) {
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        modifier.swell(press, .03f).heightIn(min = if (IS_COMPUTER) 52.dp else 64.dp).glass(Lc, Corners.Box, Lc.field)
            .clickable(interactionSource = press, indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = if (IS_COMPUTER) 6.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Icon(item.icon, null, Modifier.size(22.dp), tint = Lc.ink)
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.labelLarge)
            Text(item.sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
        }
    }
}
