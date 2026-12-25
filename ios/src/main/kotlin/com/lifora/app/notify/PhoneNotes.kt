package com.lifora.app.notify

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lifora.app.data.Session
import com.lifora.app.domain.Focus
import com.lifora.app.model.Settings
import com.lifora.app.model.State
import com.lifora.app.model.Task
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * Reminders as the iPhone's own notifications. They are handed over in advance, so they come while Lifora is closed too. An iPhone holds 64 of them for an
 * app and gives no sure time to work in the background, so the next two weeks are handed over (at most [MAX], the soonest first), again after every change
 * and every time Lifora is opened. Which ones there are is decided by the same rules as on Android ([Reminders]).
 */
object PhoneNotes {
    private const val MAX = 60
    private const val DAYS = 14
    private const val FOCUS = "focus"
    private const val DEBOUNCE_MS = 1500L

    private val center get() = UNUserNotificationCenter.currentNotificationCenter()
    private var ctx: PlatformContext? = null
    private var session: Session? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** What the person answered the iPhone. Known a moment after the start; [look] asks again. */
    var allowed by mutableStateOf(false)
        private set
    var denied by mutableStateOf(false)
        private set

    /** The iPhone tells this one when a notification comes or is tapped. */
    private class Listener : NSObject(), UNUserNotificationCenterDelegateProtocol {
        override fun userNotificationCenter(center: UNUserNotificationCenter, willPresentNotification: UNNotification, withCompletionHandler: (UNNotificationPresentationOptions) -> Unit) =
            withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound)
        override fun userNotificationCenter(center: UNUserNotificationCenter, didReceiveNotificationResponse: UNNotificationResponse, withCompletionHandler: () -> Unit) {
            (didReceiveNotificationResponse.notification.request.content.userInfo["open"] as? String)?.let(OpenLinks::offer)
            withCompletionHandler()
        }
    }

    private val listener = Listener()

    /** Once, at the start of the app: before that a tapped notification would be lost. */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun start(context: PlatformContext, s: Session) {
        if (ctx != null) return
        ctx = context; session = s
        center.delegate = listener
        look()
        scope.launch {
            s.auth.flatMapLatest { a -> if (a is Session.Auth.SignedIn) combine(a.store.seen, s.rings.changes) { st, _ -> st }.debounce(DEBOUNCE_MS) else flowOf(null) }.collect { plan(it) }
        }
    }

    fun look(then: () -> Unit = {}) = center.getNotificationSettingsWithCompletionHandler { s ->
        val a = s?.authorizationStatus
        main {
            val was = allowed
            allowed = a == UNAuthorizationStatusAuthorized || a == UNAuthorizationStatusProvisional || a == UNAuthorizationStatusEphemeral
            denied = a == UNAuthorizationStatusDenied
            if (allowed != was) planNow()
            then()
        }
    }

    /** The iPhone's own question, shown once; after that it answers by itself. */
    fun ask(then: (Boolean) -> Unit) = center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge) { ok, _ -> look { then(ok) } }

    fun planNow() { scope.launch { plan((session?.auth?.value as? Session.Auth.SignedIn)?.store?.seen?.value) } }

    /** Hands over the coming reminders in place of the ones from before. */
    private suspend fun plan(st: State?) {
        val c = ctx ?: return
        val log = ReminderLog(c)
        val now = System.currentTimeMillis()
        // nobody tells the app that a reminder came while it was closed: those whose time is over did
        val (past, ahead) = log.scheduled.partition { it.substringBefore('|').toLong() <= now }
        log.markFired(past.flatMap { it.substringAfter('|').split('|') }, now)
        if (log.enabled && !allowed && !denied) { /* not asked yet: nothing would come */ }
        val google = if (st == null) null else session?.rings?.of(st, Reminders.zoneOf(st))
        val list = if (st == null || !log.enabled || !allowed) emptyList()
        else withContext(Dispatchers.Default) { runCatching { Reminders.compute(st, now, log.firedKeys(now), days = DAYS, google = google).take(MAX) }.getOrDefault(emptyList()) }
        center.removePendingNotificationRequestsWithIdentifiers((ahead + past).map { "r|" + it.substringAfter('|') })
        for (r in list) add("r|" + (listOf(r.key) + r.alsoMark).joinToString("|"), r.title, r.body, r.url, r.atMs - now)
        log.scheduled = list.map { r -> "${r.atMs}|" + (listOf(r.key) + r.alsoMark).joinToString("|") }.toSet()
    }

    private fun add(id: String, title: String, body: String, url: String, inMs: Long) {
        val n = UNMutableNotificationContent()
        n.setTitle(title); n.setBody(body); n.setSound(UNNotificationSound.defaultSound); n.setUserInfo(mapOf<Any?, Any>("open" to url))
        center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, n, UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(maxOf(inMs, 500L) / 1000.0, false)), null)
    }

    fun show(title: String, body: String, url: String = "/", id: String = "now") = add(id, title, body, url, 0)

    /** When the focus timer that runs now ends, if its notification was handed over. */
    private var focusEnd: Long? = null

    /** The timer as an earlier run of the app left it. */
    fun focusWas(t: Focus.Timer) { if (focusEnd == null) focusEnd = t.endsAt?.takeIf { t.running } }

    /** The focus timer ends at a fixed time: its notification comes then, whether Lifora is open or not. Call whenever the timer changes. */
    fun focus(t: Focus.Timer, settings: Settings, task: Task?) {
        val end = t.endsAt?.takeIf { t.running && it > System.currentTimeMillis() }
        if (end == focusEnd && end != null) return
        // one that is just over stays: the iPhone may not have shown it yet
        if ((focusEnd ?: 0) > System.currentTimeMillis()) center.removePendingNotificationRequestsWithIdentifiers(listOf(FOCUS))
        if (end == null) return
        focusEnd = end
        val c = ctx ?: return
        if (!ReminderLog(c).enabled || !allowed) return
        val (title, body) = (if (t.mode == Focus.FOCUS) "Focus session done" else "Break over") to Focus.doneText(t, Focus.advance(t, settings, end, true, task))
        add(FOCUS, title, body, "/?tab=track&focus=timer", end - System.currentTimeMillis())
    }

    internal fun main(f: () -> Unit) = dispatch_async(dispatch_get_main_queue(), f)
}
