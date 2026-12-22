package com.lifora.app.ui.shell

import com.lifora.app.domain.Focus
import com.lifora.app.model.Settings
import org.json.JSONObject

/** The focus timer as kept on this phone (`remember.focus.<userId>`, like the web). The app and the Focus widget both read and write it here. */
object FocusStore {
    fun key(userId: String) = "remember.focus.$userId"

    fun load(prefs: UiPrefs, userId: String, settings: Settings): Focus.Timer {
        val raw = prefs.get(key(userId)) ?: return Focus.newTimer(settings)
        return try {
            val o = JSONObject(raw)
            Focus.Timer(
                mode = o.getString("mode"), running = o.getBoolean("running"),
                endsAt = if (o.has("endsAt") && !o.isNull("endsAt")) o.getLong("endsAt") else null,
                leftMs = o.getLong("leftMs"), ranMs = o.getLong("ranMs"),
                startedAt = if (o.has("startedAt") && !o.isNull("startedAt")) o.getLong("startedAt") else null,
                round = o.getInt("round"), taskId = if (o.has("taskId") && !o.isNull("taskId")) o.getString("taskId") else null,
                kind = o.optString("kind", Focus.POMODORO), timerMin = o.optInt("timerMin").takeIf { it > 0 }, breakMin = o.optInt("breakMin").takeIf { it > 0 },
                areaId = o.optString("areaId").ifEmpty { null },
            )
        } catch (_: Exception) { Focus.newTimer(settings) }
    }

    fun save(prefs: UiPrefs, userId: String, t: Focus.Timer) {
        val o = JSONObject().put("mode", t.mode).put("running", t.running).put("leftMs", t.leftMs).put("ranMs", t.ranMs).put("round", t.round).put("kind", t.kind)
        t.endsAt?.let { o.put("endsAt", it) }
        t.startedAt?.let { o.put("startedAt", it) }
        t.taskId?.let { o.put("taskId", it) }
        t.timerMin?.let { o.put("timerMin", it) }
        t.breakMin?.let { o.put("breakMin", it) }
        t.areaId?.let { o.put("areaId", it) }
        prefs.set(key(userId), o.toString())
    }
}
