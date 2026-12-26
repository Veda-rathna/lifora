package com.lifora.app.shots

import com.github.takahirom.roborazzi.captureRoboImage
import com.lifora.app.domain.Dates
import com.lifora.app.ui.money.ChartCategories
import com.lifora.app.ui.money.MoneyScreen
import com.lifora.app.ui.money.spentByCategory
import com.lifora.app.ui.theme.LiforaTheme
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Every Money page on a phone as tall as the page, so that its donut chart is in the picture wherever it stands. Pictures: build/outputs/roborazzi/donuts. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class DonutShots {
    @Before fun pin() { Dates.clock = { LocalDate.of(2026, 12, 18) } }
    @After fun unpin() { Dates.clock = { LocalDate.now() } }

    private val views = listOf("overview", "expenses", "report", "bills", "subs", "budgets", "income", "received", "accounts", "networth", "goals", "owed", "groups", "g1", "trading")

    private fun shoot(name: String, width: Int, height: Int, words: Float) {
        val state = dataState().let { it.copy(settings = it.settings.copy(guideDone = true)) }
        for (v in views) {
            RuntimeEnvironment.setQualifiers("w${width}dp-h${height}dp-port-xhdpi")
            RuntimeEnvironment.setFontScale(words)
            captureRoboImage("build/outputs/roborazzi/donuts/$name-$v.png") { LiforaTheme { MoneyHost(state) { MoneyScreen(v) } } }
        }
    }

    /** The box for choosing the categories, over the page. */
    @Test fun choosing() {
        val state = dataState().let { it.copy(settings = it.settings.copy(guideDone = true, chartCategories = it.categories.take(3).map { c -> c.id })) }
        for ((name, width, words) in listOf(Triple("usual", 360, 1f), Triple("large", 320, 2f))) {
            RuntimeEnvironment.setQualifiers("w${width}dp-h900dp-port-xhdpi"); RuntimeEnvironment.setFontScale(words)
            captureRoboImage("build/outputs/roborazzi/donuts/$name-choosing.png") {
                LiforaTheme { MoneyHost(state) { ChartCategories(spentByCategory(state, com.lifora.app.domain.Finance.periodRange("month", "2026-12-18")), state) {} } }
            }
        }
    }

    @Test fun usual() = shoot("usual", 360, 1900, 1f)
    @Test fun largeWords() = shoot("large", 320, 3000, 2f)
}
