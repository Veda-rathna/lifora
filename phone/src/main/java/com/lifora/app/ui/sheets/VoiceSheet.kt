package com.lifora.app.ui.sheets

import com.lifora.app.domain.Edition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.lifora.app.domain.Accounts
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Heard
import com.lifora.app.domain.Ids
import com.lifora.app.domain.MoneyTalk
import com.lifora.app.domain.Parsed
import com.lifora.app.domain.Quick
import com.lifora.app.domain.TalkKind
import com.lifora.app.domain.money
import com.lifora.app.ui.add.AccountField
import com.lifora.app.ui.add.CategoryField
import com.lifora.app.ui.add.Grid2
import com.lifora.app.ui.components.AmountField
import com.lifora.app.ui.components.DateField
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.ListRow
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.Segmented
import com.lifora.app.ui.components.SelectField
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.shell.appState
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.voice.MicButton
import com.lifora.app.ui.voice.MicStatus
import com.lifora.app.ui.voice.SpeechHelp
import com.lifora.app.ui.voice.rememberMic

private val EXAMPLES_EN = listOf("Petrol 500 and milk 60", "Lent Kumar 2,000", "Withdrew 5,000 from the ATM", "Salary 45,000 credited")
private val LIFE_EN = listOf("Call the plumber tomorrow at 4", "Gym at 6 every morning", "Water the plants every Sunday")
private val LIFE_TA = listOf("நாளைக்கு டாக்டரை பார்க்கணும்", "நாளைக்கு கரண்ட் பில் கட்டணும்")
private val EXAMPLES_TA = listOf("பெட்ரோல் 500, பால் 60", "குமாருக்கு 2000 கடன் கொடுத்தேன்", "சம்பளம் 45000 வந்தது")

private fun iconOf(k: TalkKind) = when (k) {
    TalkKind.EXPENSE -> Icons.Outlined.Receipt; TalkKind.INCOME -> Icons.Outlined.Payments; TalkKind.RECEIVED -> Icons.Outlined.CardGiftcard
    TalkKind.TRANSFER -> Icons.Outlined.SwapHoriz; TalkKind.SAVING -> Icons.Outlined.Savings; else -> Icons.Outlined.People
}

/** One line of the list. [id] is the id it is saved under. */
private data class Line(val id: String, val heard: Heard)

/**
 * Speak to add: listens at once, shows what it understood as a list, one Save for all of it. A row opens to be corrected, the words can be
 * typed over, and the mic adds more. [money]: opened on a money page, so every sentence is a money entry. [startText] is for tests and pictures.
 */
@Composable
fun VoiceSheet(money: Boolean, onClose: () -> Unit, startText: String = "", listen: Boolean = true) {
    val app = LocalApp.current
    val state = appState()
    val ref = Dates.today()
    /** entries that no longer change with the words */
    var kept by remember { mutableStateOf(listOf<Line>()) }
    var said by remember { mutableStateOf(startText) }
    /** what was said before the mic was tapped again, when that was not a whole entry yet */
    var before by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    // the same row keeps its id while the words still change
    val ids = remember { mutableListOf<String>() }
    val live = remember(said, state, ref) {
        MoneyTalk.read(said, ref, state, money).mapIndexed { i, h -> while (ids.size <= i) ids += Ids.uid(); Line(ids[i], h) }
    }
    fun keep() { kept = kept + live; said = ""; before = ""; ids.clear() }

    val help = remember {
        SpeechHelp(
            hints = { MoneyTalk.hints(app.seen) },
            enough = { MoneyTalk.complete("$before $it", Dates.today(), app.seen, money) },
            best = { l, done -> MoneyTalk.best(l, "$before $done", Dates.today(), app.seen, money) },
        )
    }
    val mic = rememberMic(
        onText = { said = "$before $it".trim() },
        onStart = { if (live.isNotEmpty() && live.all { MoneyTalk.missing(it.heard, app.seen) == null }) keep() else before = said },
        help = help, autoStart = listen,
    )
    /** Something is corrected by hand: what was heard stays as it is from now on. */
    fun change(id: String, to: Heard?) {
        mic.cancel()
        if (live.any { it.id == id }) keep()
        kept = if (to == null) kept.filter { it.id != id } else kept.map { if (it.id == id) it.copy(heard = to) else it }
    }

    val lines = kept + live
    val ready = lines.isNotEmpty() && lines.all { MoneyTalk.missing(it.heard, state) == null }
    fun save() {
        if (!ready) return
        mic.cancel()
        app.update { st -> lines.foldRight(st) { l, s -> when (val h = l.heard) { is Heard.Money -> MoneyTalk.add(s, h, l.id, ref); is Heard.Other -> quickPut(s, h.parsed, l.id, ref) } } }
        val one = lines.singleOrNull()?.heard
        app.toast(if (one == null) "Added ${lines.size} entries" else "Added: " + titleOf(one, state)) { app.update { st -> lines.fold(st) { s, l -> MoneyTalk.remove(s, l.id) } } }
        onClose()
    }

    // the mic stays in reach however long the list gets
    SheetFrame("Add by voice", onClose, footer = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            MicButton(mic)
            MicStatus(mic, if (lines.isEmpty()) "Tap to speak" else "Tap to add more", Modifier.weight(1f))
            PrimaryButton(if (lines.size > 1) "Save ${lines.size}" else "Save", { save() }, Modifier.semantics { if (lines.size > 1) contentDescription = "Save ${lines.size} entries" }, enabled = ready)
        }
    }) {
        if (lines.isEmpty()) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(if (Edition.money) "Say it in your own words, one or more at a time:" else "Say it in your own words:", style = MaterialTheme.typography.bodyMedium, color = Lc.muted)
            for (x in if (state.settings.voiceLang == "ta-IN") (if (Edition.money) EXAMPLES_TA else LIFE_TA) else if (Edition.money) EXAMPLES_EN else LIFE_EN) Text(x, style = MaterialTheme.typography.bodyLarge)
        } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            for (l in lines) key(l.id) {
                LineRow(l.heard, open == l.id, { mic.cancel(); if (live.any { it.id == l.id }) keep(); open = if (open == l.id) null else l.id }, { change(l.id, null) }, money, { change(l.id, it) }) {
                    openFull(app, it); onClose()
                }
            }
        }
        LTextField(said, { mic.cancel(); before = ""; said = it }, Modifier.fillMaxWidth(), placeholder = "Or type it", description = "What you said", singleLine = false)
        Segmented(listOf("en-IN" to "English", "ta-IN" to "தமிழ்"), state.settings.voiceLang ?: "en-IN", { v ->
            val on = mic.listening
            mic.cancel()
            app.update { it.copy(settings = it.settings.copy(voiceLang = v)) }
            if (on) mic.start()
        })
    }
}

private fun titleOf(h: Heard, st: com.lifora.app.model.State): String = when (h) { is Heard.Money -> MoneyTalk.title(h, st); is Heard.Other -> quickTitle(h.parsed) }

/** One entry: what it was read as. A tap opens its fields. */
@Composable
private fun LineRow(h: Heard, open: Boolean, onOpen: () -> Unit, onRemove: () -> Unit, money: Boolean, onChange: (Heard) -> Unit, onFull: (Parsed) -> Unit) {
    val state = appState()
    val cur = state.settings.money
    val missing = MoneyTalk.missing(h, state)
    val title = titleOf(h, state).ifBlank { "No name" }
    val amount = when (h) { is Heard.Money -> h.amount; is Heard.Other -> (h.parsed as? Parsed.Bill)?.amount ?: 0.0 }
    ListRow(
        title, Modifier.semantics { stateDescription = if (open) "Open" else "Closed" },
        meta = missing ?: when (h) {
            is Heard.Money -> MoneyTalk.meta(h, state, Dates.today())
            is Heard.Other -> listOfNotNull(Quick.KIND_LABEL[h.parsed.kind], dueOf(h.parsed), repeatOf(h.parsed)).joinToString(" \u00B7 ")
        },
        metaColor = if (missing != null) Lc.warn else androidx.compose.ui.graphics.Color.Unspecified, onClick = onOpen,
        leading = { Icon(if (h is Heard.Money) iconOf(h.kind) else quickIcon((h as Heard.Other).parsed.kind), null, Modifier.size(20.dp), tint = Lc.muted) },
        amount = if (amount > 0) cur.format(amount) else null,
        amountColor = if (h is Heard.Money && (h.kind == TalkKind.INCOME || h.kind == TalkKind.RECEIVED || h.kind == TalkKind.REPAID)) Lc.ok else Lc.ink,
        trailing = { IconButton(onRemove, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Close, "Remove $title", Modifier.size(18.dp), tint = Lc.muted) } },
        below = if (!open) null else ({
            Column(Modifier.fillMaxWidth().padding(top = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                when (h) { is Heard.Money -> MoneyFields(h, money, onChange); is Heard.Other -> OtherFields(h, onChange, onFull) }
            }
        }),
    )
}

private fun dueOf(p: Parsed): String? = when (p) { is Parsed.TaskItem -> p.dueDate; is Parsed.Bill -> p.dueDate; else -> null }?.let { Dates.nice(it) }

@Composable
private fun MoneyFields(h: Heard.Money, money: Boolean, onChange: (Heard) -> Unit) {
    val state = appState()
    val kinds = TalkKind.entries.filter { (it != TalkKind.TRANSFER || Accounts.kept(state, Accounts.live(state)).size > 1) && (it != TalkKind.SAVING || state.savingsGoals.isNotEmpty()) || it == h.kind }
    SelectField(kinds.map { it.name to it.label } + (if (money) emptyList() else listOf("task" to "Task")), h.kind.name, { k ->
        onChange(if (k == "task") Heard.Other(Quick.parseEntry(h.text, Dates.today(), state, "task"), h.text) else MoneyTalk.turn(h, TalkKind.valueOf(k), state))
    }, label = "Kind")
    Grid2(
        { AmountField(h.amount.takeIf { it > 0 }, { onChange(h.copy(amount = it ?: 0.0)) }, label = "Amount", currency = state.settings.money) },
        { DateField(h.date, { if (it != null) onChange(h.copy(date = it)) }, label = "Date", max = Dates.today()) },
    )
    val accounts = Accounts.kept(state, Accounts.live(state)).map { it.id to it.name }
    @Composable fun words(label: String, hint: String = "") = LTextField(h.what, { onChange(h.copy(what = it)) }, label = label, placeholder = hint)
    when {
        h.kind == TalkKind.EXPENSE -> {
            words("Note", "e.g. Vegetables")
            CategoryField(state, h.categoryId, { onChange(h.copy(categoryId = it)) }, emptyLabel = "Other")
            AccountField(state, h.accountId, { onChange(h.copy(accountId = it)) }, "Paid from", Accounts.kept(state, Accounts.payable(state)), date = h.date)
        }
        h.kind == TalkKind.INCOME -> {
            words("Name", "e.g. Salary")
            AccountField(state, h.accountId, { onChange(h.copy(accountId = it)) }, "Into", Accounts.kept(state, Accounts.receivable(state)), "Not into an account", h.date)
        }
        h.kind == TalkKind.RECEIVED -> {
            LTextField(h.person, { onChange(h.copy(person = it)) }, label = "From", placeholder = "Anyone")
            SelectField(RECEIVED_TYPES, h.type, { onChange(h.copy(type = it)) }, label = "Type")
            AccountField(state, h.accountId, { onChange(h.copy(accountId = it)) }, "Into", Accounts.kept(state, Accounts.receivable(state)), "Not into an account", h.date)
        }
        h.kind == TalkKind.TRANSFER -> Grid2(
            { SelectField(accounts, h.accountId ?: "", { onChange(h.copy(accountId = it, toId = h.toId.takeIf { t -> t != it })) }, label = "From", placeholder = "Choose") },
            { SelectField(accounts, h.toId ?: "", { onChange(h.copy(toId = it, accountId = h.accountId.takeIf { f -> f != it })) }, label = "To", placeholder = "Choose") },
        )
        h.kind == TalkKind.SAVING -> SelectField(state.savingsGoals.map { it.id to it.name }, h.goalId ?: "", { onChange(h.copy(goalId = it)) }, label = "Savings goal", placeholder = "Choose")
        else -> {
            LTextField(h.person, { onChange(h.copy(person = it)) }, label = "Person", placeholder = "Name")
            words("Note")
        }
    }
}

@Composable
private fun OtherFields(h: Heard.Other, onChange: (Heard) -> Unit, onFull: (Parsed) -> Unit) {
    val p = h.parsed
    val alts = p.alternatives?.takeIf { p.confidence == "low" }
    if (alts != null) {
        val state = appState()
        Segmented((listOf(p.kind) + alts).map { it to (Quick.KIND_LABEL[it] ?: it) }, p.kind, { k -> onChange(Heard.Other(Quick.parseEntry(h.text, Dates.today(), state, k), h.text)) })
    }
    GhostButton("Open full form", { onFull(p) })
}
