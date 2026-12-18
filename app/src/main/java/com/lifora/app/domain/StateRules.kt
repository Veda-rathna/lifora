package com.lifora.app.domain

import com.lifora.app.model.Category
import com.lifora.app.model.LifeArea
import com.lifora.app.model.Renewal
import com.lifora.app.model.State

/** Defaults and clean-up for a State, ported from src/lib/state.ts (emptyState, normalize). */
object StateRules {
    val DEFAULT_CATEGORIES = listOf(
        Category("vehicle", "Vehicle", "#1f77b4"), Category("home", "Home", "#2ca02c"), Category("bills", "Bills", "#d62728"),
        Category("health", "Health", "#e377c2"), Category("insurance", "Insurance", "#9467bd"), Category("entertainment", "Entertainment", "#ff7f0e"),
        Category("education", "Education", "#17becf"), Category("food", "Food & groceries", "#8c564b"), Category("transport", "Fuel & transport", "#bcbd22"),
        Category("shopping", "Shopping", "#f2a0c0"), Category("other", "Other", "#7f7f7f"),
    )
    val DEFAULT_AREAS = listOf(
        LifeArea("career", "Career", "#4f8cff"), LifeArea("education", "Education", "#17becf"), LifeArea("growth", "Personal growth", "#a78bfa"),
        LifeArea("home", "Home", "#2ca02c"), LifeArea("health", "Health and fitness", "#e377c2"), LifeArea("money", "Money admin", "#f2b134"),
        LifeArea("hobbies", "Hobbies", "#ff7f0e"), LifeArea("travel", "Travel", "#22c3a6"), LifeArea("projects", "Personal projects", "#c0c4cc"),
    )

    fun emptyState(): State = State(categories = DEFAULT_CATEGORIES, lifeAreas = DEFAULT_AREAS)

    /**
     * Fills what an older or brand-new document lacks. Mirrors normalize() in state.ts.
     * TODO(port): mapCategoriesToAreas from areas.ts.
     */
    fun normalize(s: State): State {
        var out = s
        if (out.categories.isEmpty()) out = out.copy(categories = DEFAULT_CATEGORIES)
        // warranties become renewals (once; the asset keeps its date)
        val have = out.renewals.map { it.id }.toSet()
        val added = out.assets.filter { it.warrantyUntil != null && "warranty-${it.id}" !in have }.map { a ->
            Renewal(
                id = "warranty-${a.id}", title = "${a.name} warranty", kind = "warranty", assetId = a.id, expires = a.warrantyUntil!!,
                reminders = listOf(30, 7, 1), history = emptyList(),
                notRenewing = if (a.id in out.settings.dismissedWarranty) true else null,
                createdAt = a.purchaseDate ?: a.warrantyUntil,
            )
        }
        if (added.isNotEmpty()) out = out.copy(renewals = out.renewals + added)
        if (out.lifeAreas.isEmpty() && out.settings.areasMapped != true) out = out.copy(lifeAreas = DEFAULT_AREAS)
        return out
    }
}
