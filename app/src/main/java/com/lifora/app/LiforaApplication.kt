package com.lifora.app

import android.app.Application
import android.content.Context
import com.lifora.app.data.Api
import com.lifora.app.data.PrefsCookieJar
import com.lifora.app.data.Session

/** Holds the app-wide pieces (server client, sign-in) for the life of the process. */
class LiforaApplication : Application() {
    lateinit var session: Session
        private set

    /** Links and shortcuts waiting to be opened (see [LaunchInbox]). */
    lateinit var inbox: LaunchInbox
        private set

    override fun onCreate() {
        super.onCreate()
        val jar = PrefsCookieJar(this)
        session = Session(this, Api(BuildConfig.API_BASE, jar), jar)
        inbox = LaunchInbox(this)
        // reminder alarms follow the data, also when the process was started by the phone (boot, alarm)
        com.lifora.app.notify.NotifyRuntime.start(this, session)
        // and so do the home screen widgets
        com.lifora.app.widget.Widgets.start(this, session)
    }
}

val Context.session: Session get() = (applicationContext as LiforaApplication).session

val Context.launchInbox: LaunchInbox? get() = (applicationContext as? LiforaApplication)?.inbox
