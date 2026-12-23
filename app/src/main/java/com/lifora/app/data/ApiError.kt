package com.lifora.app.data

/**
 * A call that failed, with words for the person. [status] is the HTTP answer, or one of these:
 * 0 = no connection; [SIGN_IN] = Google wants the person to sign in again; [FULL] = no room left in their Google Drive.
 */
class ApiError(val status: Int, message: String) : Exception(message) {
    companion object {
        const val SIGN_IN = 401
        const val FULL = 507
        fun offline() = ApiError(0, "No internet connection.")
        fun signIn() = ApiError(SIGN_IN, "Google needs you to sign in again.")
    }
}
