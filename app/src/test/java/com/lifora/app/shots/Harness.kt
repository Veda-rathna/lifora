package com.lifora.app.shots

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.lifora.app.data.Session
import com.lifora.app.data.StateStore
import com.lifora.app.model.State
import com.lifora.app.model.User
import com.lifora.app.ui.shell.AppShell
import com.lifora.app.ui.theme.Accent
import com.lifora.app.ui.theme.Appearance
import com.lifora.app.ui.theme.LiforaTheme
import com.lifora.app.ui.theme.Look
import com.lifora.app.ui.theme.Shade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.lifora.app.data.SyncStatus
import org.robolectric.RuntimeEnvironment
import java.io.File

/** Renders screens offline with given data and saves PNGs under app/build/outputs/roborazzi/. */
object Harness {
    // else every test begins with the release notes; WhatsNewTest turns them on
    init { com.lifora.app.ui.shell.WhatsNew.shows = false; com.lifora.app.data.RateBook.asks = false }
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    val user = User("shot-user", "asha@example.com", "Asha")

    /** Drive as seen from a phone that never gets an answer. */
    private object NoDrive : com.lifora.app.data.Remote {
        override suspend fun read(known: String?) = throw com.lifora.app.data.ApiError.offline()
        override suspend fun write(data: kotlinx.serialization.json.JsonObject, known: String?, origin: String?) = throw com.lifora.app.data.ApiError.offline()
        override suspend fun forgetOld(known: String, keepFiles: Set<String>) = Unit
    }

    /** A store holding [state], with a Google Drive that never answers (or none, when [phoneOnly]). */
    fun store(state: State, synced: Boolean = CLEAN, phoneOnly: Boolean = false): StateStore {
        val s = StateStore(File.createTempFile("shot", ".json").apply { delete() }, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            if (phoneOnly) null else NoDrive, saveDelayMs = Long.MAX_VALUE / 4)
        s.startEmpty()
        s.replace(state)
        if (synced) showAsSynced(s)
        return s
    }

    /**
     * README pictures: LIFORA_CLEAN_SHOTS=1 shows every screen as if it had just synced (no "Loading" chip, no
     * offline bar). The rig has no server, so without this the sync state of a fresh, unsaved copy shows.
     */
    private val CLEAN = System.getenv("LIFORA_CLEAN_SHOTS") == "1"

    /** Robolectric's phone has no network by default, which shows the offline bar. */
    fun online() {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        org.robolectric.Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
    }

    @Suppress("UNCHECKED_CAST")
    fun showAsSynced(s: StateStore, shown: SyncStatus = SyncStatus.SAVED) {
        fun <T> flow(name: String) = StateStore::class.java.getDeclaredField(name).apply { isAccessible = true }.get(s) as MutableStateFlow<T>
        val status = flow<SyncStatus>("_status")
        val pending = flow<Int>("_pending")
        status.value = shown; pending.value = 0
        flow<String?>("_lastSynced").value = java.time.Instant.now().minusSeconds(60).toString()
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            status.collect { if (it != shown) status.value = shown }
        }
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            pending.collect { if (it != 0) pending.value = 0 }
        }
    }

    fun session(): Session = Session(ctx)

    /** What a new installation starts with, so the pictures of the README and the website show that. */
    const val NEW = "flat-dark"
    /** Draw the README pages in another look: LIFORA_LOOK=flat-light, flat-dark-pink with a main colour, glass-dark-pink-plain or -gradient with that background, into the folder looks/<name>. */
    val LOOK: String? = System.getenv("LIFORA_LOOK")?.lowercase()?.takeIf { it.isNotBlank() }
    fun wearLook(usual: String = "glass-dark") {
        val (look, shade, accent, page) = (LOOK ?: usual).split("-") + listOf("", "")
        val prefs = com.lifora.app.ui.shell.UiPrefs(ctx)
        Appearance.set(prefs, Look.entries.first { it.id == look })
        Appearance.set(prefs, Shade.entries.first { it.id == shade })
        Appearance.setAccent(prefs, Accent.entries.find { it.id == accent })
        if (page.isNotEmpty()) Appearance.setGradient(prefs, page == "gradient")
    }

    /** Draw only some sizes: LIFORA_SHOT_DEVICES=galaxy_360,tablet_800 (all of them when not set). */
    private val ONLY = System.getenv("LIFORA_SHOT_DEVICES")?.lowercase()?.split(",")?.filter { it.isNotBlank() }.orEmpty()

    fun shoot(device: Device, name: String, content: @Composable () -> Unit) {
        if (ONLY.isNotEmpty() && device.name.lowercase() !in ONLY) return
        RuntimeEnvironment.setQualifiers(device.qualifiers)
        if (device == Device.FONT_LARGE_360) RuntimeEnvironment.setFontScale(1.3f) else RuntimeEnvironment.setFontScale(1f)
        if (CLEAN) { online(); wearLook(NEW) }
        captureRoboImage("build/outputs/roborazzi/${device.name.lowercase()}/$name.png") {
            LiforaTheme { content() }
        }
    }

    /** The whole app on [route] (a tab route, e.g. "money") with [state]. */
    fun shootApp(device: Device, name: String, state: State, route: String, st: StateStore = store(state), user: User = this.user) {
        val ses = session()
        shoot(device, name) { AppShell(ses, user, st, startRoute = route) }
    }
}
