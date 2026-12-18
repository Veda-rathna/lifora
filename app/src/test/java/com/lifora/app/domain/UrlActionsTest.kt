package com.lifora.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** The web manifest test checks its shortcuts against these lists; on Android the lists themselves are pinned. */
class UrlActionsTest {
    @Test fun knownActionsViewsAndKey() {
        assertEquals(listOf("task", "expense", "income", "asset", "sub", "quick"), UrlActions.URL_ACTIONS)
        assertEquals(listOf("today"), UrlActions.URL_VIEWS)
        assertEquals("remember.pendingUrl", UrlActions.PENDING_URL_KEY)
    }
}
