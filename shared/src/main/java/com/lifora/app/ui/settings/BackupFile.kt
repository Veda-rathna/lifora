package com.lifora.app.ui.settings

import com.lifora.app.domain.APP
import com.lifora.app.core.LiforaJson
import com.lifora.app.core.toJson
import com.lifora.app.core.toState
import com.lifora.app.domain.StateRules
import com.lifora.app.model.State
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Why a file cannot be restored; [message] is shown to the person. */
class BackupError(message: String) : Exception(message)

/** The backup file (More.tsx exportJson, store.ts validateImport): the whole State as pretty-printed JSON. */
object BackupFile {
    private val pretty = Json { prettyPrint = true; prettyPrintIndent = "  " }

    fun name(today: String) = "${APP.lowercase()}-backup-$today.json"

    /** Like JSON.stringify(state, null, 2). */
    fun write(state: State): String = pretty.encodeToString(JsonElement.serializer(), state.toJson())

    /** The whole data as JSON (with fields this app does not know), pretty-printed. */
    fun write(raw: JsonObject): String = pretty.encodeToString(JsonElement.serializer(), raw)

    /** Reads a backup; throws [BackupError] with the words the web shows when the file is not one. */
    fun read(text: String): State = StateRules.normalize(readRaw(text).toState())

    /** Checks a backup and returns its JSON as it is (unknown fields kept), for [com.lifora.app.data.StateStore.replaceRaw]. */
    fun readRaw(text: String): JsonObject {
        val root = try { LiforaJson.parseToJsonElement(text) } catch (e: Exception) { throw BackupError("This file is not a $APP backup.") }
        if (root !is JsonObject || root["tasks"] !is JsonArray || root["assets"] !is JsonArray || root["subscriptions"] !is JsonArray) throw BackupError("This file is not a $APP backup.")
        try { root.toState() } catch (e: Exception) { throw BackupError("This file is not a $APP backup.") }
        return root
    }
}
