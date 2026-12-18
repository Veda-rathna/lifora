package com.lifora.app

import android.content.Context
import android.content.Intent
import com.lifora.app.domain.Launch
import com.lifora.app.domain.LaunchRequest
import com.lifora.app.domain.UrlActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Name of the string extra other parts of the app (reminder notifications) put on the MainActivity intent: a query like "tab=tasks&focus=ID" or a link. */
const val EXTRA_OPEN = "lifora.open"

/** What the main intent asks for: a link (ACTION_VIEW), a launcher shortcut (same links) or the [EXTRA_OPEN] extra. Null when it asks for nothing. */
fun Intent.toLaunchRequest(webHost: String? = webHostOf(BuildConfig.API_BASE)): LaunchRequest? {
    // reopened from the recent-apps list: Android hands back the intent that first started the task (a notification,
    // a shortcut, a link) and it was already opened then
    if (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    val fromExtra = Launch.fromOpenExtra(getStringExtra(EXTRA_OPEN))
    val d = data
    val fromLink = if (action == Intent.ACTION_VIEW && d != null) Launch.fromUri(d.scheme, d.host, d.encodedQuery, webHost) else null
    return fromLink ?: fromExtra
}

fun webHostOf(base: String): String? = runCatching { java.net.URI(base).host }.getOrNull()

/**
 * Where a link waits until the app can use it: the main screen takes [pending] once the person is signed in and the data is
 * loaded; the sign-in return is taken by [signIn] at any time. While waiting, the link is also kept on disk, so it
 * survives a sign-in and a restart (web: sessionStorage "remember.pendingUrl").
 */
class LaunchInbox(context: Context?) {
    private val prefs = context?.getSharedPreferences("lifora.launch", Context.MODE_PRIVATE)
    private val _pending = MutableStateFlow(prefs?.getString(UrlActions.PENDING_URL_KEY, null)?.let { Launch.fromQuery(it) })
    val pending: StateFlow<LaunchRequest?> = _pending.asStateFlow()
    private val _signIn = MutableStateFlow<LaunchRequest?>(null)
    val signIn: StateFlow<LaunchRequest?> = _signIn.asStateFlow()

    fun post(r: LaunchRequest) {
        if (r.isSignIn) _signIn.value = r
        val shell = r.forShell
        if (!shell.isEmpty) {
            _pending.value = shell
            prefs?.edit()?.putString(UrlActions.PENDING_URL_KEY, shell.toQuery())?.apply()
        }
    }

    fun postIntent(i: Intent) { i.toLaunchRequest()?.let(::post) }

    /** Marks the pending link as used. */
    fun clearPending() { _pending.value = null; prefs?.edit()?.remove(UrlActions.PENDING_URL_KEY)?.apply() }
    fun clearSignIn() { _signIn.value = null }
}
