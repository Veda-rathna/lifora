package com.lifora.app.domain

/** Which ?action= and ?view= values the app understands, ported from src/lib/urlActions.ts. Shortcuts must only use these. */
object UrlActions {
    val URL_ACTIONS = listOf("task", "expense", "income", "asset", "sub", "quick")
    val URL_VIEWS = listOf("today")
    /** Where a sign-in screen parks the link the app was opened with. Persisted name keeps "remember". */
    const val PENDING_URL_KEY = "remember.pendingUrl"
}
