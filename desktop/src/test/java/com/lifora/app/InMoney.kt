package com.lifora.app

import com.lifora.app.domain.Edition
import com.lifora.app.domain.Together
import org.junit.rules.ExternalResource

/** For the tests of the pages that only the app Money has (docs/MONEY_APP.md). It is not on the computer yet; its pages are, and stay checked. */
class InMoney : ExternalResource() {
    private var was = Together.on
    public override fun before() { was = Together.on; Edition.money = true; Together.on = false }
    public override fun after() { Edition.money = false; Together.on = was }
}

/** The same for one part of a test. */
fun <T> inMoney(f: () -> T): T { Edition.money = true; try { return f() } finally { Edition.money = false } }
