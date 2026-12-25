package com.lifora.app.data

import com.lifora.app.platform.DEVICE
import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Permission from Google to use Lifora's own hidden folder in the person's Drive. The app keeps no password and no long-lived key. */
interface GoogleAccess {
    /** Either a token, or the Google page the person has to go through first. */
    sealed interface Step {
        data class Token(val token: String) : Step
        data class Ask(val page: PendingIntent) : Step
    }

    /** Starts connecting. [email]: the account to use again; null lets the person pick one. [calendar]: ask for Google Calendar as well. */
    suspend fun begin(email: String?, calendar: Boolean): Step
    /** The answer of the page from [begin]. */
    fun finish(answer: Intent?): String
    /** A token for [email] without showing anything. Throws [ApiError.SIGN_IN] when the person has to agree again. */
    suspend fun token(email: String): String
    /** As [token], and it may be used for Lifora's calendar. Throws [ApiError.SIGN_IN] when the person has not allowed that on this device. */
    suspend fun calendarToken(email: String): String
    /** Google refused [token]: the next one must be new. */
    suspend fun forget(token: String)
    /** Signed out. Google Play services keeps the permission, there is nothing to forget here. */
    suspend fun leave() {}
}

/** [GoogleAccess] through Google Play services. */
class PlayGoogleAccess(private val context: Context) : GoogleAccess {
    private val client by lazy { Identity.getAuthorizationClient(context) }

    private fun request(email: String?, calendar: Boolean) = AuthorizationRequest.builder().setRequestedScopes(listOfNotNull(Scope(SCOPE), if (calendar) Scope(CALENDAR) else null)).apply {
        if (email != null) setAccount(Account(email, "com.google")) else setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
    }.build()

    private suspend fun authorize(email: String?, calendar: Boolean = false) = try { client.authorize(request(email, calendar)).await() } catch (e: ApiException) { throw explain(e.statusCode, e.message) } catch (e: CancellationException) { throw e } catch (e: Exception) { throw unknown() }

    override suspend fun begin(email: String?, calendar: Boolean): GoogleAccess.Step {
        val r = authorize(email, calendar)
        val page = r.pendingIntent
        return if (r.hasResolution() && page != null) GoogleAccess.Step.Ask(page) else GoogleAccess.Step.Token(checked(r))
    }

    override fun finish(answer: Intent?): String =
        try { checked(client.getAuthorizationResultFromIntent(answer)) } catch (e: ApiException) { throw explain(e.statusCode, e.message) } catch (e: Exception) { throw e as? ApiError ?: unknown() }

    override suspend fun token(email: String): String {
        val r = authorize(email)
        if (r.hasResolution()) throw ApiError.signIn()
        return r.accessToken ?: throw ApiError.signIn()
    }

    override suspend fun calendarToken(email: String): String {
        val r = authorize(email, calendar = true)
        if (r.hasResolution() || CALENDAR !in r.grantedScopes) throw ApiError.signIn()
        return r.accessToken ?: throw ApiError.signIn()
    }

    override suspend fun forget(token: String) { runCatching { client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await() } }

    private fun checked(r: AuthorizationResult): String {
        // Google's page has a tick box for the folder; without it nothing can be saved
        if (SCOPE !in r.grantedScopes) throw ApiError(403, "Lifora was not allowed to use its folder in Google Drive. Try again and leave that box ticked.")
        return r.accessToken ?: throw ApiError.signIn()
    }

    companion object {
        /** Only Lifora's own hidden folder, none of the person's files. */
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        /** Making calendars of its own and filling them. It does not open any other calendar of the person, not even for reading. */
        const val CALENDAR = "https://www.googleapis.com/auth/calendar.app.created"

        /** Anything Play services throws that is not one of its own errors (it is being updated, was stopped...): the app must go on without Drive. */
        private fun unknown() = ApiError(500, "Google did not answer as expected. Please try again.")

        /** Google Play services' error numbers in the person's words. */
        internal fun explain(code: Int, message: String?): ApiError = when {
            code == CommonStatusCodes.NETWORK_ERROR || code == CommonStatusCodes.TIMEOUT -> ApiError.offline()
            code == CommonStatusCodes.CANCELED || code == 12501 -> ApiError(CANCELLED, "Google Drive was not connected.")
            // this package name and signing key are not registered in the Google Cloud project (docs/GOOGLE_DRIVE.md)
            code == CommonStatusCodes.DEVELOPER_ERROR || message.orEmpty().contains("28444") -> ApiError(NOT_SET_UP, "Google sign-in is not set up for this version of Lifora yet. You can use Lifora on this $DEVICE meanwhile.")
            code == CommonStatusCodes.SIGN_IN_REQUIRED || code == CommonStatusCodes.INVALID_ACCOUNT || code == CommonStatusCodes.RESOLUTION_REQUIRED -> ApiError.signIn()
            code in 1..3 || code == 9 || code == CommonStatusCodes.API_NOT_CONNECTED -> ApiError(NOT_SET_UP, "This needs Google Play services, which are missing or out of date on this $DEVICE.")
            else -> ApiError(500, "Google did not answer as expected ($code). Please try again.")
        }

        const val CANCELLED = ApiError.CANCELLED
        const val NOT_SET_UP = 501
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnCompleteListener { t -> val e = t.exception; if (e != null) c.resumeWithException(e) else if (t.isCanceled) c.cancel() else c.resume(t.result) }
}
