package com.lifora.app.ui.login

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.lifora.app.data.ApiError
import com.lifora.app.data.Session
import com.lifora.app.ui.components.GlassAsk
import kotlinx.coroutines.launch

/** Connecting Google Drive: [start] it; [busy] from the click until it worked or not. */
class GoogleConnect internal constructor(private val onStart: (String?, Boolean) -> Unit) {
    var busy by mutableStateOf(false)
        internal set
    /** The browser is open and Lifora waits for it. */
    internal var browser by mutableStateOf(false)

    /** [email]: the account to sign in to again; null lets the person pick one. [calendar]: also ask for the permission to make a Lifora calendar. */
    fun start(email: String? = null, calendar: Boolean = false) { if (!busy) onStart(email, calendar) }
}

/** Google's own page opens in the person's browser; [onDone] gets null when Drive is connected, else what went wrong. */
@Composable
fun rememberGoogleConnect(session: Session, onDone: (ApiError?) -> Unit): GoogleConnect {
    val scope = rememberCoroutineScope()
    val done by rememberUpdatedState(onDone)
    val c = remember(session) {
        lateinit var me: GoogleConnect
        me = GoogleConnect { email, calendar ->
            me.busy = true; me.browser = true
            scope.launch {
                val problem = try {
                    val token = session.google.signIn(email, calendar)
                    me.browser = false
                    com.lifora.app.showWindow()
                    session.connect(token)
                    session.google.keep()
                    null
                } catch (e: ApiError) { session.google.drop(); e }
                finally { me.busy = false; me.browser = false }
                done(problem)
            }
        }
        me
    }
    if (c.browser) GlassAsk("Continue in your browser", "Google's page is open there. Lifora goes on by itself once you agree.", ok = "Cancel", cancel = null, danger = false, onOk = { session.google.cancel() }, onCancel = { session.google.cancel() })
    return c
}
