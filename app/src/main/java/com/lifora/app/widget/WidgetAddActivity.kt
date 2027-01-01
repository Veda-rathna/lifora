package com.lifora.app.widget

import com.lifora.app.platform.LINK_SCHEME
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.lifora.app.data.Session
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Launch
import com.lifora.app.session
import com.lifora.app.ui.add.AddHost
import com.lifora.app.ui.components.GlassAsk
import com.lifora.app.ui.shell.AppController
import com.lifora.app.ui.shell.LocalApp
import com.lifora.app.ui.sheets.ModalHost
import com.lifora.app.ui.theme.LiforaTheme

/**
 * The add buttons of the widgets: the app's own form in a box over the home screen, which closes after Save. A launcher draws the widgets
 * and lets nobody type in them, so this is as close as Android allows. The app itself is not opened.
 */
class WidgetAddActivity : ComponentActivity() {
    /** What is being added. Each new one starts an empty form; the same button on the same day comes back to the form that was left half filled. */
    private data class Ask(val link: String, val day: String, val who: Session.Auth.SignedIn)
    private var ask by mutableStateOf<Ask?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val clear = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = clear, navigationBarStyle = clear)
        super.onCreate(savedInstanceState)
        if (take(intent)) setContent { LiforaTheme { ask?.let { key(it) { AddBox(it.who, it.link) } } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        take(intent)
    }

    /** False when there is nothing to add to yet (signed out after the widget was drawn): the app opens instead. */
    private fun take(i: Intent): Boolean {
        val link = i.data?.encodedQuery.orEmpty()
        val a = session.auth.value as? Session.Auth.SignedIn
        if (Launch.fromQuery(link)?.action == null || a == null || !a.store.ready.value) {
            startActivity(WidgetClickActivity.open(this, link.ifEmpty { "tab=home" }))
            close()
            return false
        }
        ask = Ask(link, Dates.today(), a)
        return true
    }

    private fun close() = finishAndRemoveTask()

    @Composable
    private fun AddBox(a: Session.Auth.SignedIn, link: String) {
        val scope = rememberCoroutineScope()
        val app = remember {
            AppController(session, a.user, a.store, null, SnackbarHostState(), scope, applicationContext) { tab, focus ->
                startActivity(WidgetClickActivity.open(this, WidgetData.link(tab.route, focus)))
                close()
            }.also { it.handleLaunch(Launch.fromQuery(link)!!) }
        }
        CompositionLocalProvider(LocalApp provides app) {
            AddHost()
            ModalHost()
            app.asking?.let { q -> GlassAsk(q.title, q.body, q.ok, q.cancel, q.danger, onOk = { q.answer.complete(true) }, onCancel = { q.answer.complete(false) }) }
        }
        val open = app.add != null || app.modal != null || app.asking != null
        LaunchedEffect(open) { if (!open) close() }
    }

    companion object {
        /** [link] in the form the app's own links use ("action=expense"). */
        fun open(ctx: Context, link: String): Intent =
            Intent(Intent.ACTION_VIEW, Uri.parse("$LINK_SCHEME://open?$link")).setClass(ctx, WidgetAddActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
