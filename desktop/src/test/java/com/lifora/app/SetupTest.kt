package com.lifora.app

import com.lifora.app.core.toJson
import com.lifora.app.data.Session
import com.lifora.app.domain.Sample
import com.lifora.app.domain.Use
import com.lifora.app.domain.Uses
import com.lifora.app.model.Choice
import com.lifora.app.model.State
import com.lifora.app.platform.PlatformContext
import com.lifora.app.ui.login.Setup
import com.lifora.app.ui.shell.SharedChoices
import com.lifora.app.ui.shell.SideMenu
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.ui.shell.WhatsNew
import com.lifora.app.ui.theme.Accent
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.Look
import com.lifora.app.ui.theme.Shade
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/** The first start of a new installation: where the data is, then the look, then the app. And that nobody who had Lifora before loses their look to it. */
class SetupTest {
    @After fun back() { UiPrefs(null).let { Appearance.load(it) }; if (Setup.waiting) fresh().let { (ctx, s) -> UiPrefs(ctx).set("setup", "done"); Setup.begin(UiPrefs(ctx), s) } }

    private fun <T> onUi(f: () -> T): T { var r: Result<T>? = null; java.awt.EventQueue.invokeAndWait { r = runCatching(f) }; return r!!.getOrThrow() }
    private fun fresh() = PlatformContext(Files.createTempDirectory("lifora").toFile()).let { it to onUi { Session(it) } }
    /** What Main does at a start. */
    private fun begin(ctx: PlatformContext, s: Session) = UiPrefs(ctx).let { p -> Appearance.load(p); Setup.begin(p, s).also { if (it) SideMenu.startOpen(p) } }
    private fun Shot.press(name: String) = Look(this).buttons().first { it.name == name }.box.center.let { click(it.x.toInt(), it.y.toInt()) }
    private fun Shot.sees(text: String) = Look(this).words().any { text in it }

    @Test fun asksOneThingAtATimeBeforeTheAppOpens() {
        val (ctx, session) = fresh()
        assertTrue(begin(ctx, session))
        assertEquals(listOf(Look.FLAT, Shade.DARK, null, false), listOf(Appearance.look, Appearance.shade, Appearance.accent, Appearance.gradient))
        Shot(state = null, ctx = ctx, session = session, menu = false).use { s ->
            s.save("setup-1-data"); assertTrue(s.sees("in one place")); assertTrue(s.sees("Open backup file"))
            s.press("Use without Google")
            assertTrue(s.sees("Choose your features")); assertNull("the app is not open yet", s.handle.app); s.save("setup-2-features")
            s.tick("Focus"); s.tick("Renewals"); s.save("setup-2-features-picked")
            s.press("Continue"); assertTrue(s.sees("What do you need in Money?")); s.tick("Trading"); s.save("setup-3-money")
            s.press("Back"); assertTrue(s.sees("Choose your features"))
            // who does not use Money is not asked about its pages
            s.tick("Money"); s.press("Continue"); assertTrue(s.sees("Make Lifora yours")); s.press("Back"); s.tick("Money")
            s.press("Continue"); s.press("Continue"); s.save("setup-4-look")
            s.press("Teal"); s.press("Light"); s.save("setup-4-look-light")
        }
        // closed there: the next start asks again and keeps what was picked
        val again = onUi { Session(ctx) }
        assertFalse(begin(ctx, again)); assertTrue(Setup.waiting); assertEquals(Accent.TEAL, Appearance.accent)
        Shot(state = null, ctx = ctx, session = again, menu = false).use { s ->
            assertTrue(s.sees("Make Lifora yours")); assertEquals("what was picked stays", Accent.TEAL, Appearance.accent)
            s.press("Continue"); assertTrue(s.sees("Do you use Social Link too?")); s.save("setup-5-social-link")
            s.press("Continue"); assertTrue(s.sees("Your Lifora is ready")); assertTrue("what was picked stays too", s.sees("Trading")); s.save("setup-6-ready"); assertNull(s.handle.app)
            s.press("Open Lifora"); s.save("setup-7-app")
            assertFalse("asked once", s.sees("Choose your features")); assertTrue("the names in the menu show", s.onUi { SideMenu.open })
            assertEquals(setOf(Use.RENEWALS, Use.ASSETS, Use.SAVINGS, Use.OWED), s.onUi { Use.entries.filter { !Uses.used(s.app.state.settings, it) }.toSet() })
        }
        assertFalse(begin(ctx, onUi { Session(ctx) })); assertFalse("asked once", Setup.waiting)
        assertEquals(listOf(Look.FLAT, Shade.LIGHT), listOf(Appearance.look, Appearance.shade))
    }

    private fun Shot.tick(name: String) = Look(this).buttons().first { it.name.startsWith(name) }.box.center.let { click(it.x.toInt(), it.y.toInt()) }
    private fun Shot.toTheEnd() { press("Use without Google"); repeat(4) { press("Continue") } }

    @Test fun theSampleKeepsEveryPage() {
        val (ctx, session) = fresh(); begin(ctx, session)
        Shot(state = null, ctx = ctx, session = session, menu = false).use { s ->
            s.toTheEnd(); s.press("Try with sample data")
            assertTrue(s.onUi { s.app.state.tasks.isNotEmpty() && s.app.state.settings.unused == null && s.app.state.settings.guideDone == true })
        }
    }

    /** Without Money there is no such page in the menu; it waits at its end, and comes back when it is opened. */
    @Test fun withoutMoney() {
        val (ctx, session) = fresh(); begin(ctx, session)
        Shot(state = null, ctx = ctx, session = session, menu = false).use { s ->
            s.press("Use without Google"); s.tick("Money"); repeat(3) { s.press("Continue") }; s.press("Open Lifora"); s.save("setup-8-without-money")
            fun there() = Look(s).buttons().any { it.name == "Money" }
            assertFalse(there()); s.press("Not used yet"); assertTrue(there()); s.press("Money")
            assertTrue(s.onUi { Uses.used(s.app.state.settings, Use.MONEY) }); s.press("Not used yet"); assertTrue(there())
        }
    }

    @Test fun whoHadLiforaBeforeKeepsTheLook() {
        val (ctx, session) = fresh()
        UiPrefs(ctx).set(WhatsNew.SEEN, "1.11.0") // signed out, never chose a theme
        assertFalse(begin(ctx, session)); assertFalse(Setup.waiting); assertEquals(Look.GLASS, Appearance.look)
        val (ctx2, s2) = fresh(); onUi { s2.startOnPhone() }
        assertFalse(begin(ctx2, s2)); assertFalse(Setup.waiting); assertEquals(Look.GLASS, Appearance.look)
    }

    private fun restored(data: State): Triple<PlatformContext, Session, Session.Auth.SignedIn> {
        val (ctx, session) = fresh(); begin(ctx, session)
        onUi { session.startFromBackup(data.toJson()) }
        return Triple(ctx, session, session.auth.value as Session.Auth.SignedIn)
    }

    @Test fun aBackupBringsItsLookAndItsData() {
        val (ctx, session, a) = restored(Sample.sampleState().let { it.copy(settings = it.settings.copy(guideDone = true), choices = listOf(Choice("look.accent", "teal"))) })
        assertTrue(a.store.state.value.tasks.isNotEmpty())
        Shot(state = null, ctx = ctx, session = session, menu = false).use { s ->
            assertTrue(s.sees("the look you had before")); s.save("setup-2-look-from-backup")
            assertEquals(listOf(Look.GLASS, Accent.TEAL), listOf(Appearance.look, Appearance.accent))
            s.press("Open Lifora"); assertFalse(s.sees("Choose your features")); assertTrue(s.onUi { s.app.state.tasks.isNotEmpty() })
        }
    }

    /** The other device never chose a look. What is picked here must not go to it. */
    @Test fun theOtherDeviceKeepsItsLook() {
        val (ctx, _, a) = restored(Sample.sampleState())
        val here = UiPrefs(ctx); val there = UiPrefs(null)
        assertFalse(Setup.arrived(here, a.store.state.value)); assertEquals(Look.FLAT, Appearance.look)
        onUi {
            Appearance.setAccent(here, Accent.PINK); Setup.finish(here, a.store)
            SharedChoices(here, null, "a") {}.compare(a.store, true)
            SharedChoices(there, null, "b") {}.compare(a.store, true)
        }
        assertNull(there.get("look")); assertNull(there.get("look.accent")); assertEquals("flat", here.get("look")); assertEquals("pink", here.get("look.accent"))
        // from then on a new choice goes to both, as the switch in Settings says
        onUi { Appearance.setAccent(here, Accent.BLUE); SharedChoices(here, null, "a") {}.compare(a.store, true); SharedChoices(there, null, "b") {}.compare(a.store, true) }
        assertEquals("blue", there.get("look.accent"))
    }
}
