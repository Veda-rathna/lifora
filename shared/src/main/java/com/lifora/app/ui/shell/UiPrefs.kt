package com.lifora.app.ui.shell

import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Small on-device preferences that the web app keeps in localStorage (remember.todaySeen, remember.recentSearch,
 * home-more, bal-nudge-<date>, remember.focus.<user>). Kept in memory only when there is no [Context] (previews, tests).
 */
class UiPrefs(context: PlatformContext?) {
    private val prefs = context?.prefs("lifora.ui")
    private val mem = HashMap<String, String>()

    fun get(key: String): String? = if (prefs != null) prefs.getString(key, null) else mem[key]

    fun set(key: String, value: String?) {
        if (prefs != null) prefs.edit().putString(key, value).apply() else if (value == null) mem.remove(key) else mem[key] = value
        changed()
    }

    companion object {
        /** Goes up with every choice made on this device ([SharedChoices] looks what it was). */
        val changes = MutableStateFlow(0)
        fun changed() = changes.update { it + 1 }
    }
}
