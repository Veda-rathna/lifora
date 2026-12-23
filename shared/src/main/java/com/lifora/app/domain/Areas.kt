package com.lifora.app.domain

import com.lifora.app.model.LifeArea
import com.lifora.app.model.State

/**
 * Life areas, ported from src/lib/areas.ts. Separate from money categories: a category says what money is
 * for, an area says which part of life a task, habit, goal or plan belongs to.
 */
object Areas {
    val DEFAULT_AREAS = listOf(
        LifeArea("career", "Career", "#4f8cff"), LifeArea("education", "Education", "#17becf"), LifeArea("growth", "Personal growth", "#a78bfa"),
        LifeArea("home", "Home", "#2ca02c"), LifeArea("health", "Health and fitness", "#e377c2"), LifeArea("money", "Money admin", "#f2b134"),
        LifeArea("hobbies", "Hobbies", "#ff7f0e"), LifeArea("travel", "Travel", "#22c3a6"), LifeArea("projects", "Personal projects", "#c0c4cc"),
    )

    /** Old money/asset category -> area, used once when areas first appear. */
    val CATEGORY_TO_AREA = mapOf(
        "home" to "home", "health" to "health", "education" to "education", "bills" to "money", "insurance" to "money", "vehicle" to "home",
    )

    /** Give existing tasks and focus sessions an area from their category, once. Returns a new State. */
    fun mapCategoriesToAreas(st: State): State {
        if (st.settings.areasMapped == true) return st
        fun pick(c: String?): String? = if (c.isNullOrEmpty()) null else CATEGORY_TO_AREA[c]
        return st.copy(
            tasks = st.tasks.map { t -> val a = if (t.areaId.isNullOrEmpty()) pick(t.categoryId) else null; if (a != null) t.copy(areaId = a) else t },
            focusSessions = st.focusSessions.map { f -> val a = if (f.areaId.isNullOrEmpty()) pick(f.categoryId) else null; if (a != null) f.copy(areaId = a) else f },
            settings = st.settings.copy(areasMapped = true),
        )
    }

    fun visibleAreas(st: State): List<LifeArea> = st.lifeAreas.filter { it.hidden != true }
    fun areaById(st: State, id: String?): LifeArea? = if (id.isNullOrEmpty()) null else st.lifeAreas.find { it.id == id }

    /** Removes an area and clears areaId on everything that used it. */
    fun deleteArea(st: State, id: String): State = st.copy(
        lifeAreas = st.lifeAreas.filter { it.id != id },
        tasks = st.tasks.map { if (it.areaId == id) it.copy(areaId = null) else it },
        habits = st.habits.map { if (it.areaId == id) it.copy(areaId = null) else it },
        goals = st.goals.map { if (it.areaId == id) it.copy(areaId = null) else it },
        plans = st.plans.map { if (it.areaId == id) it.copy(areaId = null) else it },
        focusSessions = st.focusSessions.map { if (it.areaId == id) it.copy(areaId = null) else it },
        templates = st.templates.map { if (it.areaId == id) it.copy(areaId = null) else it },
    )

    /** "@health" -> the area whose id equals the word or whose id or name starts with it. */
    fun matchArea(areas: List<LifeArea>, word: String): LifeArea? {
        val w = word.lowercase()
        return areas.find { it.id.lowercase() == w } ?: areas.find { it.id.lowercase().startsWith(w) || it.name.lowercase().startsWith(w) }
    }
}
