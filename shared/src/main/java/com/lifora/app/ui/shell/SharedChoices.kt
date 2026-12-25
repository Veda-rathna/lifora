package com.lifora.app.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lifora.app.data.StateStore
import com.lifora.app.data.SyncStatus
import com.lifora.app.model.Choice
import com.lifora.app.model.State
import com.lifora.app.platform.Prefs
import com.lifora.app.ui.calendar.CalPrefs
import com.lifora.app.ui.theme.Appearance
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Choices that are kept on the device, because they are needed before the data is open, and that also travel with the data ([State.choices]): a change made on
 * one device reaches the others. For each one the device remembers what it had and what the data said when both were last compared, so it
 * can tell who changed something.
 *
 * An update of the app never changes a look: where the device and the data already differ the first time they meet, both stay as they are until the person
 * changes one of them. A device where nothing was ever chosen takes what the data says.
 */
class SharedChoices(private val prefs: UiPrefs, private val calendar: Prefs?, userId: String, private val onArrived: () -> Unit) {
    /** @property look follows the switch "Same on all my devices" */
    private class Key(val id: String, val look: Boolean, val get: () -> String?, val set: (String?) -> Unit)

    private fun ui(id: String, look: Boolean, key: String = id) = Key(id, look, { prefs.get(key) }, { prefs.set(key, it) })
    private fun cal(id: String, key: String) = Key(id, false, { calendar?.getString(key, null) }, { calendar?.edit()?.putString(key, it)?.apply() })
    private val keys = Appearance.KEYS.map { ui(it, true) } + ui(TileOrder.KEY, true) + ui("focus.saved", false, FocusStore.key(userId) + ".saved") +
        cal("cal.hidden", CalPrefs.HIDDEN) + cal("cal.done", CalPrefs.DONE)

    /** The switch in Settings, Themes and colours. */
    var together by mutableStateOf(prefs.get(ALONE) == null)
        private set

    /** Goes up when another device changed something here. */
    var arrived by mutableIntStateOf(0)
        private set

    private fun mine(k: Key) = prefs.get("shared.mine.${k.id}")
    private fun theirs(k: Key) = prefs.get("shared.theirs.${k.id}")
    private fun agree(k: Key, mine: String, theirs: String?) {
        if (mine(k) != mine) prefs.set("shared.mine.${k.id}", mine)
        if (theirs != null && theirs(k) != theirs) prefs.set("shared.theirs.${k.id}", theirs)
    }

    /** Compares this device with the data. [settled]: the data is as new as Google Drive's, or is only on this device. */
    fun compare(store: StateStore, settled: Boolean) {
        if (!store.ready.value || !store.readable) return
        val said = store.state.value.choices.associate { it.id to it.value }
        val tell = LinkedHashMap<String, String>()
        var took = false
        for (k in keys) {
            if (k.look && !together) continue
            val own = k.get(); val now = own.orEmpty(); val data = said[k.id]
            val had = mine(k); val knew = theirs(k)
            when {
                had != null && now != had -> { if (data != now) tell[k.id] = now; agree(k, now, now) }
                data == null -> { if (settled && own != null) { tell[k.id] = now; agree(k, now, now) } else agree(k, now, null) }
                knew == null && !settled -> agree(k, now, null)
                knew == null && own != null -> agree(k, now, data)
                data != knew -> { if (data != now) { k.set(data.ifEmpty { null }); took = true }; agree(k, data, data) }
            }
        }
        if (tell.isNotEmpty()) store.update { st -> st.copy(choices = st.choices.filter { it.id !in tell } + tell.map { (id, v) -> Choice(id, v) }) }
        if (took) { onArrived(); arrived++ }
    }

    /** The switch: on, this device takes the look the others have; off, it goes its own way. */
    fun join(on: Boolean, store: StateStore) {
        if (on == together) return
        together = on
        if (on) {
            val said = store.state.value.choices.associate { it.id to it.value }
            var took = false
            for (k in keys) if (k.look) said[k.id]?.let { v -> if (v != k.get().orEmpty()) { k.set(v.ifEmpty { null }); took = true }; agree(k, v, v) }
            if (took) { onArrived(); arrived++ }
        }
        prefs.set(ALONE, if (on) null else "1")
    }

    private companion object { const val ALONE = "shared.alone" }
}

/** Keeps [SharedChoices] going while the app is open. Draws nothing. */
@Composable
internal fun ShareChoices(app: AppController) = LaunchedEffect(app) {
    combine(app.store.state.map { it.choices }.distinctUntilChanged(), app.store.status, UiPrefs.changes) { _, status, _ -> status }
        .collect { app.choices.compare(app.store, it == SyncStatus.SAVED || it == SyncStatus.PHONE) }
}
