package com.lifora.app.ui.calendar

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * The calendar's remembered choices, stored like the web app's localStorage: same keys, JSON text as the value
 * (`remember.cal.view` = "day", `remember.cal.full` = true, `remember.cal.hidden` = ["kind:habit"], `remember.cal.done` = false).
 * Stays on this device (not synced), as on the web.
 */
internal class CalPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("remember.localStorage", Context.MODE_PRIVATE)

    fun view(): String? = prefs.getString(VIEW, null)?.let { runCatching { Json.decodeFromString(String.serializer(), it) }.getOrNull() }?.takeIf { it in VIEWS }
    fun setView(v: String) = prefs.edit().putString(VIEW, Json.encodeToString(String.serializer(), v)).apply()

    fun full(): Boolean = bool(FULL)
    fun setFull(v: Boolean) = prefs.edit().putString(FULL, v.toString()).apply()

    fun done(): Boolean = bool(DONE)
    fun setDone(v: Boolean) = prefs.edit().putString(DONE, v.toString()).apply()

    fun hidden(): List<String> = prefs.getString(HIDDEN, null)?.let { runCatching { Json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull() } ?: emptyList()
    fun setHidden(v: List<String>) = prefs.edit().putString(HIDDEN, Json.encodeToString(ListSerializer(String.serializer()), v)).apply()

    private fun bool(key: String) = prefs.getString(key, null)?.trim() == "true"

    companion object {
        const val VIEW = "remember.cal.view"
        const val FULL = "remember.cal.full"
        const val HIDDEN = "remember.cal.hidden"
        const val DONE = "remember.cal.done"
        val VIEWS = listOf("day", "3day", "week", "month", "year", "agenda")
    }
}

