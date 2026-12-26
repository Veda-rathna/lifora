package com.lifora.app

import android.app.Application
import android.content.Context
import com.lifora.app.data.Session

/** Holds the app-wide pieces (the data, Google Drive) for the life of the process. */
class LiforaApplication : Application() {
    lateinit var session: Session
        private set

    /** Links and shortcuts waiting to be opened (see [LaunchInbox]). */
    lateinit var inbox: LaunchInbox
        private set

    override fun onCreate() {
        super.onCreate()
        val prefs = com.lifora.app.ui.shell.UiPrefs(this)
        com.lifora.app.ui.theme.Appearance.load(prefs)
        com.lifora.app.ui.shell.AppLock.load(prefs)
        session = Session(this)
        com.lifora.app.ui.login.Setup.begin(prefs, session)
        inbox = LaunchInbox(this)
        // reminder alarms follow the data, also when the process was started by the phone (boot, alarm)
        com.lifora.app.notify.NotifyRuntime.start(this, session)
        com.lifora.app.notify.FocusOver.start(this)
        com.lifora.app.notify.AutoSync.start(this, session)
        // and so do the home screen widgets
        com.lifora.app.widget.Widgets.start(this, session)
    }
}

val Context.session: Session get() = (applicationContext as LiforaApplication).session

val Context.launchInbox: LaunchInbox? get() = (applicationContext as? LiforaApplication)?.inbox
