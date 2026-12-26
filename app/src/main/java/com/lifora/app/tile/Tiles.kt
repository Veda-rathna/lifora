package com.lifora.app.tile

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.IntentCompat
import com.lifora.app.R
import com.lifora.app.data.Session
import com.lifora.app.domain.Focus
import com.lifora.app.domain.Launch
import com.lifora.app.domain.LaunchRequest
import com.lifora.app.model.Settings
import com.lifora.app.session
import com.lifora.app.ui.shell.FocusStore
import com.lifora.app.ui.shell.UiPrefs
import com.lifora.app.widget.FocusRemote
import com.lifora.app.widget.WidgetAddActivity
import com.lifora.app.widget.WidgetClickActivity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Lifora's buttons in the phone's Quick Settings, the panel pulled down from the top. The person picks the ones they want in the panel itself or in
 * Settings > Widgets and voice. [link] is what a tap opens and [page] what touching and holding opens, both in the form the app's own links use.
 */
enum class TileKind(
    val service: Class<out LiforaTile>, @StringRes val label: Int, @DrawableRes val icon: Int, val about: String, val link: String, val page: String,
) {
    ADD(AddTile::class.java, R.string.t_add, R.drawable.w_ic_add, "Tasks, expenses, bills and more", "action=quick", "tab=home"),
    VOICE(VoiceTile::class.java, R.string.t_voice, R.drawable.w_ic_mic, "Say it, and Lifora adds it", "action=quick&voice=1", "tab=home"),
    EXPENSE(ExpenseTile::class.java, R.string.t_expense, R.drawable.w_ic_receipt, "Write down what you spent", "action=expense", "tab=money"),
    TASK(TaskTile::class.java, R.string.t_task, R.drawable.w_ic_task, "Note something to do", "action=task", "tab=tasks"),
    FOCUS(FocusTile::class.java, R.string.t_focus, R.drawable.w_ic_timer, "Starts and pauses it, and shows when it ends", "tab=track&focus=timer", "tab=track&focus=timer"),
    TODAY(TodayTile::class.java, R.string.t_today, R.drawable.w_ic_today, "Opens what matters today", "tab=home", "tab=home"),
}

/** What touching and holding a button opens, or null when [i] is something else. */
fun tileRequest(i: Intent): LaunchRequest? {
    if (i.action != TileService.ACTION_QS_TILE_PREFERENCES) return null
    val name = IntentCompat.getParcelableExtra(i, Intent.EXTRA_COMPONENT_NAME, ComponentName::class.java)?.className
    return Launch.fromQuery(TileKind.entries.find { it.service.name == name }?.page)
}

/** A button that opens something: a form over the app that is open now, or a page of Lifora. */
abstract class LiforaTile : TileService() {
    private val kind get() = TileKind.entries.first { it.service == javaClass }

    override fun onStartListening() { super.onStartListening(); show() }

    override fun onClick() { super.onClick(); open(kind.link) }

    /** Without this Android draws every button as if it were switched on. */
    protected open fun show() = say(on = false, null)

    protected fun say(on: Boolean, line: String?) {
        val t = qsTile ?: return
        val state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        val lines = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        if (t.state == state && (!lines || t.subtitle?.toString() == line)) return
        t.state = state
        if (lines) t.subtitle = line
        t.updateTile()
    }

    /** Closes the panel. A locked phone asks to be unlocked first. */
    @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
    protected fun open(link: String) {
        val i = if (link.startsWith("action=")) WidgetAddActivity.open(this, link) else WidgetClickActivity.open(this, link)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        else startActivityAndCollapse(i)
    }
}

class AddTile : LiforaTile()
class VoiceTile : LiforaTile()
class ExpenseTile : LiforaTile()
class TaskTile : LiforaTile()
class TodayTile : LiforaTile()

/** Starts and pauses the focus timer without opening anything, and is lit while it runs. */
class FocusTile : LiforaTile() {
    private val main = Handler(Looper.getMainLooper())
    /** The timer can also be changed in its notification, or end, while the panel is open. Android is only told when something looks different. */
    private val look = object : Runnable { override fun run() { show(); main.postDelayed(this, 1000) } }

    override fun onStartListening() { main.removeCallbacks(look); look.run() }
    override fun onStopListening() { main.removeCallbacks(look); super.onStopListening() }
    override fun onDestroy() { main.removeCallbacks(look); super.onDestroy() }

    override fun onClick() {
        if (session.auth.value !is Session.Auth.SignedIn) return super.onClick()
        FocusRemote.toggle(applicationContext)
        show()
    }

    override fun show() {
        val a = session.auth.value as? Session.Auth.SignedIn ?: return say(on = false, null)
        val s = a.store.seen.value.settings
        val t = FocusRemote.live?.timer ?: FocusStore.load(UiPrefs(this), a.user.id, s)
        say(t.running && Focus.remaining(t) > 0, line(t, s))
    }

    companion object {
        /** The small line under the name. Not the task: anybody can see the panel of a locked phone. */
        fun line(t: Focus.Timer, s: Settings, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
            val end = t.endsAt
            val rest = t.mode != Focus.FOCUS
            return when {
                t.running && t.countsUp -> "Running"
                t.running && end != null && end > now -> (if (rest) "Break until " else "Until ") + DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()).format(Instant.ofEpochMilli(end).atZone(zone))
                t.active && !t.running -> "Paused"
                rest -> "Start break"
                t.countsUp -> "Start"
                else -> "Start ${Focus.lengthMs(t, s) / 60_000} min"
            }
        }
    }
}
