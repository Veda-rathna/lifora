package com.lifora.app.ui.add

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import com.lifora.app.notify.OpenLinks
import com.lifora.app.ui.voice.MicButton
import com.lifora.app.ui.voice.MicStatus
import com.lifora.app.ui.voice.rememberMic
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LTextField
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.WIDE_DP
import com.lifora.app.ui.shell.AddKind
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

private class AddItem(val kind: AddKind, val title: String, val sub: String, val icon: ImageVector)

private val ITEMS = listOf(
    AddItem(AddKind.EXPENSE, "Expense", "Groceries, fuel, shopping", Icons.Outlined.Receipt),
    AddItem(AddKind.INCOME, "Income", "Salary, rent, business", Icons.Outlined.Payments),
    AddItem(AddKind.RECEIVED, "Received money", "One-time money from anyone", Icons.Outlined.CardGiftcard),
    AddItem(AddKind.TASK, "Task or bill", "Rent, bills, chores", Icons.Outlined.CheckBox),
    AddItem(AddKind.ASSET, "Asset and maintenance", "Service by km or date", Icons.Outlined.Inventory2),
    AddItem(AddKind.SUB, "Subscription", "Streaming, mobile, gym", Icons.Outlined.Subscriptions),
    AddItem(AddKind.IMPORT, "Import schedule (CSV / Excel)", "CSV or Excel study plan", Icons.Outlined.UploadFile),
    AddItem(AddKind.TEMPLATE, "Task from template", "Month-end bills, packing", Icons.Outlined.ContentCopy),
)

/**
 * The "Add new" sheet: a box to type it in plain words, then the 8 things you can add. [onPick] opens one;
 * [onQuick] gets the typed text.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMenu(onPick: (AddKind) -> Unit, onQuick: (String) -> Unit, onClose: () -> Unit) {
    when {
        LocalInlineSheets.current -> Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = if (LocalConfiguration.current.screenWidthDp >= WIDE_DP) Alignment.Center else Alignment.BottomCenter) {
            Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth(), color = Lc.panel, contentColor = Lc.ink, shape = MaterialTheme.shapes.extraLarge) { AddMenuBody(onPick, onQuick, onClose) }
        }
        LocalConfiguration.current.screenWidthDp >= WIDE_DP -> Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth(0.92f).heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.9f).dp), shape = RoundedCornerShape(24.dp), color = Lc.panel, contentColor = Lc.ink) {
                AddMenuBody(onPick, onQuick, onClose)
            }
        }
        else -> ModalBottomSheet(
            onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Lc.panel, contentColor = Lc.ink,
            dragHandle = null, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        ) { AddMenuBody(onPick, onQuick, onClose) }
    }
}

@Composable
internal fun AddMenuBody(onPick: (AddKind) -> Unit, onQuick: (String) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    fun submit() { val v = text.trim(); if (v.isNotEmpty()) onQuick(v) }
    // ?action=quick&voice=1 starts the mic by itself, once
    val shell = com.lifora.app.ui.shell.LocalApp.current
    val autoVoice = remember {
        val fromLink = shell.quickStart?.voice == true
        shell.quickStart = null
        (OpenLinks.voiceStart || fromLink).also { OpenLinks.voiceStart = false }
    }
    val mic = rememberMic(onText = { text = it }, autoStart = autoVoice)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.xs).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Add new", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(vertical = Space.sm).semantics { heading() })
            IconButton(onClick = onClose, Modifier.size(Space.tap)) { Icon(Icons.Outlined.Close, contentDescription = "Close") }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = Space.sm)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                LTextField(
                    text, { text = it }, Modifier.weight(1f), placeholder = "e.g. Pay rent 15k on 5th every month", description = "Type it", pill = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                MicButton(mic)
                PrimaryButton("Add", { submit() }, enabled = text.isNotBlank())
            }
            MicStatus(mic, Modifier.padding(horizontal = Space.lg))
            for (it in ITEMS) Row(
                Modifier.fillMaxWidth().heightIn(min = Space.row).clickable(role = Role.Button) { onPick(it.kind) }.padding(horizontal = Space.lg, vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Icon(it.icon, null, tint = Lc.muted)
                Column(Modifier.weight(1f)) {
                    Text(it.title, style = MaterialTheme.typography.bodyLarge)
                    Text(it.sub, style = MaterialTheme.typography.bodySmall, color = Lc.muted)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Lc.line))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.lg, vertical = Space.sm), horizontalArrangement = Arrangement.End) {
            GhostButton("Cancel", onClose)
        }
    }
}
