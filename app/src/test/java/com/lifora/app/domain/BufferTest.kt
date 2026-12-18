package com.lifora.app.domain

import com.lifora.app.model.Task
import org.junit.Assert.assertEquals
import org.junit.Test

class BufferTest {
    private val REF = "2026-12-16"
    private fun t(dueDate: String? = null, deadline: String? = null, status: String = "active") = Task(id = "t", title = "T", dueDate = dueDate, deadline = deadline, status = status)

    @Test fun aimDateIsDeadlineMinusBufferNotBeforeToday() {
        assertEquals("2026-12-23", Buffer.aimDate("2026-12-25T23:59", null, REF))
        assertEquals("2026-12-20", Buffer.aimDate("2026-12-25", 5, REF))
        assertEquals(REF, Buffer.aimDate("2026-12-17", 5, REF))
        assertEquals("2026-12-25", Buffer.aimDate("2026-12-25", 0, REF))
    }

    @Test fun bufferState() {
        assertEquals("ok", Buffer.bufferState(t("2026-12-20"), REF))
        assertEquals("ok", Buffer.bufferState(t("2026-12-20", "2026-12-25T23:59"), REF))
        assertEquals("buffer", Buffer.bufferState(t("2026-12-14", "2026-12-18T23:59"), REF))
        assertEquals("buffer", Buffer.bufferState(t("2026-12-14", "2026-12-16T09:00"), REF))
        assertEquals("late", Buffer.bufferState(t("2026-12-10", "2026-12-15"), REF))
        assertEquals("ok", Buffer.bufferState(t("2026-12-14", "2026-12-18", "done"), REF))
    }

    @Test fun bufferOfClamps() {
        assertEquals(2, Buffer.bufferOf(null)); assertEquals(0, Buffer.bufferOf(-3)); assertEquals(30, Buffer.bufferOf(99))
    }
}
