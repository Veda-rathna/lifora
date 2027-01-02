package com.lifora.app.data

import com.lifora.app.BuildConfig
import com.lifora.app.domain.APP
import com.lifora.app.platform.DEVICE
import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
import java.security.MessageDigest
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
    /**
     * Starts asking for the permission for the two files shared with Social Link (docs/TOGETHER.md); it opens only files Lifora makes or the person picks. [files]: the ids to pick,
     * on Google's file page; empty when Lifora makes them. That permission is asked for alone: Google takes no other one together with its file page.
     */
    suspend fun beginShared(email: String, files: List<String>): Step = throw ApiError.signIn()
    /** The answer of the page from [beginShared]: the ids of the files that were picked. */
    fun finishShared(answer: Intent?): List<String> = emptyList()
    /** A token for these two files. Throws [ApiError.SIGN_IN] when the person has not allowed that on this device. */
    suspend fun sharedToken(email: String): String = throw ApiError.signIn()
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

    private suspend fun authorize(email: String?, calendar: Boolean = false) = try { client.authorize(request(email, calendar)).await() } catch (e: ApiException) { throw told(e) } catch (e: CancellationException) { throw e } catch (e: Exception) { throw unknown() }

    override suspend fun begin(email: String?, calendar: Boolean): GoogleAccess.Step {
        val r = authorize(email, calendar)
        val page = r.pendingIntent
        return if (r.hasResolution() && page != null) GoogleAccess.Step.Ask(page) else GoogleAccess.Step.Token(checked(r))
    }

    override fun finish(answer: Intent?): String =
        try { checked(client.getAuthorizationResultFromIntent(answer)) } catch (e: ApiException) { throw told(e) } catch (e: Exception) { throw e as? ApiError ?: unknown() }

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

    private fun sharedRequest(email: String, files: List<String>) = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SHARED))).setAccount(Account(email, "com.google")).setOptOutIncludingGrantedScopes(true).apply {
        if (files.isNotEmpty()) {
            setPrompt(AuthorizationRequest.Prompt.CONSENT)
            addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_OAUTH_TRIGGER, "true")
            addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_ALLOW_MULTIPLE, "true")
            addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_FILE_IDS, files.joinToString(","))
        }
    }.build()
    private suspend fun authorizeShared(email: String, files: List<String>) =
        try { client.authorize(sharedRequest(email, files)).await() } catch (e: ApiException) { throw told(e) } catch (e: CancellationException) { throw e } catch (e: Exception) { throw unknown() }

    override suspend fun beginShared(email: String, files: List<String>): GoogleAccess.Step {
        val r = authorizeShared(email, files)
        val page = r.pendingIntent
        return if (r.hasResolution() && page != null) GoogleAccess.Step.Ask(page) else GoogleAccess.Step.Token(sharedOf(r))
    }

    override fun finishShared(answer: Intent?): List<String> = try {
        val r = client.getAuthorizationResultFromIntent(answer)
        sharedOf(r)
        r.tokenResponseParams?.getString("picked_file_ids").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    } catch (e: ApiException) { throw told(e) } catch (e: Exception) { throw e as? ApiError ?: unknown() }

    override suspend fun sharedToken(email: String): String {
        val r = authorizeShared(email, emptyList())
        if (r.hasResolution()) throw ApiError.signIn()
        return sharedOf(r)
    }

    private fun sharedOf(r: AuthorizationResult): String {
        if (SHARED !in r.grantedScopes) throw ApiError(403, "$APP was not allowed to use the shared files. Try again and leave that box ticked.")
        return r.accessToken ?: throw ApiError.signIn()
    }

    override suspend fun forget(token: String) { runCatching { client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await() } }

    private fun checked(r: AuthorizationResult): String {
        // Google's page has a tick box for the folder; without it nothing can be saved
        if (SCOPE !in r.grantedScopes) throw ApiError(403, "$APP was not allowed to use its folder in Google Drive. Try again and leave that box ticked.")
        return r.accessToken ?: throw ApiError.signIn()
    }

    /** What to tell about [e]. A version for trying out also shows all that Google said, and how Google sees this app: that is what has to be in the Google Cloud project, letter by letter. */
    private fun told(e: ApiException): ApiError {
        val plain = explain(e.statusCode, e.message)
        return if (BuildConfig.VERSION_NAME.endsWith("-test")) withDetails(plain, e, context.packageName, signature()) else plain
    }

    /** The SHA-1 of the key this app is signed with, as the Google Cloud Console writes it. */
    private fun signature(): String = if (Build.VERSION.SDK_INT < 28) "unknown" else runCatching {
        val p = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val cert = p.signingInfo!!.apkContentsSigners.first().toByteArray()
        MessageDigest.getInstance("SHA-1").digest(cert).joinToString(":") { "%02X".format(it) }
    }.getOrDefault("unknown")

    companion object {
        /** Only Lifora's own hidden folder, none of the person's files. */
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        /** Only files Lifora makes, or the person picks for it on Google's own page. For the two files shared with Social Link. */
        const val SHARED = "https://www.googleapis.com/auth/drive.file"
        /** Making calendars of its own and filling them. It does not open any other calendar of the person, not even for reading. */
        const val CALENDAR = "https://www.googleapis.com/auth/calendar.app.created"

        /** Anything Play services throws that is not one of its own errors (it is being updated, was stopped...): the app must go on without Drive. */
        private fun unknown() = ApiError(500, "Google did not answer as expected. Please try again.")

        /** Code 16 can also mean that Google refused the account, so here it is never taken for a page the person closed. */
        internal fun withDetails(plain: ApiError, e: ApiException, app: String, sha1: String) = ApiError(
            if (plain.status == CANCELLED && e.statusCode != 12501) 500 else plain.status,
            listOfNotNull(
                plain.message + "\n", "What Google said: ${e.message?.trim()?.ifEmpty { null } ?: "nothing"}", "Code: ${e.statusCode} (${CommonStatusCodes.getStatusCodeString(e.statusCode)})",
                e.cause?.let { "Cause: $it" }, "App: $app", "SHA-1: $sha1",
            ).joinToString("\n"),
        )

        /** Google Play services' error numbers in the person's words. */
        internal fun explain(code: Int, message: String?): ApiError = when {
            code == CommonStatusCodes.NETWORK_ERROR || code == CommonStatusCodes.TIMEOUT -> ApiError.offline()
            code == CommonStatusCodes.CANCELED || code == 12501 -> ApiError(CANCELLED, "Google Drive was not connected.")
            // this package name and signing key are not registered in the Google Cloud project (docs/GOOGLE_DRIVE.md)
            code == CommonStatusCodes.DEVELOPER_ERROR || message.orEmpty().contains("28444") -> ApiError(NOT_SET_UP, "Google sign-in is not set up for this version of $APP yet. You can use $APP on this $DEVICE meanwhile.")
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
