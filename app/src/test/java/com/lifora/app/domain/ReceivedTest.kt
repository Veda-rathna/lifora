package com.lifora.app.domain

import com.lifora.app.core.LiforaJson
import com.lifora.app.core.toState
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * received.test.ts, the cases that belong to the money rules ported here.
 * Not ported (their modules are not in this branch): "exports a Received sheet" (exportData), "shows up in search" (search),
 * and the "typing it in plain words" cases (quick). Cases 1 and 2 live in FinanceTest.
 */
class ReceivedTest {
    @Test fun oldSavedDataWithoutTheListGetsAnEmptyOne() {
        val old = LiforaJson.parseToJsonElement("""{"version":1,"tasks":[],"assets":[]}""").jsonObject.toState()
        assertEquals(emptyList<Any>(), StateRules.normalize(old).received)
        assertEquals(emptyList<Any>(), Finance.receivedIn(old, Range("2026-01-01", "2026-12-31")))
    }
}
