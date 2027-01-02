package com.lifora.app

import com.lifora.app.domain.Edition
import com.lifora.app.domain.Together
import org.junit.rules.ExternalResource

/** For the tests of what only the app Money has (docs/MONEY_APP.md): in them the code runs as Money. For a part of one there is [inMoney] (domain/InMoney.kt). */
class InMoney : ExternalResource() {
    private var was = Together.on
    public override fun before() { was = Together.on; Edition.money = true; Together.on = false }
    public override fun after() { Edition.money = false; Together.on = was }
}
