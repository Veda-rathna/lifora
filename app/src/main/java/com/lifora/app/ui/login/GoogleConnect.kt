package com.lifora.app.ui.login

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.lifora.app.data.ApiError
import com.lifora.app.data.GoogleAccess
import com.lifora.app.data.PlayGoogleAccess
import com.lifora.app.data.Session
import kotlinx.coroutines.launch

/** Connecting Google Drive: [start] it; [busy] from the tap until it worked or not. */
class GoogleConnect internal constructor(private val onStart: (String?, Boolean) -> Unit) {
    var busy by mutableStateOf(false)
        internal set

    /** [email]: the account to sign in to again; null lets the person pick one. [calendar]: also ask for the permission to make a Lifora calendar. */
    fun start(email: String? = null, calendar: Boolean = false) { if (!busy) onStart(email, calendar) }
}

/** Google's own page asks for the account and the permission; [onDone] gets null when Drive is connected, else what went wrong. */
@Composable
fun rememberGoogleConnect(session: Session, onDone: (ApiError?) -> Unit): GoogleConnect {
    val scope = rememberCoroutineScope()
    val done by rememberUpdatedState(onDone)
    var c: GoogleConnect? by remember { mutableStateOf(null) }

    fun finish(token: suspend () -> String) {
        c?.busy = true
        scope.launch {
            val problem = try { session.connect(token()); null } catch (e: ApiError) { e }
            c?.busy = false
            done(problem)
        }
    }

    val page = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode != Activity.RESULT_OK && r.data == null) { c?.busy = false; done(ApiError(PlayGoogleAccess.CANCELLED, "Google Drive was not connected.")) }
        else finish { session.google.finish(r.data) }
    }

    return remember(session) {
        GoogleConnect { email, calendar ->
            c?.busy = true
            scope.launch {
                try {
                    when (val s = session.google.begin(email, calendar)) {
                        is GoogleAccess.Step.Token -> finish { s.token }
                        is GoogleAccess.Step.Ask -> { com.lifora.app.ui.shell.AppLock.errand(); page.launch(IntentSenderRequest.Builder(s.page.intentSender).build()) }
                    }
                } catch (e: ApiError) { c?.busy = false; done(e) }
            }
        }.also { c = it }
    }
}

/**
 * Google's page for the two files shared with Social Link: the permission alone, or with the ids of the files to pick. [onDone] gets the picked ids (none when Lifora makes the
 * files itself), or an [ApiError].
 */
@Composable
fun rememberSharedAccess(session: Session, onDone: (Result<List<String>>) -> Unit): (List<String>) -> Unit {
    val scope = rememberCoroutineScope()
    val done by rememberUpdatedState(onDone)
    val page = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        done(
            if (r.resultCode != Activity.RESULT_OK && r.data == null) Result.failure(ApiError(PlayGoogleAccess.CANCELLED, "Social Link was not connected."))
            else try { Result.success(session.google.finishShared(r.data)) } catch (e: ApiError) { Result.failure(e) },
        )
    }
    return remember(session) {
        { files ->
            scope.launch {
                val email = (session.auth.value as? Session.Auth.SignedIn)?.user?.email.orEmpty()
                try {
                    when (val s = session.google.beginShared(email, files)) {
                        is GoogleAccess.Step.Token -> done(Result.success(emptyList()))
                        is GoogleAccess.Step.Ask -> { com.lifora.app.ui.shell.AppLock.errand(); page.launch(IntentSenderRequest.Builder(s.page.intentSender).build()) }
                    }
                } catch (e: ApiError) { done(Result.failure(e)) }
            }
        }
    }
}
