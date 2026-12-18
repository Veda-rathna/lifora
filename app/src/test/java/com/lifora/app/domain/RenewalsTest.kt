package com.lifora.app.domain

import com.lifora.app.model.Renewal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class RenewalsTest {
    private fun ren(o: (Renewal) -> Renewal = { it }) = o(Renewal(id = "r1", title = "Bike insurance", kind = "insurance", expires = "2026-03-31", reminders = listOf(30, 7, 1), history = emptyList(), createdAt = "2026-01-01", every = 1, unit = "year"))

    @Test fun movesInsuranceByAYearAndRecordsHistory() {
        val n = Renewals.renew(ren { it.copy(snoozedUntil = "2026-03-30", notRenewing = true) }, "2026-03-20", cost = 5000.0)
        assertEquals("2027-03-31", n.expires)
        assertEquals(5000.0, n.cost!!, 0.0)
        assertNull(n.snoozedUntil)
        assertNull(n.notRenewing)
        assertEquals(1, n.history.size)
        assertEquals("2026-03-20", n.history[0].date); assertEquals("2026-03-31", n.history[0].expires); assertEquals(5000.0, n.history[0].cost!!, 0.0)
    }

    @Test fun movesPucBy6Months() {
        assertEquals("2026-09-30", Renewals.renew(ren { it.copy(kind = "puc", every = 6, unit = "month") }, "2026-03-30").expires)
    }

    @Test fun usesAGivenExpiry() {
        assertEquals("2028-01-01", Renewals.renew(ren(), "2026-03-30", expires = "2028-01-01").expires)
    }

    @Test fun throwsWithoutLengthOrExpiry() {
        val r = ren { it.copy(every = null, unit = null) }
        try { Renewals.renew(r, "2026-03-30"); fail("expected an error") } catch (e: IllegalStateException) { assertEquals("Choose the new expiry date", e.message) }
        assertEquals("2027-01-01", Renewals.renew(r, "2026-03-30", expires = "2027-01-01").expires)
    }

    @Test fun doesNotChangeTheOriginal() {
        val r = ren()
        Renewals.renew(r, "2026-03-30")
        assertEquals("2026-03-31", r.expires)
        assertEquals(0, r.history.size)
    }

    @Test fun hasDefaultLengths() {
        val k = Renewals.RENEWAL_KINDS
        assertEquals("2026-12-01", Renewals.nextExpiry("2026-01-01", k.getValue("rental").every, k.getValue("rental").unit))
        assertNull(k.getValue("fastag").every)
        assertEquals(12, Renewals.RENEWAL_KIND_LIST.size)
        assertEquals("insurance", Renewals.RENEWAL_KIND_LIST[0])
    }

    @Test fun suggestsTitles() {
        assertEquals("Vehicle insurance", Renewals.suggestTitle("insurance"))
        assertEquals("Activa insurance", Renewals.suggestTitle("insurance", "Activa"))
        assertEquals("Activa PUC", Renewals.suggestTitle("puc", "Activa"))
        assertEquals("Activa fastag", Renewals.suggestTitle("fastag", "Activa"))
        assertEquals("Activa driving licence", Renewals.suggestTitle("licence", "Activa"))
    }

    @Test fun groupsAndSorts() {
        val g = Renewals.groupRenewals(listOf(
            ren { it.copy(id = "a", expires = "2026-06-01") }, ren { it.copy(id = "b", expires = "2026-04-20") }, ren { it.copy(id = "c", expires = "2026-03-01") },
            ren { it.copy(id = "d", expires = "2026-04-05") }, ren { it.copy(id = "e", expires = "2026-02-01", notRenewing = true) }, ren { it.copy(id = "f", expires = "2026-04-30") },
        ), "2026-04-01")
        assertEquals(listOf("c"), g.expired.map { it.id })
        assertEquals(listOf("d", "b", "f"), g.soon.map { it.id })
        assertEquals(listOf("a"), g.later.map { it.id })
        assertEquals(listOf("e"), g.notRenewing.map { it.id })
    }

    @Test fun renewalStatusBoundaries() {
        assertEquals(RenewalStatus(0, "soon"), Engine.renewalStatus("2026-04-01", listOf(30, 7, 1), "2026-04-01"))
        assertEquals(RenewalStatus(-1, "expired"), Engine.renewalStatus("2026-03-31", listOf(30, 7, 1), "2026-04-01"))
    }
}
