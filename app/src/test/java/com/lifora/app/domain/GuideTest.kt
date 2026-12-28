package com.lifora.app.domain

import com.lifora.app.model.Settings
import com.lifora.app.model.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideTest {
    private fun withSettings(s: State = StateRules.emptyState(), f: (Settings) -> Settings) = s.copy(settings = f(s.settings))
    /** An account that already has data, not yet onboarded, so only the data decides. */
    private fun withData(): State = Sample.sampleState().let { it.copy(settings = it.settings.copy(onboarded = false)) }

    @Test fun showsForANewEmptyAccount() = assertTrue(Guide.shouldShowGuide(StateRules.emptyState()))

    @Test fun neverShowsOnceDone() {
        assertFalse(Guide.shouldShowGuide(withSettings { it.copy(guideDone = true) }))
        assertFalse(Guide.shouldShowGuide(withSettings { it.copy(guideDone = true, guideStep = 2) }))
    }

    @Test fun doesNotShowToExistingUsersWithData() {
        assertFalse(Guide.shouldShowGuide(withSettings(withData()) { it.copy(onboarded = false) }))
        assertFalse(Guide.shouldShowGuide(withData()))
    }

    @Test fun keepsGoingOnceStartedEvenAfterDataIsAdded() {
        assertTrue(Guide.shouldShowGuide(withSettings(withData()) { it.copy(guideStep = 1) }))
    }

    @Test fun doesNotNagPeopleWhoChoseToStartEmptyBefore() {
        assertFalse(Guide.shouldShowGuide(withSettings { it.copy(onboarded = true) }))
    }

    @Test fun areaPickedAndAreaList() {
        fun order(vararg areas: String) = Guide.homeOrder(withSettings { it.copy(areas = areas.toList()) }, listOf("today", "week", "month", "goals", "bills").map { it to Unit }).map { it.first }
        assertEquals("nothing picked: the usual order", listOf("today", "week", "month", "goals", "bills"), order())
        assertEquals(listOf("today", "month", "week", "goals", "bills"), order("money"))
        assertEquals(listOf("today", "goals", "week", "month", "bills"), order("goals"))
        assertEquals(listOf("tasks", "money", "habits", "assets", "goals"), Guide.AREAS.map { it.id })
    }
}
