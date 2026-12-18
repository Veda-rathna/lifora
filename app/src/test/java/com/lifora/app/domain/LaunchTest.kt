package com.lifora.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchTest {
    @Test fun `web parameters`() {
        assertEquals(LaunchRequest(action = "expense"), Launch.fromQuery("?action=expense&source=shortcut"))
        assertEquals(LaunchRequest(action = "quick", voice = true), Launch.fromQuery("action=quick&voice=1"))
        assertEquals(LaunchRequest(action = "quick"), Launch.fromQuery("/?action=quick&voice=0"))
        assertEquals(LaunchRequest(view = "today"), Launch.fromQuery("view=today"))
        assertEquals(LaunchRequest(tab = "track", focus = "timer"), Launch.fromQuery("tab=track&focus=timer"))
        assertEquals(LaunchRequest(tab = "tasks", focus = "a b/c"), Launch.fromQuery("/?tab=tasks&focus=a%20b%2Fc#x"))
    }

    @Test fun `only known actions views and tabs count`() {
        assertNull(Launch.fromQuery("action=delete-everything"))
        assertNull(Launch.fromQuery("view=admin"))
        assertNull(Launch.fromQuery("tab=nope"))
        assertNull(Launch.fromQuery("source=shortcut"))
        assertNull(Launch.fromQuery(""))
        assertNull(Launch.fromQuery(null))
        assertEquals(UrlActions.URL_ACTIONS.map { LaunchRequest(action = it) }, UrlActions.URL_ACTIONS.map { Launch.fromQuery("action=$it") })
    }

    @Test fun `old more links`() {
        assertEquals("notifications", Launch.fromQuery("tab=more")!!.tab)
        assertEquals("settings", Launch.fromQuery("tab=more&focus=settings")!!.tab)
    }

    @Test fun `google return from the browser and from the website redirect`() {
        assertEquals(LaunchRequest(tab = "settings", google = "connected"), Launch.fromUri("lifora", "google", "result=connected"))
        assertEquals(LaunchRequest(tab = "settings", google = "not-configured"), Launch.fromUri("lifora", "google", "result=not-configured"))
        assertNull(Launch.fromUri("lifora", "google", ""))
        assertEquals(LaunchRequest(tab = "settings", google = "failed"), Launch.fromUri("https", "app.example", "tab=settings&google=failed"))
        assertEquals("Google Calendar connected. Check what will sync, then start it.", Launch.googleMessage("connected"))
        assertEquals("Google Calendar updated", Launch.googleMessage("whatever"))
    }

    @Test fun `google sign-in return`() {
        val ok = Launch.fromUri("lifora", "auth", "code=abc.def")!!
        assertEquals("abc.def", ok.signInCode); assertTrue(ok.isSignIn); assertTrue(ok.forShell.isEmpty)
        assertEquals("cancelled", Launch.fromUri("lifora", "auth", "error=cancelled")!!.signInError)
        assertNull(Launch.fromUri("lifora", "auth", "x=1"))
    }

    @Test fun `links on other sites are ignored`() {
        assertNull(Launch.fromUri("https", "evil.example", "action=expense", webHost = "remember-life-app.vercel.app"))
        assertEquals(LaunchRequest(action = "expense"), Launch.fromUri("https", "remember-life-app.vercel.app", "action=expense", webHost = "remember-life-app.vercel.app"))
        assertNull(Launch.fromUri("ftp", "x", "action=expense"))
        assertEquals(LaunchRequest(action = "task"), Launch.fromUri("lifora", "open", "action=task&source=shortcut"))
    }

    @Test fun `the query form parks and restores a request`() {
        val r = LaunchRequest(tab = "tasks", focus = "a&b", action = "quick", voice = true, view = "today", google = "connected")
        assertEquals(r, Launch.fromQuery(r.toQuery()))
        assertFalse(LaunchRequest().toQuery().isNotEmpty())
    }
}
