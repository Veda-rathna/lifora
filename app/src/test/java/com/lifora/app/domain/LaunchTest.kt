package com.lifora.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test fun `links from Social Link only open a page and only in the version that can be connected`() {
        val ids = "1AbC_def-123,2XyZ_ghi-456"
        Together.on = false
        assertNull(Launch.fromQuery("action=connect&files=$ids"))
        assertEquals(LaunchRequest(action = "task"), Launch.fromQuery("action=task&person=c_arun"))
        Together.on = true
        try {
            val r = Launch.fromQuery("action=connect&files=$ids")!!
            assertEquals(LaunchRequest(action = "connect", files = ids.split(",")), r)
            assertEquals("parked and back", r, Launch.fromQuery(r.toQuery()))
            assertEquals("no more than two, and only what can be an id", listOf("1AbC_def-123", "2XyZ_ghi-456"), Launch.fromQuery("action=connect&files=..%2Fetc,$ids,3third-file")!!.files)
            assertEquals(LaunchRequest(action = "task", person = "c_arun"), Launch.fromQuery("action=task&person=c_arun"))
            assertNull(Launch.fromQuery("action=expense&person=c_arun")!!.person)
        } finally { Together.on = true }
    }

    @Test fun `old more links`() {
        assertEquals("notifications", Launch.fromQuery("tab=more")!!.tab)
        assertEquals("settings", Launch.fromQuery("tab=more&focus=settings")!!.tab)
    }

    @Test fun `links on other sites are ignored`() {
        assertNull(Launch.fromUri("https", "evil.example", "action=expense"))
        assertNull(Launch.fromUri("lifora", "google", "result=connected"))
        assertNull(Launch.fromUri("ftp", "x", "action=expense"))
        assertEquals(LaunchRequest(action = "task"), Launch.fromUri("lifora", "open", "action=task&source=shortcut"))
    }

    @Test fun `the query form parks and restores a request`() {
        val r = LaunchRequest(tab = "tasks", focus = "a&b", action = "quick", voice = true, view = "today")
        assertEquals(r, Launch.fromQuery(r.toQuery()))
        assertFalse(LaunchRequest().toQuery().isNotEmpty())
    }
}
