package com.lifora.app.data

import com.lifora.app.domain.MoneyOnly
import com.lifora.app.domain.Edition
import com.lifora.app.domain.Guide
import com.lifora.app.platform.deviceOnlyDir
import com.lifora.app.platform.googleAccess
import com.lifora.app.platform.countries
import com.lifora.app.platform.simCountry
import com.lifora.app.platform.PlatformContext
import com.lifora.app.platform.prefs
import com.lifora.app.core.LiforaJson
import com.lifora.app.core.toJson
import com.lifora.app.domain.Currencies
import com.lifora.app.domain.Currency
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Ids
import com.lifora.app.domain.StateRules
import com.lifora.app.domain.Together
import com.lifora.app.model.Attachment
import com.lifora.app.model.State
import com.lifora.app.model.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** The currency of the country this device is from ([Currencies.guess]); null when it does not say. */
fun guessCurrency(ctx: PlatformContext): Currency? = Currencies.guess(simCountry(ctx), countries(ctx), runCatching { ZoneId.systemDefault().id }.getOrNull())

/**
 * Whose data is open. There is no Lifora account and no Lifora server: the data is on this phone, and once the person connects
 * their Google account also in Lifora's hidden folder in their own Google Drive. [User.email] is that Google account; it is empty while the
 * data is only on this phone.
 */
class Session(
    private val context: PlatformContext,
    val google: GoogleAccess = googleAccess(context),
    private val old: OldAccount = OldAccount(context),
    private val openCalendar: (token: suspend () -> String, expired: suspend (String) -> Unit) -> GoogleCalendarApi = { t, e -> GoogleCalendarApi(t, e) },
    private val openShared: (token: suspend () -> String, expired: suspend (String) -> Unit) -> SharedFiles = { t, e -> SharedDrive(t, e) },
    private val openDrive: (token: suspend () -> String, expired: suspend (String) -> Unit) -> Drive = { t, e -> Drive(t, e) },
) {
    sealed interface Auth {
        data object SignedOut : Auth
        data class SignedIn(val user: User, val store: StateStore) : Auth
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.prefs("lifora.session")
    private val _auth = MutableStateFlow<Auth>(Auth.SignedOut)
    val auth: StateFlow<Auth> = _auth.asStateFlow()
    private val user: User? get() = (_auth.value as? Auth.SignedIn)?.user

    /** What other currencies are worth. */
    val rates = RateBook(File(context.filesDir, "rates.json"))
    private var rateWatch: Job? = null

    /** Attached files. */
    val files = DriveFiles(File(context.filesDir, "attachments"))

    /** The connected Google Drive, or null while the data is only on this phone. */
    var drive: Drive? = null
        private set

    /** What Lifora writes to Google Calendar, or null while no Google account is connected. */
    var calendar: CalendarSync? = null
        private set

    /** Which reminders come from Google Calendar on this device. */
    val rings = GoogleRings(context)

    /** What Lifora shares with the app Social Link. */
    var together: TogetherSync? = null
        private set
    private var togetherWatch: Job? = null

    /** Changes reach the shared file a few seconds after the last edit. */
    @OptIn(FlowPreview::class)
    private fun watchTogether(s: StateStore) {
        togetherWatch?.cancel()
        if (!Together.on) return
        val t = TogetherSync(s, File(context.deviceOnlyDir, "together")) { user?.email?.ifEmpty { null }?.let { mail -> openShared({ google.sharedToken(mail) }, { google.forget(it) }) } }
        together = t
        togetherWatch = scope.launch {
            t.open()
            s.state.drop(1).debounce(TOGETHER_DELAY_MS).collect { if (it.together.isNotEmpty()) { s.flush(); t.run() } }
        }
    }

    /** The permission for the shared files must come from the account the data is in. Throws [ApiError]. */
    suspend fun sameAccount(token: String) {
        val mail = user?.email.orEmpty()
        if (!openDrive({ token }, {}).about().second.equals(mail, ignoreCase = true)) throw ApiError(403, "Your data is in the Google Drive of $mail. Pick that account for Social Link too.")
    }

    /** Before Social Link is opened: what was just changed here should be there. Waits a moment at most. */
    suspend fun hurry() {
        val t = together ?: return
        val store = (_auth.value as? Auth.SignedIn)?.store ?: return
        val job = scope.launch { store.flush(); t.run() }
        withTimeoutOrNull(HURRY_MS) { job.join() }
    }

    /** Lifora has a calendar in Google: signing in again must ask for that permission as well. */
    val usesCalendar: Boolean get() = Edition.googleCalendar && (_auth.value as? Auth.SignedIn)?.store?.state?.value?.googleCalendars?.isNotEmpty() == true

    /** Told when the person signed out (true) or erased everything (false), for what a device keeps beside the data. */
    var onGone: (signedOut: Boolean) -> Unit = {}

    /** Tells each time the last of the data goes, also when it was erased on another device: what this device still shows of it must go too. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val emptied: Flow<Unit> = _auth.flatMapLatest { a -> if (a is Auth.SignedIn) a.store.state.map { Guide.isEmptyAccount(it) } else flowOf(true) }
        .distinctUntilChanged().drop(1).filter { it }.map { }

    /** True once after an update from the old, account-based Lifora: the app then says where the data is now. */
    var justMoved: Boolean
        get() = prefs.getBoolean("moved", false)
        set(v) = prefs.edit().putBoolean("moved", v).apply()

    init {
        savedUser()?.let { u -> if (prefs.getInt("v", 1) >= 2) open(u) else moveFromAccount(u) }
    }

    private fun file(u: User) = File(File(context.filesDir, "data").apply { mkdirs() }, "phone-${u.id}.json")
    private fun store(u: User, remote: Remote?) = StateStore(file(u), scope, remote, StateRules::normalize, onWiped = { files.sendAgain() }, fresh = ::fresh)

    /** Empty data with the currency of where the person lives. Data that is already in Google Drive keeps its own. */
    private fun fresh() = StateRules.emptyState().let { s -> guessCurrency(context)?.let { s.copy(settings = s.settings.copy(currency = it.code)) } ?: s }

    private fun driveFor(email: String) = openDrive({ google.token(email) }, { google.forget(it) })

    /** Changes reach Google Calendar a few seconds after the last edit, once they are saved in Drive; [sync] looks after the rest. */
    @OptIn(FlowPreview::class)
    private fun watchCalendar(s: StateStore, email: String) {
        if (!Edition.googleCalendar) return
        val c = CalendarSync(s, openCalendar({ google.calendarToken(email) }, { google.forget(it) }), rings)
        calendar = c
        calendarWatch?.cancel()
        calendarWatch = scope.launch { s.state.drop(1).debounce(CALENDAR_DELAY_MS).collect { c.run() } }
    }
    private var calendarWatch: Job? = null

    private fun open(u: User) {
        if (u.email.isNotEmpty()) drive = driveFor(u.email)
        val s = store(u, drive?.let { DriveCopy(it, device()) })
        s.startEmpty()
        if (u.email.isNotEmpty()) watchCalendar(s, u.email)
        opened(u, s)
    }

    private fun opened(u: User, s: StateStore) {
        // one that came with a backup of the real Lifora into an earlier test version: it must not leave this one again in a backup, perhaps with the wish to delete it
        if (!Edition.googleCalendar && s.state.value.googleCalendars.isNotEmpty()) s.update { it.copy(googleCalendars = emptyList()) }
        _auth.value = Auth.SignedIn(u, s)
        if (together == null) watchTogether(s)
        // a new currency, or a payment whose day still needs its rate
        rateWatch?.cancel()
        rateWatch = scope.launch { s.state.map(RateBook::wants).distinctUntilChanged().collect { rates.look(s) } }
    }

    /** "Use without Google": the data stays on this phone. */
    fun startOnPhone() { if (user == null) { val u = User(Ids.uid(), ""); save(u); open(u) } }

    /** A backup file on a new device: the data stays on this device with everything that was in the file ([raw] is checked already, BackupFile.readRaw). */
    fun startFromBackup(raw: JsonObject) { if (user == null) { startOnPhone(); (_auth.value as? Auth.SignedIn)?.store?.replaceRaw(MoneyOnly.read(raw).first) } }

    /**
     * Connects the Google account [token] belongs to: signs in on a new phone, adds Google Drive to data that was only on this phone, or renews
     * the permission. Throws [ApiError]; then nothing has changed.
     */
    suspend fun connect(token: String) = withContext(Dispatchers.Main.immediate) {
        val (name, email) = openDrive({ token }, {}).about()
        val now = _auth.value as? Auth.SignedIn
        if (now != null && now.user.email.isNotEmpty()) {
            if (!now.user.email.equals(email, ignoreCase = true)) throw ApiError(403, "Your data is in the Google Drive of ${now.user.email}. Pick that account, or sign out first to use another one.")
            sync()
            return@withContext
        }
        moveRest()
        val d = driveFor(email)
        val u = now?.user?.let { it.copy(email = email, name = it.name.ifEmpty { name }) } ?: User(Ids.uid(), email, name)
        val s = now?.store ?: store(u, null)
        try { s.connect(DriveCopy(d, device()), oldAccountWaits = prefs.contains("moving") && !prefs.getBoolean("movedData", false)) } catch (e: ApiError) { if (now == null) s.clearCache(); throw e }
        drive = d
        watchCalendar(s, email)
        s.finishWriting()
        save(u)
        opened(u, s)
        files.sync(d, s.state.value)
    }

    /** Waits until the last edits are in the file on this device. For the moment the app is left: the system may end it any time after. */
    fun finishWriting() { (_auth.value as? Auth.SignedIn)?.store?.finishWriting() }

    /** Brings everything in step: the data, the attached files, and what is left of the move from the old account. Returns true when nothing is waiting. */
    suspend fun sync(): Boolean = withContext(Dispatchers.Main.immediate) {
        val a = _auth.value as? Auth.SignedIn ?: return@withContext true
        moveRest()
        scope.launch { rates.look(a.store, again = true) }
        val d = drive ?: run { together?.run(); return@withContext true }
        openLabels(d)
        a.store.load()
        val saved = a.store.pending.value == 0
        // files only go up once the data that names them could be saved
        val done = saved && a.store.readable && files.sync(d, a.store.state.value)
        // the calendar follows the data that is in Drive, never the other way round; it has its own messages (Settings, Google Calendar)
        calendar?.run()
        together?.run()
        done
    }

    /** The drive whose older files were made readable for every device; once per start is enough. */
    private var opened: Drive? = null
    private suspend fun openLabels(d: Drive) {
        if (opened === d || Together.test || Edition.money) return // the test version has no files of old versions, and must not touch any it finds ([DriveCopy])
        try { d.openLabels(); opened = d } catch (_: ApiError) { /* offline, or not ours to read: the next sync tries again */ }
    }

    /**
     * Saves what is left, then removes the data from this phone; it stays in Google Drive. Returns false (and changes nothing) when
     * something is not in Drive yet and [force] is false.
     */
    suspend fun signOut(force: Boolean = false): Boolean {
        val s = _auth.value as? Auth.SignedIn ?: return true
        if (!force && (s.user.email.isEmpty() || !sync())) return false
        calendarWatch?.cancel(); rateWatch?.cancel(); calendar = null; rings.clear()
        togetherWatch?.cancel(); together?.clearAll(); together = null
        s.store.clearCache()
        files.clear()
        drive = null
        old.forget(s.user)
        google.leave()
        onGone(true)
        prefs.edit().clear().apply()
        deviceFile.delete()
        _auth.value = Auth.SignedOut
        return true
    }

    /** "Erase all data": here, and in Google Drive and the Lifora calendar when they are connected. */
    fun erase() {
        val s = _auth.value as? Auth.SignedIn ?: return
        finishMove(s.user) // the old account must not bring anything back
        files.clear()
        if (Edition.googleCalendar) s.store.update(CalendarSync::removeAll)
        s.store.update(Together::end)
        s.store.erase(fresh())
        onGone(false)
        calendar?.let { c -> scope.launch { c.run() } }
        together?.let { t -> t.clear(); scope.launch { s.store.flush(); t.run() } }
    }

    // ---- the one-time move from the old Lifora account (OldAccount) ----

    private val moving = Mutex()

    /** First start after the update: opens with what this phone has, without asking for anything. */
    private fun moveFromAccount(was: User) {
        val u = User(was.id, "", was.name)
        val s = store(u, null)
        old.localCopy(was)?.let { s.startFrom(it.data, it.lastShared, DriveCopy.hash(was.id)) } ?: fresh().toJson().let { s.startFrom(it, it, DriveCopy.hash(was.id)) }
        val waiting = old.waitingFiles()
        for (a in DriveFiles.all(s.state.value)) waiting[a.id]?.let { files.keep(a, it) }
        s.update(::withoutPending)
        s.finishWriting() // from the next line on the old copy is not read any more
        prefs.edit().putInt("v", 2).putString("user", LiforaJson.encodeToString(User.serializer(), u)).putBoolean("moved", true).putString("moving", Instant.now().toString()).commit()
        _auth.value = Auth.SignedIn(u, s)
    }

    private fun withoutPending(s: State): State {
        fun fix(l: List<Attachment>?) = l?.map { if (it.pending == true) it.copy(pending = null) else it }
        return s.copy(tasks = s.tasks.map { it.copy(attachments = fix(it.attachments)) }, renewals = s.renewals.map { it.copy(attachments = fix(it.attachments)) })
    }

    /** Fetches the latest data and the attached files from the old account, once. Without a connection it is tried again later, for two weeks. */
    private suspend fun moveRest() = moving.withLock {
        val since = prefs.getString("moving", null) ?: return@withLock
        val s = _auth.value as? Auth.SignedIn ?: return@withLock
        val late = runCatching { Instant.parse(since).isBefore(Instant.now().minus(14, ChronoUnit.DAYS)) }.getOrDefault(true)
        /** null: could not be reached now. An answer that says no is final. */
        suspend fun <T> ask(f: suspend () -> T): Result<T>? = try { Result.success(f()) } catch (e: ApiError) { if (e.status == 0 || e.status == 429 || e.status >= 500) null else Result.failure(e) }
        if (!prefs.getBoolean("movedData", false)) {
            val r = ask { old.latest() }
            if (r == null) { if (late) finishMove(s.user); return@withLock }
            r.getOrNull()?.let { s.store.addFromOldAccount(it); s.store.update(::withoutPending) }
            prefs.edit().putBoolean("movedData", true).apply()
        }
        var all = true
        for (a in DriveFiles.all(s.store.state.value)) if (!files.has(a.id)) {
            val r = ask { old.file(a.id) }
            if (r == null) { all = false; break }
            r.getOrNull()?.let { files.keep(a, it) }
        }
        if (all || late) finishMove(s.user)
    }

    private fun finishMove(u: User) {
        if (!prefs.contains("moving")) return
        prefs.edit().remove("moving").remove("movedData").apply()
        old.forget(u)
    }

    // ---- kept on this phone ----

    private fun savedUser(): User? = prefs.getString("user", null)?.let { runCatching { LiforaJson.decodeFromString(User.serializer(), it) }.getOrNull() }
    private fun save(u: User) = prefs.edit().putInt("v", 2).putString("user", LiforaJson.encodeToString(User.serializer(), u)).apply()

    /** A random name for this phone ([DriveCopy]). Android's own backup must not copy it to another phone, so it is kept outside of that. */
    private val deviceFile get() = File(context.deviceOnlyDir, "device")
    private fun device(): String {
        runCatching { deviceFile.readText() }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        return Ids.uid().also { deviceFile.writeText(it) }
    }

    /** Keeps a picked file with the data. */
    fun attach(name: String, type: String, bytes: ByteArray): Attachment = files.add(name, type, bytes, Dates.today())

    private companion object { const val CALENDAR_DELAY_MS = 6_000L; const val TOGETHER_DELAY_MS = 3_000L; const val HURRY_MS = 1_500L }
}
