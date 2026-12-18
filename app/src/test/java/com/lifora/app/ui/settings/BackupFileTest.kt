package com.lifora.app.ui.settings

import com.lifora.app.domain.StateRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupFileTest {
    @Test fun roundTrip() {
        val s = StateRules.emptyState()
        val text = BackupFile.write(s)
        assertTrue(text.startsWith("{\n  \""))
        assertEquals(s.categories, BackupFile.read(text).categories)
    }

    @Test fun rejectsOtherFiles() {
        for (bad in listOf("not json", "[]", "{\"tasks\":[]}")) {
            try { BackupFile.read(bad); fail(bad) } catch (e: BackupError) { assertEquals("This file is not a Lifora backup.", e.message) }
        }
    }

    @Test fun name() = assertEquals("lifora-backup-2026-12-18.json", BackupFile.name("2026-12-18"))
}
