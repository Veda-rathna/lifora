package com.lifora.app.ui.together

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import com.lifora.app.data.ApiError
import com.lifora.app.data.TogetherSync
import com.lifora.app.domain.Offline
import com.lifora.app.domain.SocialLink
import com.lifora.app.domain.Together
import com.lifora.app.model.State
import com.lifora.app.model.TogetherLink
import com.lifora.app.platform.DEVICE
import com.lifora.app.ui.components.CardTitle
import com.lifora.app.ui.components.CheckRow
import com.lifora.app.ui.components.FormSheet
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.SecondaryButton
import com.lifora.app.ui.components.ToggleRow
import com.lifora.app.ui.settings.ActionRow
import com.lifora.app.ui.settings.BtnRow
import com.lifora.app.ui.settings.SBlock
import com.lifora.app.ui.settings.SCard
import com.lifora.app.ui.settings.SHead
import com.lifora.app.ui.settings.SNote
import com.lifora.app.ui.settings.SwitchRow
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.launch

/** Settings > Social Link: says what would be shared and connects; when connected, how it is going, what is shared, and how to end it. */
@Composable
internal fun TogetherSettings() {
    val app = LocalApp.current
    val sync = app.session.together ?: return
    val state by app.store.state.collectAsState()
    val status by sync.status.collectAsState()
    val link = Together.link(state)
    var busy by remember { mutableStateOf(false) }

    /** Runs something the person asked for and says how it ended. */
    fun go(what: suspend () -> String?) {
        if (busy) return
        busy = true
        app.scope.launch {
            val said = try { what() } catch (e: ApiError) { if (e.status == ApiError.CANCELLED) "Social Link was not connected." else e.message.orEmpty() } finally { busy = false }
            if (said != null) app.toast(said)
        }
    }
    val late = state.together.any { it.ending == true }
    if (link == null) Off(busy, if (late && !busy) status else null, ::go) else On(link, status, state, busy, ::go)
}

@Composable
private fun Off(busy: Boolean, late: TogetherSync.Status?, go: (suspend () -> String?) -> Unit) {
    val app = LocalApp.current
    val sync = app.session.together ?: return
    var people by rememberSaveable { mutableStateOf(true) }
    var tasks by rememberSaveable { mutableStateOf(true) }
    var money by rememberSaveable { mutableStateOf(true) }
    val share = TogetherSync.Share(people, tasks, money)
    val files = app.sharedFiles
    if (late != null) SCard {
        Said("The shared file is not empty yet", "Lifora stopped sharing, but what it shared last is still in its file in your Google Drive. It empties it as soon as it can.", true) {
            SecondaryButton(if (late.step == TogetherSync.Step.SIGN_IN) "Allow" else "Try again", {
                go { if (late.step == TogetherSync.Step.SIGN_IN) { app.needDrive(); app.allowShared(emptyList()) }; sync.retry(); "The shared file is empty" }
            })
        }
    }
    SCard {
        Said(
            "Use Lifora with Social Link",
            if (files.isEmpty()) "See birthdays from Social Link here, and your tasks and money with people there. The two apps share two small files in a folder of your own Google Drive, which you can see there. There is no server."
            else "Go on only if you just started this in Social Link. Google asks which files Lifora may open: pick the two that Social Link made in your own Drive.",
            button = {
            PrimaryButton(if (busy) "Please wait" else if (files.isEmpty()) "Allow" else "Pick the two files", {
                go {
                    if (files.isNotEmpty()) { app.needDrive(); sync.join(app.allowShared(files), share); app.sharedFiles = emptyList() }
                    else {
                        app.needDrive()
                        try { sync.start(share) } catch (e: ApiError) { if (e.status != ApiError.SIGN_IN) throw e; app.allowShared(emptyList()); sync.start(share) }
                    }
                    "Lifora is ready. Say yes in Social Link too."
                }
            }, enabled = !busy)
            },
        )
    }
    SHead("What Lifora shares")
    SCard { Shares(people, tasks, money, { people = it }, { tasks = it }, { money = it }) }
    SNote("Never shared: hidden tasks, tasks without one of these people, notes about a person, accounts, budgets and everything else in Lifora.")
    SNote("Social Link shares names, birthdays, reminders and events. Only Social Link reminds you of those; Lifora just shows them.")
    if (Together.test) {
        SHead("Try it first")
        SCard { ActionRow("Use a pretend Social Link", { go { sync.start(share, pretending = true); "Connected with made-up people" } }, desc = "Made-up people on this $DEVICE only. Nothing goes to Google.") }
    }
}

@Composable
private fun On(link: TogetherLink, status: TogetherSync.Status, state: State, busy: Boolean, go: (suspend () -> String?) -> Unit) {
    val app = LocalApp.current
    val web = LocalUriHandler.current
    val sync = app.session.together ?: return
    val file = socialLink()
    val pretend = TogetherSync.pretending(state)
    var leaving by remember { mutableStateOf(false) }
    val trouble = status.step != TogetherSync.Step.IDLE && status.step != TogetherSync.Step.WORKING
    val said = when {
        status.step == TogetherSync.Step.SIGN_IN -> "Google needs your permission again on this $DEVICE."
        status.step == TogetherSync.Step.LOST && pretend -> "The pretend Social Link is on another device. Disconnect it to connect this one."
        status.step == TogetherSync.Step.LOST -> "${status.problem ?: "A shared file is gone."} What came from Social Link stays as it was. Disconnect below, then connect again."
        trouble -> status.problem.orEmpty()
        file == null -> "Lifora is ready. Now say yes in Social Link too."
        pretend -> "A pretend Social Link with made-up people, on this $DEVICE only."
        else -> "Looked ${Offline.agoText(status.at ?: link.at, System.currentTimeMillis())}. ${Offline.plural(file.people.orEmpty().size, "person", "people")} there."
    }
    SCard {
        val again = trouble && status.step != TogetherSync.Step.LOST
        Said("Connected with Social Link", said, trouble, if (!again && pretend) null else ({
            if (again) PrimaryButton(if (busy) "Please wait" else if (status.step == TogetherSync.Step.SIGN_IN) "Allow" else "Try again", {
                go {
                    if (status.step == TogetherSync.Step.SIGN_IN) { app.needDrive(); app.allowShared(emptyList()) }
                    sync.retry(); "Up to date"
                }
            }, enabled = !busy)
            else SecondaryButton("Open Social Link", { app.openSocialLink("connect?files=${link.mine},${link.theirs}", web::openUri) })
        }))
    }
    SamePeople(file, state)
    SHead("What Lifora shares")
    fun set(f: (TogetherLink) -> TogetherLink) = app.update { s -> s.copy(together = s.together.map { if (it.id == link.id) f(it) else it }) }
    SCard { Shares(link.people, link.tasks, link.money, { v -> set { it.copy(people = v) } }, { v -> set { it.copy(tasks = v) } }, { v -> set { it.copy(money = v) } }) }
    SNote("Hidden tasks, tasks without one of these people and notes about a person are never shared.")
    if (pretend) {
        SHead("Play Social Link")
        SCard {
            ActionRow("Tick a shared task there", { go { if (sync.play { tick() }) "Ticked there, done here" else "Add a task with one of its people first" } }, desc = "The first open task with a person")
            ActionRow("Match a name there", { go { if (sync.play { match() }) "Matched there" else "No name is waiting" } }, desc = "The first name from Money owed or a trip")
            ActionRow("End it there", { go { sync.play { off(); true }; null } }, desc = "As if it was disconnected in Social Link")
        }
    }
    Spacer(Modifier.height(Space.md))
    SCard { ActionRow("Disconnect", { leaving = true }, desc = "Lifora empties its file and stops sharing", danger = true) }
    if (leaving) Leave({ leaving = false }) { forget -> leaving = false; go { if (sync.disconnect(forget)) "Disconnected from Social Link" else null } }
}

/** Who has the same name here and there. Offered ticked; nothing is tied before the person says so. */
@Composable
private fun SamePeople(file: SocialLink?, state: State) {
    val app = LocalApp.current
    val people = file?.people ?: return
    val same = remember(people, state.people, state.groups) { Together.names(state).let { all -> all.mapNotNull { n -> Together.exact(n.name, people, all.map { it.name })?.let { n to it } } } }
    if (same.isEmpty()) return
    var no by remember { mutableStateOf(emptySet<String>()) }
    val yes = same.filter { it.first.key !in no }
    SHead("The same person?")
    SCard {
        SBlock {
            Column { for ((n, p) in same) CheckRow(n.name, n.key !in no, { on -> no = if (on) no - n.key else no + n.key }, sub = (if (n.from == "trip") "From a trip" else "From Money owed") + ", like ${p.name} in Social Link") }
            BtnRow { PrimaryButton(if (yes.size == 1) "Match 1 person" else "Match ${yes.size} people", {
                app.update { s -> yes.fold(s) { st, (n, p) -> Together.match(st, n.key, p.id) ?: st } }
                app.toast(if (yes.size == 1) "Matched" else "${yes.size} people matched")
            }, enabled = yes.isNotEmpty()) }
        }
    }
    SNote("Match others when you edit a person in Money owed.")
}

@Composable
private fun Shares(people: Boolean, tasks: Boolean, money: Boolean, onPeople: (Boolean) -> Unit, onTasks: (Boolean) -> Unit, onMoney: (Boolean) -> Unit) {
    SwitchRow("People", people, onPeople, desc = "Names from Money owed and trips, to find the same person")
    SwitchRow("Tasks", tasks, onTasks, desc = "Only those with a person from Social Link")
    SwitchRow("Money owed", money, onMoney, desc = "Names, what is open and the last five entries with their notes")
}

@Composable
private fun Said(title: String, text: String, trouble: Boolean = false, button: (@Composable () -> Unit)?) = SBlock {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        CardTitle(title)
        Text(text, style = MaterialTheme.typography.bodySmall, color = if (trouble) Lc.warn else Lc.muted)
    }
    if (button != null) BtnRow { button() }
}

@Composable
private fun Leave(onClose: () -> Unit, onYes: (forget: Boolean) -> Unit) {
    var forget by remember { mutableStateOf(false) }
    FormSheet("Disconnect Social Link?", onClose, "Disconnect", { onYes(forget) }) {
        Text("Birthdays, reminders and events from Social Link leave Lifora. Your own tasks and money stay. The folder stays in your Google Drive, without your data; you can delete it there.", style = MaterialTheme.typography.bodyMedium)
        ToggleRow("Remove its people from my entries", forget, { forget = it }, sub = "From tasks, Money owed and trips. The entries stay.")
    }
}

/** The offer among the first questions. */
@Composable
internal fun SocialOffer(on: Boolean, onChange: (Boolean) -> Unit) = SCard {
    SBlock { ToggleRow("I use Social Link", on, onChange, sub = "After this, Lifora opens the page where you connect the two. Nothing is shared before you allow it there.") }
}
