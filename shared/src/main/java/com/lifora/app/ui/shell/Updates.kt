package com.lifora.app.ui.shell

import com.lifora.app.domain.APP
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lifora.app.data.ApiError
import com.lifora.app.data.NewVersion
import com.lifora.app.data.Releases
import com.lifora.app.data.UpdateStopped
import com.lifora.app.platform.APP_VERSION
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.Updater
import com.lifora.app.platform.platformContext
import com.lifora.app.platform.screen
import com.lifora.app.ui.components.ExplainDialog
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.tight
import com.lifora.app.ui.theme.Corners
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * New versions of Lifora: looks for one by itself, and one press on "Update" downloads, checks and installs it. What each system allows is in
 * platform/Updater.kt of each app (docs/UPDATES.md). Lives as long as the program, because a download goes on while pages come and go.
 */
object Updates {
    enum class Step { READY, LOADING, WAITING, INSTALLING }

    /** The newer version, once one was found. */
    var found by mutableStateOf<NewVersion?>(null)
    var step by mutableStateOf(Step.READY)
    var percent by mutableIntStateOf(0)
    var looking by mutableStateOf(false)
    /** GitHub was asked and has nothing newer. */
    var newest by mutableStateOf(false)
    /** Something the person should know now; [UpdateHost] shows it as a message. */
    var said by mutableStateOf<String?>(null)
    /** The box that explains what this device needs before, or instead of, installing by itself. */
    var asking by mutableStateOf(false)
    /** Forms on the screen: Lifora does not close while somebody is typing in one. */
    var forms by mutableIntStateOf(0)
    /** False in tests: GitHub is not asked. */
    var asks = true
    /** Where new versions are looked for; tests ask a server of their own. */
    internal var releases: () -> Releases = { Releases(Updater.feed) }
    /** More that would be lost if Lifora closed now. */
    internal var unsaved: () -> Boolean = { false }

    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
    private var work: Job? = null

    /** The person can stop Lifora from asking by itself; "Check" in Settings still does. */
    fun auto(prefs: UiPrefs) = prefs.get(AUTO) != "0"
    fun setAuto(prefs: UiPrefs, on: Boolean) = prefs.set(AUTO, if (on) null else "0")

    /** Whether test versions are offered too. Off until the person switches it on, and for this device only. */
    fun tests(prefs: UiPrefs) = prefs.get(TESTS) == "1"

    /** The switch in Settings. On looks for one at once; off forgets the one that was offered, also when it is on its way. What is installed stays until a newer official version. */
    fun setTests(prefs: UiPrefs, on: Boolean) {
        prefs.set(TESTS, if (on) "1" else null)
        newest = false
        if (!on && found?.test == true && step != Step.INSTALLING) { work?.cancel(); prefs.set(WANTED, null); asking = false; step = Step.READY; found = null }
        if (asks && (on || auto(prefs))) scope.launch { look(prefs, aloud = on) }
    }

    /** Asks GitHub; false when there was no answer. Says nothing about that, unless the person asked for it ([aloud]). */
    suspend fun look(prefs: UiPrefs, aloud: Boolean = false): Boolean {
        if (looking || step != Step.READY) return true
        looking = true
        try {
            // once more when the switch for test versions was moved meanwhile
            do { val tests = tests(prefs); val v = releases().newer(Updater.TAGS, APP_VERSION, tests, Updater::file); val still = tests == tests(prefs); if (still) found = v } while (!still)
            newest = found == null
            return true
        } catch (e: ApiError) { if (aloud) said = e.message }
        // an answer in another form than expected: better no update than a broken app
        catch (e: IllegalArgumentException) { if (aloud) said = "GitHub did not answer. Try again later." }
        finally { looking = false }
        return false
    }

    /** "Update" was pressed. */
    fun press(ctx: PlatformContext) {
        val v = found ?: return
        when {
            step == Step.WAITING -> said = WAITS
            step != Step.READY -> {}
            // a test version is never installed without a word about the risk
            Updater.canInstall(ctx, v) && !v.test -> start(ctx, v)
            else -> asking = true
        }
    }

    /** What the box says: the risk of a test version, what this device needs first, or both. */
    internal fun ask(ctx: PlatformContext, v: NewVersion): UpdateAsk {
        val needs = if (Updater.canInstall(ctx, v)) null else Updater.ask(v)
        return if (!v.test) needs ?: Updater.ask(v) else UpdateAsk("$APP ${v.version} is a test version", listOfNotNull(RISK, needs?.body).joinToString("\n\n"), needs?.ok ?: "Update")
    }

    /** The box was answered with yes: the installation, the page of the system, or the one to download from. */
    internal fun goOn(ctx: PlatformContext) {
        asking = false
        val v = found ?: return
        if (Updater.canInstall(ctx, v)) return start(ctx, v)
        if (v.file != null) UiPrefs(ctx).set(WANTED, v.version)
        Updater.goOn(ctx, v)
    }

    /** Back from the system's page: goes on by itself when Lifora may install now. */
    internal fun back(ctx: PlatformContext) {
        val v = found ?: return
        if (step == Step.READY && UiPrefs(ctx).get(WANTED) == v.version && Updater.canInstall(ctx, v)) start(ctx, v)
        // the system's question was left without an answer
        else if (step == Step.INSTALLING) scope.launch { delay(30_000); if (step == Step.INSTALLING) { work?.cancel(); step = Step.READY } }
    }

    private fun start(ctx: PlatformContext, v: NewVersion) {
        val prefs = UiPrefs(ctx)
        prefs.set(WANTED, null)
        percent = 0; step = Step.LOADING
        work = scope.launch {
            try {
                Updater.install(ctx, v, onPercent = { percent = it }) {
                    if (forms > 0 || unsaved()) { step = Step.WAITING; said = WAITS; snapshotFlow { forms > 0 || unsaved() }.first { !it }; delay(700) }
                    prefs.set(WENT, v.version)
                    step = Step.INSTALLING
                }
            } catch (e: UpdateStopped) { prefs.set(WENT, null); step = Step.READY; said = e.message }
        }
    }

    /** At the start: what became of the update this program was closed for. */
    internal fun arrived(ctx: PlatformContext) {
        val prefs = UiPrefs(ctx)
        val went = prefs.get(WENT) ?: return
        prefs.set(WENT, null)
        if (went == APP_VERSION) {
            // the release notes say it better, where they come up
            if (WhatsNew.due(prefs).isEmpty()) said = "$APP is now version $went"
            Updater.clean(ctx)
        } else said = "The update was not installed. Press Update to try again."
    }

    private const val AUTO = "update.auto"
    private const val TESTS = "update.tests"
    /** The version to go on with once the system allows it. Kept, because Android may end the app when it is given the permission. */
    private const val WANTED = "update.wanted"
    /** The version Lifora closed for. */
    const val WENT = "update.went"
    private const val RISK = "It has new things that are still being tried, so something may go wrong. Make a backup first, in Settings > Backup and export. You cannot simply go back: it stays until the next official version."
    private const val WAITS = "The update is ready. It is installed as soon as you save or close what you are writing."
}

/** Looks for new versions while Lifora runs, and draws the messages and the box. */
@Composable
fun UpdateHost() {
    val app = LocalApp.current
    if (!app.inApp || !Updater.on) return
    val ctx = platformContext
    DisposableEffect(app) { Updates.unsaved = { app.noteDrafts.isNotEmpty() || app.add != null }; onDispose { Updates.unsaved = { false } } }
    LaunchedEffect(app) {
        Updates.arrived(ctx)
        // the pages come first
        delay(4_000)
        while (true) {
            val asked = Updates.asks && Updates.auto(app.prefs) && Updates.look(app.prefs)
            if (asked) Updates.back(ctx)
            delay(if (asked) EVERY_MS else AGAIN_MS)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { Updates.back(ctx) }
    LaunchedEffect(Updates.said) { Updates.said?.let { Updates.said = null; app.toast(it) } }
    val v = Updates.found
    if (Updates.asking && v != null) Updates.ask(ctx, v).let { ExplainDialog(it.title, it.body, it.ok, "Not now", { Updates.goOn(ctx) }, { Updates.asking = false }) }
}

private const val EVERY_MS = 6 * 60 * 60_000L
/** Without an answer (no connection), or while it is switched off. */
private const val AGAIN_MS = 10 * 60_000L

/** What the box of [Updates.asking] says. */
class UpdateAsk(val title: String, val body: String, val ok: String)

private fun megabytes(n: Long) = "${maxOf(1, (n + 500_000) / 1_000_000)} MB"
private fun words(v: NewVersion) = when (Updates.step) { Updates.Step.READY -> "Update"; Updates.Step.LOADING -> "${Updates.percent} %"; Updates.Step.WAITING -> "Ready"; Updates.Step.INSTALLING -> "Installing" }
/** For the mouse resting on the button, and for the screen reader. */
fun updateName(v: NewVersion) = when (Updates.step) {
    Updates.Step.READY -> "Update to $APP ${v.version}" + (if (v.test) ", a test version" else "") + (v.file?.let { " (${megabytes(it.size)})" } ?: "")
    Updates.Step.LOADING -> "Downloading $APP ${v.version}, ${Updates.percent} %"
    Updates.Step.WAITING -> "$APP ${v.version} is ready, and waits for what you are writing"
    Updates.Step.INSTALLING -> "Installing $APP ${v.version}"
}

/** "Update": the one bright button in its corner, there only while a newer version waits. [height] is what is seen; the finger gets [touch]. */
@Composable
fun UpdatePill(v: NewVersion, height: Dp, touch: Dp = height, modifier: Modifier = Modifier) {
    val ctx = platformContext
    val name = updateName(v)
    Box(modifier.heightIn(min = touch).clip(Corners.Pill).clickable(role = Role.Button) { Updates.press(ctx) }.semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
        Box(Modifier.heightIn(min = height).widthIn(min = 64.dp).clip(Corners.Pill).background(Lc.accent).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(words(v), Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelMedium, color = Lc.onAccent, maxLines = 1, softWrap = false)
        }
    }
}

/** The same in the header of the phone's Home. Beside large words and on the narrowest phones there is only room for its sign. */
@Composable
fun HeaderUpdate() {
    val v = Updates.found ?: return
    val ctx = platformContext
    if (tight() || screen().screenWidthDp < 340) GlassIconButton(Icons.Outlined.Download, updateName(v), { Updates.press(ctx) }, primary = true)
    else UpdatePill(v, 32.dp, Space.tap, Modifier.padding(end = 4.dp))
}
