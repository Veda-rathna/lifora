package com.lifora.app.ui.login

import com.lifora.app.domain.named
import com.lifora.app.domain.APP
import com.lifora.app.domain.Edition
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifora.app.data.Session
import com.lifora.app.data.StateStore
import com.lifora.app.domain.Together
import com.lifora.app.domain.Use
import com.lifora.app.domain.money
import com.lifora.app.platform.BackHandler
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.platformContext
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.GlassIconButton
import com.lifora.app.ui.components.PAGE_FADE_MS
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.components.ambient
import com.lifora.app.ui.components.move
import com.lifora.app.ui.components.rise
import com.lifora.app.ui.guide.FeatureGrid
import com.lifora.app.ui.guide.FeaturePreview
import com.lifora.app.ui.settings.CurrencyBox
import com.lifora.app.ui.settings.LookChoices
import com.lifora.app.ui.settings.inCurrency
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space

/** The first screen while nobody is signed in, else [app]. The first screen fades away over what comes after it, which is there by then. */
@Composable
fun StartGate(session: Session, app: @Composable (Session.Auth.SignedIn) -> Unit) {
    val auth by session.auth.collectAsState()
    Box(Modifier.fillMaxSize()) {
        (auth as? Session.Auth.SignedIn)?.let { app(it) }
        AnimatedVisibility(auth is Session.Auth.SignedOut, enter = EnterTransition.None, exit = fadeOut(tween(260))) { LoginScreen(session) }
    }
}

/** The app, or over it the pages of the first start while [Setup.waiting]. The app opens behind the last one, which then fades: what the app needs for its first picture is not seen as a stutter. */
@Composable
fun SetupGate(store: StateStore, app: @Composable () -> Unit) {
    val ready by store.ready.collectAsState()
    val asking = Setup.waiting && ready
    Box(Modifier.fillMaxSize()) {
        if (!asking) app()
        AnimatedVisibility(asking, enter = EnterTransition.None, exit = fadeOut(tween(PAGE_FADE_MS))) { SetupPages(store) }
    }
}

/** One question on each. [MONEY] is asked only of who uses Money, and data that was there before is asked for the look alone. */
internal enum class SetupStep(private val called: String, val about: String) {
    FEATURES("Choose your features", "Home, Calendar and Tasks are always there. Pick what else you need."),
    MONEY("What do you need in Money?", "Expenses and Bills are always there. Pick what else you need."),
    LOOK("Make Lifora yours", "Pick a theme and a colour. You can change them later in Settings."),
    /** Yes opens the page to connect it, once Lifora is open (domain/Together.kt). */
    SOCIAL("Do you use Social Link too?", "It keeps your people and their birthdays. Both apps can share them, and work as well without each other."),
    READY("Your Lifora is ready", "This is what you picked. To add or remove something later, open Settings, What you use.");

    val title get() = called.named()

    companion object {
        val shown get() = entries.filter { (it != SOCIAL || Together.on) && (!Edition.money || it != FEATURES && it != SOCIAL) }
        fun of(new: Boolean, picked: Set<Use>) = if (!new) listOf(LOOK) else shown.filter { it != MONEY || Use.MONEY in picked }
    }
}

/** [at] is for tests and pictures; a person starts where they were. */
@Composable
internal fun SetupPages(store: StateStore, at: SetupStep? = null) {
    val ctx = platformContext
    val prefs = remember { UiPrefs(ctx) }
    val brought = remember(store) { Setup.arrived(prefs, store.state.value) }
    val new = remember(store) { !Setup.used(store.state.value) }
    var picked by remember(store) { mutableStateOf(Setup.picked(prefs)) }
    val steps = SetupStep.of(new, picked)
    var step by remember(store) { mutableStateOf((at ?: Setup.step(prefs)).takeIf { it in steps } ?: steps.first()) }
    val i = steps.indexOf(step)
    fun show(s: SetupStep) { step = s; Setup.keep(prefs, s, picked) }
    fun pick(u: Use, on: Boolean) { picked = if (on) picked + u else picked - u; Setup.keep(prefs, step, picked) }
    fun open(sample: Boolean = false) = Setup.finish(prefs, store, picked, sample)
    BackHandler(i > 0) { show(steps[i - 1]) }

    Box(Modifier.fillMaxSize().ambient(Lc), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize().systemBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            // on a computer the strip above belongs to the window
            Spacer(Modifier.height(if (IS_COMPUTER) 36.dp else Space.lg))
            if (steps.size > 1) Steps(i, steps.size, Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = Space.lg))
            AnimatedContent(
                step, Modifier.weight(1f).fillMaxWidth(), label = "setup",
                transitionSpec = {
                    val way = if (targetState > initialState) 1 else -1
                    ((slideInHorizontally(move(tween(320, easing = FastOutSlowInEasing))) { way * it / 6 } + fadeIn(tween(240, 60))) togetherWith
                        (slideOutHorizontally(move(tween(240, easing = FastOutSlowInEasing))) { -way * it / 6 } + fadeOut(tween(140)))).using(null)
                },
            ) { s -> Page(s, if (s == SetupStep.LOOK && brought) "This is the look you had before. Keep it or change it." else s.about) {
                when (s) {
                    SetupStep.FEATURES -> FeatureGrid(Use.entries.filter { !it.inMoney }, picked, 1, ::pick)
                    SetupStep.MONEY -> {
                        FeatureGrid(Use.entries.filter { it.inMoney }, picked, 1, ::pick)
                        val state by store.state.collectAsState()
                        Box(Modifier.rise(7)) { CurrencyBox(state.settings.money.currency) { code -> store.update { it.copy(settings = inCurrency(it.settings, code)) } } }
                    }
                    SetupStep.LOOK -> LookChoices(prefs, first = true)
                    SetupStep.SOCIAL -> com.lifora.app.ui.together.SocialOffer(Setup.social) { Setup.social = it }
                    SetupStep.READY -> FeaturePreview(picked)
                }
            } }
            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.md)) {
                AnimatedVisibility(step == SetupStep.READY, enter = expandVertically(move(tween(240))) + fadeIn(tween(240)), exit = shrinkVertically(move(tween(200))) + fadeOut(tween(120))) {
                    GhostButton("Try with sample data", { open(sample = true) }, Modifier.fillMaxWidth().padding(bottom = Space.sm))
                }
                // the main button stays where it is from the first page to the last
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedVisibility(i > 0, enter = expandHorizontally(move(tween(240))) + fadeIn(tween(240)), exit = shrinkHorizontally(move(tween(200))) + fadeOut(tween(120))) {
                        GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", { if (i > 0) show(steps[i - 1]) }, Modifier.padding(end = Space.sm))
                    }
                    PrimaryButton(if (i == steps.lastIndex) "Open $APP" else "Continue", { if (i == steps.lastIndex) open() else show(steps[i + 1]) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Page(s: SetupStep, about: String, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
        Modifier.widthIn(max = 760.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg).padding(top = Space.xl, bottom = Space.lg),
        verticalArrangement = Arrangement.spacedBy(if (s == SetupStep.LOOK) 0.dp else Space.xl),
    ) {
        Column(Modifier.rise(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(s.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            Text(about, style = MaterialTheme.typography.bodyMedium, color = Lc.quiet)
        }
        content()
    }
}

/** How far it is: a short line for each page, filled up to the open one. */
@Composable
private fun Steps(at: Int, all: Int, modifier: Modifier) {
    val c = Lc
    val full = animateFloatAsState(at + 1f, move(spring(dampingRatio = .9f, stiffness = 260f)), label = "steps")
    Box(modifier.height(4.dp).semantics { contentDescription = "Step ${at + 1} of $all" }.drawBehind {
        val gap = 6.dp.toPx(); val w = (size.width - gap * (all - 1)) / all; val r = CornerRadius(size.height / 2)
        for (n in 0 until all) {
            val x = n * (w + gap); val part = (full.value - n).coerceIn(0f, 1f)
            drawRoundRect(c.line2, Offset(x, 0f), Size(w, size.height), r)
            if (part > 0f) drawRoundRect(c.accent, Offset(x, 0f), Size(w * part, size.height), r)
        }
    })
}
