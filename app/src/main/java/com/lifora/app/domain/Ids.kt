package com.lifora.app.domain

/** New ids, like the web app's uid() (engine.ts): a random UUID. */
object Ids {
    fun uid(): String = java.util.UUID.randomUUID().toString()
}
