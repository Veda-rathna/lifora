package com.lifora.app.ui.shell

import androidx.compose.runtime.mutableStateMapOf

/** The order the person gave the tiles of each page, by the names of the tiles. Goes to the person's other devices with [SharedChoices]. */
class TileOrder(private val prefs: UiPrefs) {
    private val places = mutableStateMapOf<String, List<String>>()

    init { put(prefs.get(KEY)) }

    operator fun get(place: String): List<String> = places[place].orEmpty()
    operator fun set(place: String, names: List<String>) { places[place] = names; save() }

    /** Whether anything stands somewhere else than usual. */
    val changed: Boolean get() = places.isNotEmpty()

    /** Everything back to its usual place; returns what [restore] takes to undo that. */
    fun clear(): String? = prefs.get(KEY).also { places.clear(); save() }
    fun restore(was: String?) { places.clear(); put(was); save() }

    /** Reads the order again after another device changed it. */
    fun load() { places.clear(); put(prefs.get(KEY)) }

    private fun put(text: String?) = text?.lines()?.map { it.split('\t') }?.forEach { if (it.size > 1) places[it[0]] = it.drop(1).map { n -> RENAMED[n] ?: n } }
    private fun save() = prefs.set(KEY, places.entries.joinToString("\n") { (it.value.takeLast(MOST).toMutableList().apply { add(0, it.key) }).joinToString("\t") }.ifEmpty { null })

    companion object { const val KEY = "tiles"; private const val MOST = 400
        /** Tiles that were called otherwise when an order was saved, on this device or on an older one. */
        private val RENAMED = mapOf("Vehicles and home" to "Assets", "Loans and cards" to "Cards and loans")
    }
}
