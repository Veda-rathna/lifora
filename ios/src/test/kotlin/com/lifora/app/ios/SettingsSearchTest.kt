package com.lifora.app.ios

import com.lifora.app.ui.settings.OPTIONS
import com.lifora.app.ui.settings.findSettings
import kotlin.test.Test
import kotlin.test.assertEquals

/** The search of Settings with the iPhone's own way to cut words, which "Search everything" uses too. */
class SettingsSearchTest {
    @Test fun findsEveryOptionByItsName() {
        assertEquals(emptyList<String>(), findSettings("").map { it.label })
        for (o in OPTIONS) assertEquals(o.label, findSettings(o.label).first().label)
        assertEquals("Google Drive", findSettings("sign out").first().label)
    }
}
