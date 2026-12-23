package com.lifora.app.data

import kotlinx.serialization.json.JsonObject

/** Where [StateStore] keeps the copy that a person's phones share. The app uses [DriveCopy]; tests can use their own. */
interface Remote {
    /**
     * The newest copy. [known] is the revision this phone had last (null: none yet).
     * Throws [ApiError]; it never answers [Copy.Empty] when it is not sure.
     */
    suspend fun read(known: String?): Copy

    /**
     * Saves [data] as the next copy after [known] and returns its revision, or null when another phone saved in between
     * (then [read], merge and try again). [origin] is written with it, see [Copy.Doc.origin].
     */
    suspend fun write(data: JsonObject, known: String?, origin: String?): String?

    /** After "Erase all data": deletes every older copy and every file that is not in [keepFiles]. */
    suspend fun forgetOld(known: String, keepFiles: Set<String>)
}

sealed interface Copy {
    /** Nothing newer than what this phone has. */
    data object Same : Copy
    /** Nothing is stored yet (or the person deleted it). */
    data object Empty : Copy
    /**
     * @property own this phone wrote it itself, right after the copy it knows, but never heard back (the connection dropped)
     * @property origin marks data that came from the same old Lifora account (up to 2.7), so two phones of one person know they hold the same things
     */
    data class Doc(val data: JsonObject, val rev: String, val own: Boolean = false, val origin: String? = null) : Copy
}
