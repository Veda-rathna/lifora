package com.lifora.app.ui.shell

import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.prefs

/**
 * Small on-device preferences that the web app keeps in localStorage (remember.todaySeen, remember.recentSearch,
 * home-more, bal-nudge-<date>, remember.focus.<user>). Kept in memory only when there is no [Context] (previews, tests).
 */
class UiPrefs(context: PlatformContext?) {
    private val prefs = context?.prefs("lifora.ui")
    private val mem = HashMap<String, String>()

    fun get(key: String): String? = prefs?.getString(key, null) ?: mem[key]

    fun set(key: String, value: String?) {
        if (value == null) { mem.remove(key); prefs?.edit()?.remove(key)?.apply() }
        else { mem[key] = value; prefs?.edit()?.putString(key, value)?.apply() }
    }
}
