package com.lifora.app.domain

import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideTest {
    private fun withSettings(s: State = StateRules.emptyState(), f: (Settings) -> Settings) = s.copy(settings = f(s.settings))
    // stands in for sampleState() (sample.ts is not ported yet): any account that already has tasks
    private fun withData() = StateRules.emptyState().copy(tasks = listOf(Task(id = "t", title = "Pay rent", createdAt = "2026-12-01")))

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
        assertTrue(Guide.areaPicked(withSettings { it.copy(areas = listOf("money")) }, "money"))
        assertFalse(Guide.areaPicked(StateRules.emptyState(), "money"))
        assertEquals(listOf("tasks", "money", "habits", "assets", "goals"), Guide.AREAS.map { it.id })
    }
}
