package com.lifora.app.shots

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.lifora.app.data.Api
import com.lifora.app.data.PrefsCookieJar
import com.lifora.app.data.Session
import com.lifora.app.data.StateStore
import com.lifora.app.model.State
import com.lifora.app.model.User
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.LiforaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.robolectric.RuntimeEnvironment
import java.io.File

/** Renders screens offline with given data and saves PNGs under app/build/outputs/roborazzi/. */
object Harness {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    val user = User("shot-user", "asha@example.com", "Asha")

    /** A store that never reaches a server (an address that refuses at once) holding [state]. */
    fun store(state: State): StateStore {
        val s = StateStore(Api("http://127.0.0.1:9", PrefsCookieJar(ctx)), File.createTempFile("shot", ".json").apply { delete() },
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), saveDelayMs = Long.MAX_VALUE / 4)
        s.replace(state)
        return s
    }

    fun session(): Session = Session(ctx, Api("http://127.0.0.1:9", PrefsCookieJar(ctx)), PrefsCookieJar(ctx))

    fun shoot(device: Device, name: String, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(device.qualifiers)
        if (device == Device.FONT_LARGE_360) RuntimeEnvironment.setFontScale(1.3f) else RuntimeEnvironment.setFontScale(1f)
        captureRoboImage("build/outputs/roborazzi/${device.name.lowercase()}/$name.png") {
            LiforaTheme { content() }
        }
    }

    /** The whole app on [route] (a tab route, e.g. "money") with [state]. */
    fun shootApp(device: Device, name: String, state: State, route: String) {
        val st = store(state)
        val ses = session()
        shoot(device, name) { AppShell(ses, user, st, startRoute = route) }
    }
}
