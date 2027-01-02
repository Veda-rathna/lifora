package com.lifora.app

import com.lifora.app.domain.Edition

/** Runs [f] as the app Money. It stands here because the iPhone runs the tests of this folder too, and has no rules of JUnit. */
fun <T> inMoney(f: () -> T): T { Edition.money = true; try { return f() } finally { Edition.money = false } }
