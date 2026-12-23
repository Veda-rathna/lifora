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
import kotlinx.coroutines.launch

/** Connecting Google Drive: [start] it; [busy] from the tap until it worked or not. */
class GoogleConnect internal constructor(private val onStart: (String?) -> Unit) {
    var busy by mutableStateOf(false)
        internal set

    /** [email]: the account to sign in to again; null lets the person pick one. */
    fun start(email: String? = null) { if (!busy) onStart(email) }
}

/** Google's own page asks for the account and the permission; [onDone] gets null when Drive is connected, else what went wrong. */
@Composable
fun rememberGoogleConnect(session: Session, onDone: (ApiError?) -> Unit): GoogleConnect {
    val scope = rememberCoroutineScope()
    val done by rememberUpdatedState(onDone)
    return remember(session) {
        lateinit var me: GoogleConnect
        me = GoogleConnect { email ->
            me.busy = true
            scope.launch {
                val problem = try { session.connect(session.google.signIn(email)); session.google.keep(); null }
                catch (e: ApiError) { session.google.drop(); e }
                finally { me.busy = false }
                done(problem)
            }
        }
        me
    }
}
