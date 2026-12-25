package com.lifora.app.ui.calendar

import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.prefs
import com.lifora.app.ui.shell.UiPrefs
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * The calendar's remembered choices, stored like the web app's localStorage: same keys, JSON text as the value
 * (`remember.cal.view` = "day", `remember.cal.full` = true, `remember.cal.hidden` = ["kind:habit"], `remember.cal.done` = false).
 * The view stays on this device; what is hidden or shown goes to the person's other devices too (ui/shell/SharedChoices.kt).
 */
internal class CalPrefs(context: PlatformContext) {
    private val prefs = context.prefs(FILE)

    fun view(): String? = prefs.getString(VIEW, null)?.let { runCatching { Json.decodeFromString(String.serializer(), it) }.getOrNull() }?.takeIf { it in VIEWS }
    fun setView(v: String) = prefs.edit().putString(VIEW, Json.encodeToString(String.serializer(), v)).apply()

    fun full(): Boolean = bool(FULL)
    fun setFull(v: Boolean) = prefs.edit().putString(FULL, v.toString()).apply()

    fun done(): Boolean = bool(DONE)
    fun setDone(v: Boolean) = put(DONE, v.toString())

    fun hidden(): List<String> = prefs.getString(HIDDEN, null)?.let { runCatching { Json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull() } ?: emptyList()
    fun setHidden(v: List<String>) = put(HIDDEN, Json.encodeToString(ListSerializer(String.serializer()), v))

    private fun put(key: String, v: String) { prefs.edit().putString(key, v).apply(); UiPrefs.changed() }

    private fun bool(key: String) = prefs.getString(key, null)?.trim() == "true"

    companion object {
        const val FILE = "remember.localStorage"
        const val VIEW = "remember.cal.view"
        const val FULL = "remember.cal.full"
        const val HIDDEN = "remember.cal.hidden"
        const val DONE = "remember.cal.done"
        val VIEWS = listOf("day", "3day", "week", "month", "year", "agenda")
    }
}

