package com.lifora.app.core

import com.lifora.app.model.State
import com.lifora.app.model.Task
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class JsonCoreTest {
    private fun parse(s: String) = LiforaJson.parseToJsonElement(s).jsonObject

    @Test fun `reads web data with unknown fields and odd numbers`() {
        val s = parse("""{"version":1,"tasks":[{"id":"a","title":"Pay rent","priority":"high","status":"active","reminders":[0],"history":[],"createdAt":"2026-01-01","durationMin":30.4,"futureField":{"x":1}}],"assets":[],"settings":{"currency":"INR","taskReminders":[0],"subReminders":[7,1],"dismissedWarranty":[],"onboarded":true,"newSetting":"yes"},"brandNewList":[1,2]}""").toState()
        assertEquals("Pay rent", s.tasks[0].title)
        assertEquals(30, s.tasks[0].durationMin)
    }

    @Test fun `saving keeps fields this app does not know, and drops fields it cleared`() {
        val original = parse("""{"version":1,"tasks":[{"id":"a","title":"Old","priority":"low","status":"active","reminders":[],"history":[],"createdAt":"x","notes":"n","futureField":{"x":1}}],"assets":[],"settings":{"currency":"INR","newSetting":"yes"},"brandNewList":[1,2]}""")
        val st = original.toState()
        val edited = st.copy(tasks = listOf(st.tasks[0].copy(title = "New", notes = null)))
        val out = JsonOverlay.overlay(original, edited.toJson(), State.serializer().descriptor).jsonObject
        val t = out["tasks"]!!.jsonArray[0].jsonObject
        assertEquals("New", t["title"]!!.jsonPrimitive.content)
        assertEquals(parse("""{"x":1}"""), t["futureField"])
        assertNull(t["notes"])
        assertEquals("yes", out["settings"]!!.jsonObject["newSetting"]!!.jsonPrimitive.content)
        assertEquals(2, out["brandNewList"]!!.jsonArray.size)
    }

    @Test fun `numbers are written the way JavaScript writes them`() {
        val o = State(tasks = listOf(Task(id = "a", title = "t", amount = 1500.0))).toJson()
        assertEquals("1500", o["tasks"]!!.jsonArray[0].jsonObject["amount"]!!.jsonPrimitive.content)
    }

    @Test fun `merge keeps both devices' edits`() {
        val base = parse("""{"tasks":[{"id":"a","title":"A"},{"id":"b","title":"B"}],"settings":{"currency":"INR","leadMin":10}}""")
        val local = parse("""{"tasks":[{"id":"a","title":"A2"},{"id":"b","title":"B"},{"id":"c","title":"C"}],"settings":{"currency":"INR","leadMin":15}}""")
        val server = parse("""{"tasks":[{"id":"a","title":"A"},{"id":"d","title":"D"}],"settings":{"currency":"USD","leadMin":10}}""")
        val m = StateMerge.merge(base, local, server)
        val titles = m["tasks"]!!.jsonArray.map { it.jsonObject["title"]!!.jsonPrimitive.content }
        // a: changed here; b: deleted on the server; c: added here; d: added there
        assertEquals(listOf("A2", "D", "C"), titles)
        assertEquals("USD", m["settings"]!!.jsonObject["currency"]!!.jsonPrimitive.content)
        assertEquals("15", m["settings"]!!.jsonObject["leadMin"]!!.jsonPrimitive.content)
    }

    @Test fun `habit logs merge day by day`() {
        val base = parse("""{"habits":[{"id":"h","name":"Water","log":{"2026-01-01":1}}]}""")
        val local = parse("""{"habits":[{"id":"h","name":"Water","log":{"2026-01-01":1,"2026-01-02":3}}]}""")
        val server = parse("""{"habits":[{"id":"h","name":"Water ","log":{"2026-01-01":2}}]}""")
        val h = StateMerge.merge(base, local, server)["habits"]!!.jsonArray[0].jsonObject
        assertEquals(parse("""{"2026-01-01":2,"2026-01-02":3}"""), h["log"])
        assertEquals("Water ", h["name"]!!.jsonPrimitive.content)
        assertFalse(h.isEmpty())
    }
}
