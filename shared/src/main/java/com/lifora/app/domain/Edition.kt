package com.lifora.app.domain

import com.lifora.app.platform.MONEY_APP

/**
 * Which of the two apps this is. Lifora is about life and shows nothing about money ([LifeOnly]); "Money" is built from the same code and shows only that (docs/MONEY_APP.md).
 * They are two apps on the phone, each with its own data, and neither can see the other's.
 */
object Edition {
    /** True in the app Money. Changed only by tests. */
    var money: Boolean = MONEY_APP

    /** Whether the data can be kept in Google Drive. Google knows an app by its id, and Money is not registered there yet. */
    val google get() = !money
}

/** What the app calls itself. Text that stands in a constant says "Lifora" and goes through [named] when it is shown. */
val APP: String get() = if (Edition.money) "Money" else "Lifora"

fun String.named(): String = if (Edition.money) replace("Lifora", APP) else this
