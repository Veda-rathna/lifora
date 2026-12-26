package com.lifora.app

import android.content.Context
import android.content.Intent
import com.lifora.app.domain.Launch
import com.lifora.app.domain.LaunchRequest
import com.lifora.app.domain.UrlActions
import com.lifora.app.tile.tileRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Name of the string extra other parts of the app (reminder notifications) put on the MainActivity intent: a query like "tab=tasks&focus=ID" or a link. */
const val EXTRA_OPEN = "lifora.open"

/** What the main intent asks for: a link (ACTION_VIEW), a launcher shortcut (same links), a button of Quick Settings that was held or the [EXTRA_OPEN] extra. Null when it asks for nothing. */
fun Intent.toLaunchRequest(): LaunchRequest? {
    // reopened from the recent-apps list: Android hands back the intent that first started the task (a notification,
    // a shortcut, a link) and it was already opened then
    if (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    tileRequest(this)?.let { return it }
    val fromExtra = Launch.fromOpenExtra(getStringExtra(EXTRA_OPEN))
    val d = data
    val fromLink = if (action == Intent.ACTION_VIEW && d != null) Launch.fromUri(d.scheme, d.host, d.encodedQuery) else null
    return fromLink ?: fromExtra
}

/**
 * Where a link waits until the app can use it: the main screen takes [pending] once the person is signed in and the data is
 * loaded. While waiting, the link is also kept on disk, so it survives a sign-in and a restart.
 */
class LaunchInbox(context: Context?) {
    private val prefs = context?.getSharedPreferences("lifora.launch", Context.MODE_PRIVATE)
    private val _pending = MutableStateFlow(prefs?.getString(UrlActions.PENDING_URL_KEY, null)?.let { Launch.fromQuery(it) })
    val pending: StateFlow<LaunchRequest?> = _pending.asStateFlow()

    fun post(r: LaunchRequest) {
        if (!r.isEmpty) {
            _pending.value = r
            prefs?.edit()?.putString(UrlActions.PENDING_URL_KEY, r.toQuery())?.apply()
        }
    }

    fun postIntent(i: Intent) { i.toLaunchRequest()?.let(::post) }

    /** Marks the pending link as used. */
    fun clearPending() { _pending.value = null; prefs?.edit()?.remove(UrlActions.PENDING_URL_KEY)?.apply() }
}
