package com.lifora.app.data

import android.content.Context
import com.lifora.app.core.LiforaJson
import com.lifora.app.domain.StateRules
import com.lifora.app.model.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Who is signed in, and their data store. Offline, a person who signed in before goes straight in. */
class Session(private val context: Context, val api: Api, private val cookies: PrefsCookieJar) {
    sealed interface Auth {
        data object Checking : Auth
        data object SignedOut : Auth
        data class SignedIn(val user: User, val store: StateStore) : Auth
        data class Failed(val message: String) : Auth
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences("lifora.session", Context.MODE_PRIVATE)
    private val _auth = MutableStateFlow<Auth>(Auth.Checking)
    val auth: StateFlow<Auth> = _auth.asStateFlow()

    init {
        savedUser()?.let { signedIn(it) }
        check()
    }

    /** Asks the server who is signed in (on start and on "Try again"). */
    fun check() = scope.launch {
        try {
            val u = api.me()
            if ((_auth.value as? Auth.SignedIn)?.user?.id != u.id) signedIn(u)
            saveUser(u)
        } catch (e: ApiError) {
            when {
                e.status == 401 -> signedOutLocally()
                _auth.value !is Auth.SignedIn -> _auth.value = Auth.Failed(if (e.status == 0) "No internet connection. Connect and try again." else e.message ?: "Error")
            }
        }
    }

    suspend fun login(email: String, password: String) { val u = api.login(email.trim(), password); saveUser(u); signedIn(u) }
    suspend fun signup(email: String, password: String, name: String) { val u = api.signup(email.trim(), password, name.trim()); saveUser(u); signedIn(u) }

    /** Saves what is left, then signs out. Returns false (and stays signed in) when unsaved edits would be lost and [force] is false. */
    suspend fun signOut(force: Boolean = false): Boolean {
        val s = _auth.value as? Auth.SignedIn
        if (s != null && !s.store.flush() && !force) return false
        runCatching { api.logout() }
        s?.store?.clearCache()
        signedOutLocally()
        return true
    }

    private fun signedIn(u: User) {
        val dir = File(context.filesDir, "data").apply { mkdirs() }
        val store = StateStore(api, File(dir, "cache-${u.id}.json"), scope, normalize = StateRules::normalize, onSignedOut = { signedOutLocally() })
        _auth.value = Auth.SignedIn(u, store)
        store.refresh()
    }

    private fun signedOutLocally() {
        prefs.edit().remove("user").apply()
        cookies.clear()
        _auth.value = Auth.SignedOut
    }

    private fun savedUser(): User? = prefs.getString("user", null)?.let { runCatching { LiforaJson.decodeFromString(User.serializer(), it) }.getOrNull() }
    private fun saveUser(u: User) = prefs.edit().putString("user", LiforaJson.encodeToString(User.serializer(), u)).apply()
}
