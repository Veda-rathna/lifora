package com.lifora.app.domain

import com.lifora.app.model.Asset
import com.lifora.app.model.FocusSession
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

private const val REF = "2026-12-14"
private fun task(id: String = "x", o: (Task) -> Task = { it }) = o(Task(id = id, title = "Task", reminders = emptyList(), createdAt = "2026-01-01"))

class AreasTest {
    private fun stateWith(f: (State) -> State) = f(StateRules.emptyState())

    @Test fun deleteAreaRemovesTheAreaAndClearsAreaIdEverywhere() {
        val s = StateRules.emptyState().copy(tasks = listOf(
            Task(id = "t", title = "x", createdAt = REF, areaId = "home"), Task(id = "u", title = "y", createdAt = REF, areaId = "career")))
        val n = Areas.deleteArea(s, "home")
        assertFalse(n.lifeAreas.any { it.id == "home" })
        assertNull(n.tasks[0].areaId)
        assertEquals("career", n.tasks[1].areaId)
    }

    @Test fun matchAreaMatchesTheStartOfANameCaseInsensitive() {
        val areas = StateRules.emptyState().lifeAreas
        assertEquals("health", Areas.matchArea(areas, "health")?.id)
        assertEquals("career", Areas.matchArea(areas, "Car")?.id)
        assertNull(Areas.matchArea(areas, "zzz"))
    }

    // normalize with life areas
    @Test fun normalizeOfTheEmptyDocumentHasNineAreasAndNoTemplates() {
        val n = StateRules.normalize(StateRules.emptyState())
        assertEquals(9, n.lifeAreas.size)
        assertEquals(Areas.DEFAULT_AREAS.map { it.id }, n.lifeAreas.map { it.id })
        assertEquals(emptyList<Any>(), n.templates)
    }

    @Test fun oldStateWithoutLifeAreasGetsNineAreasAndIsMarkedMapped() {
        val old = State(tasks = listOf(task("h") { it.copy(categoryId = "health") }), settings = Settings(onboarded = true))
        val n = StateRules.normalize(old)
        assertEquals(9, n.lifeAreas.size)
        assertEquals(true, n.settings.areasMapped)
        assertEquals("health", n.tasks[0].areaId)
    }

    // normalize: warranties (groundwork.test.ts)
    @Test fun normalizeMigratesWarrantiesOnceMarksDismissedAndIsRepeatable() {
        fun asset(id: String, name: String, w: String?) = Asset(id = id, name = name, type = "appliance", warrantyUntil = w)
        val input = StateRules.emptyState().let {
            it.copy(assets = listOf(asset("a1", "Fridge", "2026-06-30"), asset("a2", "TV", "2026-08-01"), asset("a3", "Other", null)),
                settings = it.settings.copy(dismissedWarranty = listOf("a2")))
        }
        val once = StateRules.normalize(input)
        assertEquals(emptyList<Any>(), input.renewals)
        assertEquals(listOf("warranty-a1", "warranty-a2"), once.renewals.map { it.id })
        val r0 = once.renewals[0]
        assertEquals("Fridge warranty", r0.title); assertEquals("warranty", r0.kind); assertEquals("a1", r0.assetId)
        assertEquals("2026-06-30", r0.expires); assertEquals(listOf(30, 7, 1), r0.reminders)
        assertNull(r0.notRenewing)
        assertEquals(true, once.renewals[1].notRenewing)
        assertEquals("2026-06-30", once.assets[0].warrantyUntil)
        assertEquals(once, StateRules.normalize(once))
    }

    @Test fun normalizeDoesNotReplaceAnExistingWarrantyRenewal() {
        val own = com.lifora.app.model.Renewal(id = "warranty-a1", title = "Edited", kind = "insurance", expires = "2026-03-31", reminders = listOf(30, 7, 1))
        val n = StateRules.normalize(stateWith { it.copy(assets = listOf(Asset(id = "a1", name = "Fridge", type = "appliance", warrantyUntil = "2026-06-30")), renewals = listOf(own)) })
        assertEquals(listOf(own), n.renewals)
    }

    // mapCategoriesToAreas
    private val health = task("h") { it.copy(categoryId = "health") }
    private val bills = task("b") { it.copy(categoryId = "bills") }
    private val food = task("f") { it.copy(categoryId = "food") }
    private val kept = task("k") { it.copy(categoryId = "bills", areaId = "career") }

    @Test fun mapsCategoriesToAreasAndLeavesUnmappedOnesAlone() {
        val n = Areas.mapCategoriesToAreas(stateWith { it.copy(tasks = listOf(health, bills, food, kept)) })
        assertEquals("health", n.tasks.find { it.id == "h" }?.areaId)
        assertEquals("money", n.tasks.find { it.id == "b" }?.areaId)
        assertNull(n.tasks.find { it.id == "f" }?.areaId)
        assertEquals("career", n.tasks.find { it.id == "k" }?.areaId)
    }

    @Test fun mapCategoriesAlsoFillsFocusSessions() {
        val n = Areas.mapCategoriesToAreas(stateWith { it.copy(focusSessions = listOf(FocusSession(id = "f", title = "x", categoryId = "vehicle", start = "2026-12-01T10:00", minutes = 25))) })
        assertEquals("home", n.focusSessions[0].areaId)
    }

    @Test fun doesNotMutateTheInputTasks() {
        val inputs = listOf(task("m1") { it.copy(categoryId = "health") }, task("m2") { it.copy(categoryId = "bills") })
        val st = stateWith { it.copy(tasks = inputs) }
        Areas.mapCategoriesToAreas(st)
        assertNull(inputs[0].areaId); assertNull(inputs[1].areaId)
        assertNull(st.settings.areasMapped)
    }

    @Test fun doesNothingWhenRunASecondTime() {
        val once = Areas.mapCategoriesToAreas(stateWith { it.copy(tasks = listOf(health, bills, food, kept)) })
        val twice = Areas.mapCategoriesToAreas(once)
        assertSame(once, twice)
        assertEquals(once.tasks, twice.tasks)
        assertNotNull(once.tasks)
        assertTrue(once.settings.areasMapped == true)
    }
}
