package com.lifora.app

import com.lifora.app.data.StateStore
import com.lifora.app.data.SyncStatus
import com.lifora.app.domain.Offline
import com.lifora.app.ui.shell.Place
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The name of the account in Settings, and the words that say whether the data is saved in Google Drive. */
class AccountTest {
    private fun Shot.press(name: String) = Look(this).buttons().last { it.name.startsWith(name) }.box.center.let { click(it.x.toInt(), it.y.toInt()) }
    private fun Shot.says(text: String) = Look(this).words().any { text in it }

    /** Google Drive as it is after an edit ([waiting] edits not sent yet), without a Google account. */
    private fun Shot.drive(status: SyncStatus, waiting: Int, frames: Int = 30) {
        fun <T> set(name: String, v: T) { @Suppress("UNCHECKED_CAST") (StateStore::class.java.getDeclaredField(name).apply { isAccessible = true }.get(app.store) as MutableStateFlow<T>).value = v }
        onUi { set("_pending", waiting); set("_status", status) }; settle(frames)
    }

    @Test fun theNameCanBeGivenAndChanged() = Shot().use { s ->
        s.onUi { s.app.open(Place.SETTINGS) }; s.settle(); s.save("account-no-name")
        for ((press, name) in listOf("Add your name" to "Murugesan", "Murugesan" to "Suriya Kalam")) {
            s.press(press)
            Look(s).buttons().last { it.field }.box.center.let { s.click(it.x.toInt(), it.y.toInt()) }
            assertTrue(Look(s).type(name)); s.settle(4); s.save("account-naming"); s.press("Save")
            assertEquals(name, s.onUi { s.app.state.settings.myName }); assertNotNull(Look(s).find(name))
        }
        s.save("account-named")
        s.onUi { s.app.open(Place.entries.first { it != Place.SETTINGS }); s.app.go(com.lifora.app.ui.shell.Tab.HOME) }; s.settle()
        assertTrue("Home greets with the first name", s.says("Suriya")); s.save("account-home")
    }

    @Test fun savingAndSavedAreShown() = Shot().use { s ->
        s.drive(SyncStatus.SAVED, 0)
        val line = Look(s).find("Saved in Drive")!!; val bell = Look(s).find("Notifications")!!
        assertTrue("above Notifications", line.bottom <= bell.top); assertFalse("no note without an edit", s.says(Offline.SAVED_TEXT))

        // with Undo it stays long enough on a slow computer
        s.onUi { s.app.toast("Task added") {} }; s.drive(SyncStatus.SAVED, 1)
        assertNotNull("an edit that waits is not saved yet", Look(s).find("Saving to Drive"))
        fun aboveTheMessage(text: String) = assertTrue(text, Look(s).find(text)!!.bottom <= Look(s).find("Task added")!!.top)
        aboveTheMessage(Offline.SAVING_TEXT); s.save("save-1-saving")
        s.drive(SyncStatus.SAVING, 1); assertNotNull(Look(s).find(Offline.SAVING_TEXT))
        s.drive(SyncStatus.SAVED, 0)
        assertNotNull(Look(s).find("Saved in Drive")); aboveTheMessage(Offline.SAVED_TEXT); s.save("save-2-saved")
        val end = System.currentTimeMillis() + 20_000
        while (Look(s).find(Offline.SAVED_TEXT) != null && System.currentTimeMillis() < end) s.settle(20)
        assertNull("the note goes", Look(s).find(Offline.SAVED_TEXT)); assertNotNull("the line stays", Look(s).find("Saved in Drive"))
    }

    @Test fun aSaveThatFailsNeverSaysSaved() = Shot().use { s ->
        s.onUi { s.app.toast("Task added") }; s.drive(SyncStatus.SAVING, 1); s.drive(SyncStatus.ERROR, 1)
        assertNull(Look(s).find(Offline.SAVING_TEXT)); assertNull(Look(s).find(Offline.SAVED_TEXT)); assertNotNull(Look(s).find("Not saved to Drive")); s.save("save-3-failed")
    }

    @Test fun anEditWithoutAMessageChangesOnlyTheLine() = Shot().use { s ->
        s.drive(SyncStatus.SAVED, 0); s.drive(SyncStatus.SAVING, 1)
        assertNotNull(Look(s).find("Saving to Drive")); assertNull(Look(s).find(Offline.SAVING_TEXT))
        s.drive(SyncStatus.SAVED, 0); assertNotNull(Look(s).find("Saved in Drive")); assertNull(Look(s).find(Offline.SAVED_TEXT))
    }
}
