package app.dingen.android.data

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.dingen.android.BuildConfig
import app.dingen.core.boolean
import app.dingen.core.Account
import app.dingen.core.Actions
import app.dingen.core.Edits
import app.dingen.core.Write
import app.dingen.core.Views
import app.dingen.core.array
import app.dingen.core.asStringOrNull
import app.dingen.core.string
import app.dingen.core.sync.ApiError
import app.dingen.core.sync.ApiResult
import app.dingen.core.sync.DingenApi
import app.dingen.core.sync.LoginResult
import app.dingen.core.sync.SyncEngine
import app.dingen.core.sync.SyncOutcome
import app.dingen.core.sync.UrlConnectionTransport
import app.dingen.storage.SqlReplicaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate

/** The replica as the screens read it: the lists and containers for one day. */
data class Snapshot(
    val today: String,
    val account: Account,
    val lists: Views.Lists,
    val containers: Views.Containers,
    /** Per task, the local date its `when` was last set (for "New in Today"). */
    val whenSetOn: Map<String, String> = emptyMap(),
) {
    companion object {
        fun of(account: Account, today: String, whenSetOn: Map<String, String> = emptyMap()) =
            Snapshot(today, account, Views.lists(account, today), Views.containers(account), whenSetOn)
        val EMPTY = of(Account(), LocalDate.now().toString())
    }
}

/** What the user should know about sync. */
sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object Syncing : SyncStatus

    /** The server cannot be reached; the app shows the saved replica. */
    data object Offline : SyncStatus

    /** The session ended: sign in again. Replica and queue are kept. */
    data object SignedOut : SyncStatus

    /** The server needs a newer protocol: update the app. */
    data object Outdated : SyncStatus
    data class Problem(val detail: String) : SyncStatus
}

/** What the sign-in form starts with. */
data class SignInDefaults(val selfHosted: Boolean, val address: String, val email: String)

/** What went wrong when signing in. */
enum class SignInError {
    UNREACHABLE, NOT_DINGEN, SERVER_TOO_OLD, INVALID_INPUT, INVALID_CREDENTIALS, ACCOUNT_BLOCKED,
    TOO_MANY_ATTEMPTS, INVALID_CODE, CHALLENGE_EXPIRED, UNEXPECTED,
}

/** Why a link stopped (standalone.md 12.3). */
enum class LinkFailure { NETWORK, TOO_LARGE, INVALID, SIGNED_OUT, OTHER }

/** What a link ended with, shown once. */
sealed interface LinkNotice {
    /** [server] as entered, [account] its e-mail, [copy] where the safety copy went. */
    data class Done(val server: String, val account: String, val copy: String?, val accountOnly: Boolean) : LinkNotice
    data class Failed(val failure: LinkFailure, val issue: String?) : LinkNotice
}

sealed interface SignInResult {
    data class SignedIn(val recoveryCodesLeft: Int?) : SignInResult
    data object NeedsCode : SignInResult
    data class Failed(val error: SignInError) : SignInResult
}

/**
 * The session, the replica of the signed-in user and sync. One replica per
 * user per server: its database file is named after both, so another
 * account never sees or pushes this one's data (protocol.md 8.9).
 */
class Repository(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sessions = SessionStore(context)
    private val localProfiles = LocalProfileStore(context)
    private val linkStates = LinkStateStore(context)
    private val mutex = Mutex()

    private var api: DingenApi? = null
    private var engine: SyncEngine? = null
    private var driver: AndroidSqliteDriver? = null

    /** A sign-in that waits for its second step. */
    private var pending: PendingSignIn? = null

    private class PendingSignIn(val serverUrl: String, val api: DingenApi, val challenge: String)

    private val _loaded = MutableStateFlow(false)
    private val _session = MutableStateFlow<Session?>(null)
    private val _snapshot = MutableStateFlow(Snapshot.EMPTY)
    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    private val _lastSyncedAt = MutableStateFlow<Long?>(null)
    private val _user = MutableStateFlow<kotlinx.serialization.json.JsonObject?>(null)

    /** The signed-in account as `GET /api/auth/me` gives it (api.md 3.1); null until it is known. */
    val user: StateFlow<kotlinx.serialization.json.JsonObject?> = _user.asStateFlow()

    // "New in Today" dismissed on this device, per account ([TodaySeen]).
    private val seenPrefs = context.getSharedPreferences("today-seen", Context.MODE_PRIVATE)
    private val _todaySeenHere = MutableStateFlow<String?>(null)

    /** The day "New in Today" was dismissed on this device for this account, sent or not. */
    val todaySeenHere: StateFlow<String?> = _todaySeenHere.asStateFlow()

    private fun seenKey(): String? = _session.value?.let { TodaySeen.key(it.serverUrl, it.userId) }

    /**
     * Dismisses "New in Today" for [today]: at once here, kept over a
     * restart, and on the account as soon as the server can be reached.
     */
    fun dismissNewInToday(today: String) {
        val key = seenKey() ?: return
        _todaySeenHere.value = TodaySeen.later(_todaySeenHere.value, today)
        seenPrefs.edit().putString("seen:$key", _todaySeenHere.value).putString("pending:$key", today).apply()
        scope.launch { sendTodaySeen() }
    }

    /** Sends a dismissal that has not reached the server yet; quiet when it cannot. */
    private suspend fun sendTodaySeen() {
        val key = seenKey() ?: return
        val pending = seenPrefs.getString("pending:$key", null) ?: return
        val client = api ?: return
        val me = client.me() as? ApiResult.Ok ?: return
        _user.value = me.value
        if (TodaySeen.shouldSend(pending, me.value.string("todaySeenOn"))) {
            val sent = call("POST", "/api/auth/today-seen", app.dingen.core.jsonObjectOf("date" to kotlinx.serialization.json.JsonPrimitive(pending)))
            if (sent !is ApiResult.Ok) return
            refreshUser()
        }
        // Only the day just sent: a newer dismissal in the meantime still goes.
        if (seenKey() == key && seenPrefs.getString("pending:$key", null) == pending) seenPrefs.edit().remove("pending:$key").apply()
    }

    /** False until the stored session and replica have been read. */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    val session: StateFlow<Session?> = _session.asStateFlow()
    val snapshot: StateFlow<Snapshot> = _snapshot.asStateFlow()
    val status: StateFlow<SyncStatus> = _status.asStateFlow()
    val lastSyncedAt: StateFlow<Long?> = _lastSyncedAt.asStateFlow()

    val lastServerUrl: String? get() = sessions.lastServerUrl
    val lastEmail: String? get() = sessions.lastEmail

    /** What the sign-in form starts with: "Self-hosted" for someone new, else the choice and address from before. */
    fun signInDefaults(): SignInDefaults {
        // A local profile has no server to start from.
        val session = _session.value?.takeIf { !it.local }
        val last = session?.serverUrl ?: sessions.lastServerUrl
        val selfHosted = when {
            // Signing in again after a session ended: that session's server, whatever it is.
            session != null -> !ServerChoice.isHosted(session.serverUrl)
            else -> ServerChoice.startsSelfHosted(sessions.selfHosted, last)
        }
        val address = last?.takeIf { !ServerChoice.isHosted(it) } ?: ""
        return SignInDefaults(selfHosted, address, session?.email ?: sessions.lastEmail ?: "")
    }

    init {
        scope.launch {
            withContext(Dispatchers.IO) {
                mutex.withLock {
                    val stored = sessions.load()
                    val link = linkStates.load()
                    val local = if (stored == null || link != null) localProfiles.load() else null
                    when (Profiles.atStart(stored != null, local != null, link != null)) {
                        Profiles.Start.SERVER -> stored?.let { (session, token) -> open(session, token) }
                        Profiles.Start.LOCAL -> local?.let(::openLocal)
                        Profiles.Start.RESUME_LINK -> {
                            local?.let(::openLocal)
                            resumeLink = link
                        }
                        Profiles.Start.NONE -> Unit
                    }
                }
            }
            _loaded.value = true
            resumeLink?.let { resumeLink(it) }
            sync()
            refreshUser()
        }
    }

    /** Opens the replica of [session] and shows what it holds, before any network. */
    private fun open(session: Session, token: String?) {
        close()
        val name = replicaName(session)
        val sqlDriver = AndroidSqliteDriver(SqlReplicaStore.Schema, context, name)
        val client = DingenApi(UrlConnectionTransport(session.serverUrl), token)
        val syncEngine = SyncEngine(SqlReplicaStore(sqlDriver), client, BuildConfig.VERSION_NAME)
        driver = sqlDriver
        api = client
        engine = syncEngine
        _session.value = session
        _todaySeenHere.value = seenPrefs.getString("seen:" + TodaySeen.key(session.serverUrl, session.userId), null)
        _lastSyncedAt.value = syncEngine.lastSyncedAt()
        _status.value = when {
            syncEngine.isOutdated() -> SyncStatus.Outdated
            token == null -> SyncStatus.SignedOut
            else -> SyncStatus.Idle
        }
        publish(syncEngine)
    }

    /**
     * Opens the replica of a local profile (standalone.md §2): no server, no
     * session token, no sync. Edits are applied to the replica only.
     */
    private fun openLocal(profile: LocalProfile) {
        close()
        val session = profile.session()
        val sqlDriver = AndroidSqliteDriver(SqlReplicaStore.Schema, context, replicaName(session))
        // A transport that is never reached: a stand-alone engine sends nothing.
        val noServer = app.dingen.core.sync.HttpTransport { throw java.io.IOException("no server") }
        val syncEngine = SyncEngine(SqlReplicaStore(sqlDriver), DingenApi(noServer, null), BuildConfig.VERSION_NAME, localSpaceId = profile.spaceId)
        driver = sqlDriver
        api = null
        engine = syncEngine
        _session.value = session
        _todaySeenHere.value = seenPrefs.getString("seen:" + TodaySeen.key(session.serverUrl, session.userId), null)
        _lastSyncedAt.value = null
        _status.value = SyncStatus.Idle
        _noBackupNotice.value = !localProfiles.noticeShown
        publish(syncEngine)
    }

    private val _noBackupNotice = MutableStateFlow(false)

    /** True until the no-back-up notice of this local profile has been shown (standalone.md §4.3). */
    val noBackupNotice: StateFlow<Boolean> = _noBackupNotice.asStateFlow()

    /** OK on the notice: it is not shown again for this profile. */
    fun noBackupNoticeSeen() {
        localProfiles.noticeShown = true
        _noBackupNotice.value = false
    }

    /** Whether the app works without a server now. */
    val standalone: Boolean get() = _session.value?.local == true

    /**
     * "Use without a server" on the first screen (standalone.md §2.1): makes
     * a local profile and opens it with an empty Inbox. Not while a server
     * session exists.
     */
    suspend fun useWithoutServer() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (_session.value != null) return@withLock
            val profile = localProfiles.load() ?: LocalProfile.create().also(localProfiles::save)
            openLocal(profile)
        }
    }

    /** The export file of the stand-alone replica (standalone.md §4.1, api.md §5.9); null with a server. */
    fun exportFile(): kotlinx.serialization.json.JsonObject? {
        val syncEngine = engine ?: return null
        val space = syncEngine.localSpaceId ?: return null
        val now = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC).format(Instant.now())
        return app.dingen.core.Backup.exportFile(syncEngine.storedRecords(), listOf(app.dingen.core.Backup.Space(space, "personal")), BuildConfig.VERSION_NAME, now)
    }

    /** Reads an export file into the stand-alone replica (standalone.md §4.2) and shows the result. */
    suspend fun importLocal(file: kotlinx.serialization.json.JsonElement?): app.dingen.core.Backup.ImportResult? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val syncEngine = engine?.takeIf { it.standalone } ?: return@withLock null
            val result = synchronized(writeLock) { syncEngine.importFile(file) }
            if (result is app.dingen.core.Backup.ImportResult.Ok) publish(syncEngine)
            result
        }
    }

    private fun close() {
        driver?.close()
        driver = null
        api = null
        engine = null
    }

    private fun publish(syncEngine: SyncEngine) {
        synchronized(writeLock) {
            _snapshot.value = Snapshot.of(syncEngine.account(), LocalDate.now().toString(), whenSetOn(syncEngine))
        }
    }

    private fun whenSetOn(syncEngine: SyncEngine): Map<String, String> {
        val zone = java.time.ZoneId.systemDefault()
        return syncEngine.fieldWallTimes(app.dingen.core.EntityTypes.TASK, "when")
            .mapValues { java.time.Instant.ofEpochMilli(it.value).atZone(zone).toLocalDate().toString() }
    }

    // --- Local edits (protocol.md 8.3) --------------------------------------

    /** Serialises edits: each one is computed from the replica as the edit before it left it. */
    private val writeLock = Any()
    private var pendingSync: Job? = null

    /** What an edit is computed from: the replica now, the user's date and the moment. */
    class EditContext(val account: Account, val today: String, val now: String, private val fieldTs: (String, String) -> kotlinx.serialization.json.JsonObject? = { _, _ -> null }) {
        val actions: Actions by lazy { Actions(account, today, now, fieldTs = fieldTs) }
        val edits: Edits by lazy { Edits(account, today, now) }
    }

    /**
     * Makes a local edit: [build] gives the writes from the replica as it is,
     * they go into the replica and the queue in one transaction, the lists
     * show them at once, and a sync round follows 300 ms after the last edit
     * (protocol.md 8.3). Returns the writes, so the caller can open what was
     * created. Fast enough for the main thread: one small transaction.
     */
    fun edit(build: (EditContext) -> List<Write>): List<Write> {
        val syncEngine = engine ?: return emptyList()
        val writes = synchronized(writeLock) {
            val current = _snapshot.value
            val context = EditContext(current.account, LocalDate.now().toString(), Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS).toString(), syncEngine::fieldTs)
            val writes = build(context)
            if (writes.isEmpty()) return emptyList()
            syncEngine.apply(writes)
            _snapshot.value = Snapshot.of(syncEngine.account(), context.today, whenSetOn(syncEngine))
            writes
        }
        scheduleSync()
        return writes
    }

    private fun scheduleSync() {
        pendingSync?.cancel()
        pendingSync = scope.launch {
            delay(SYNC_DELAY_MS)
            syncNow()
        }
    }

    /** Recomputes the lists when the day has changed, for example after midnight. */
    fun refreshToday() {
        val today = LocalDate.now().toString()
        val current = _snapshot.value
        if (current.today != today) _snapshot.value = Snapshot.of(current.account, today, current.whenSetOn)
    }

    /**
     * Emits each time the device gets a network again after having none; the
     * network it had when collecting started does not count.
     */
    fun onlineAgain(context: android.content.Context): kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.callbackFlow {
        val connectivity = context.getSystemService(android.net.ConnectivityManager::class.java)
        if (connectivity == null) {
            awaitClose {}
            return@callbackFlow
        }
        var first = true
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                // The callback reports the current network once when registered.
                if (first) first = false else trySend(Unit)
            }

            override fun onLost(network: android.net.Network) {
                first = false
            }
        }
        if (connectivity.activeNetwork == null) first = false
        runCatching { connectivity.registerDefaultNetworkCallback(callback) }
        awaitClose { runCatching { connectivity.unregisterNetworkCallback(callback) } }
    }

    /** Runs a sync round: push the queue, pull what is new. Safe to call often. */
    fun sync() {
        scope.launch { syncNow() }
    }

    suspend fun syncNow() = withContext(Dispatchers.IO) {
        val syncEngine = engine ?: return@withContext
        // Stand-alone there is nothing to sync, and no session to miss.
        if (syncEngine.standalone) return@withContext
        if (api?.sessionToken == null || _status.value == SyncStatus.SignedOut) {
            _status.value = SyncStatus.SignedOut
            return@withContext
        }
        _status.value = SyncStatus.Syncing
        val outcome = syncEngine.sync()
        // The engine may have been closed by a sign-out in the meantime.
        if (engine !== syncEngine) return@withContext
        publish(syncEngine)
        _lastSyncedAt.value = syncEngine.lastSyncedAt()
        // Back in touch: a dismissal of "New in Today" made offline goes now.
        if (outcome == SyncOutcome.Synced) sendTodaySeen()
        _status.value = when (outcome) {
            SyncOutcome.Synced -> SyncStatus.Idle
            // The running round runs once more and reports itself.
            SyncOutcome.AlreadyRunning -> SyncStatus.Syncing
            SyncOutcome.SignedOut -> {
                sessions.clearToken()
                api?.sessionToken = null
                SyncStatus.SignedOut
            }
            is SyncOutcome.ClientOutdated -> SyncStatus.Outdated
            is SyncOutcome.Offline -> SyncStatus.Offline
            is SyncOutcome.Refused -> SyncStatus.Problem("${outcome.status} ${outcome.code ?: ""}".trim())
            is SyncOutcome.Failed -> SyncStatus.Problem(outcome.detail)
        }
    }

    /** The first step of signing in: checks that the address is a Dingen server, then the password. */
    suspend fun signIn(selfHosted: Boolean, address: String, email: String, password: String): SignInResult = withContext(Dispatchers.IO) {
        val url = UrlConnectionTransport.normalizeServerUrl(ServerChoice.serverUrl(selfHosted, address))
        val client = try {
            DingenApi(UrlConnectionTransport(url))
        } catch (_: Exception) {
            return@withContext SignInResult.Failed(SignInError.UNREACHABLE)
        }
        when (val health = runCatching { client.health() }.getOrNull()) {
            is ApiResult.Ok -> {
                if (health.value.app != "Dingen") return@withContext SignInResult.Failed(SignInError.NOT_DINGEN)
                val protocol = health.value.syncProtocol ?: return@withContext SignInResult.Failed(SignInError.NOT_DINGEN)
                if (protocol < app.dingen.core.Protocol.VERSION) return@withContext SignInResult.Failed(SignInError.SERVER_TOO_OLD)
            }
            is ApiResult.Failed -> return@withContext SignInResult.Failed(
                if (health.error is ApiError.Network) SignInError.UNREACHABLE else SignInError.NOT_DINGEN,
            )
            null -> return@withContext SignInResult.Failed(SignInError.UNREACHABLE)
        }
        sessions.selfHosted = selfHosted
        if (selfHosted) sessions.lastServerUrl = url
        sessions.lastEmail = email.trim()
        when (val result = client.login(email.trim(), password)) {
            is ApiResult.Ok -> when (val login = result.value) {
                is LoginResult.SignedIn -> finishSignIn(url, client, login)
                is LoginResult.TwoStep -> {
                    pending = PendingSignIn(url, client, login.challenge)
                    SignInResult.NeedsCode
                }
            }
            is ApiResult.Failed -> SignInResult.Failed(signInError(result.error))
        }
    }

    /** What the server offers before signing in (protocol.md 10.5), or null when it cannot be reached. */
    suspend fun authStatus(selfHosted: Boolean, address: String): kotlinx.serialization.json.JsonObject? = withContext(Dispatchers.IO) {
        val url = UrlConnectionTransport.normalizeServerUrl(ServerChoice.serverUrl(selfHosted, address))
        val client = runCatching { DingenApi(UrlConnectionTransport(url)) }.getOrNull() ?: return@withContext null
        (client.request("GET", "/api/auth/status") as? ApiResult.Ok)?.value
    }

    /** Creates an account (api.md 5.1) and signs it in, as [signIn] does. Invite is the secret or a pasted link. */
    suspend fun register(selfHosted: Boolean, address: String, email: String, password: String, invite: String?): Pair<SignInResult, String?> = withContext(Dispatchers.IO) {
        val url = UrlConnectionTransport.normalizeServerUrl(ServerChoice.serverUrl(selfHosted, address))
        val client = runCatching { DingenApi(UrlConnectionTransport(url)) }.getOrNull()
            ?: return@withContext SignInResult.Failed(SignInError.UNREACHABLE) to null
        sessions.selfHosted = selfHosted
        if (selfHosted) sessions.lastServerUrl = url
        sessions.lastEmail = email.trim()
        when (val result = client.register(email.trim(), password, Invites.secretOf(invite))) {
            is ApiResult.Ok -> finishSignIn(url, client, result.value) to null
            is ApiResult.Failed -> SignInResult.Failed(signInError(result.error)) to (result.error as? ApiError.Http)?.code
        }
    }

    /** Asks for a reset link by mail (api.md 5.2). Null when it went out, else the error code. */
    suspend fun forgotPassword(selfHosted: Boolean, address: String, email: String, language: String): String? = withContext(Dispatchers.IO) {
        val url = UrlConnectionTransport.normalizeServerUrl(ServerChoice.serverUrl(selfHosted, address))
        val client = runCatching { DingenApi(UrlConnectionTransport(url)) }.getOrNull() ?: return@withContext "network"
        val body = app.dingen.core.jsonObjectOf("email" to kotlinx.serialization.json.JsonPrimitive(email.trim()), "language" to kotlinx.serialization.json.JsonPrimitive(language))
        when (val result = client.request("POST", "/api/auth/forgot", body)) {
            is ApiResult.Ok -> null
            is ApiResult.Failed -> when (val e = result.error) {
                is ApiError.Network -> "network"
                is ApiError.Http -> e.code ?: "unexpected"
                is ApiError.Malformed -> "unexpected"
            }
        }
    }

    /**
     * Downloads a file of api.md (a back-up) with the session into [out].
     * Returns null on success, else an error code.
     */
    suspend fun download(path: String, out: java.io.OutputStream): String? = withContext(Dispatchers.IO) {
        val session = _session.value ?: return@withContext "unauthorized"
        val token = api?.sessionToken ?: return@withContext "unauthorized"
        try {
            val connection = java.net.URI(session.serverUrl + path).toURL().openConnection() as java.net.HttpURLConnection
            connection.setRequestProperty("cookie", "${app.dingen.core.Protocol.SESSION_COOKIE}=$token")
            connection.connectTimeout = 15_000
            connection.readTimeout = 120_000
            try {
                if (connection.responseCode != 200) return@withContext "http_${connection.responseCode}"
                connection.inputStream.use { it.copyTo(out) }
                null
            } finally {
                connection.disconnect()
            }
        } catch (_: java.io.IOException) {
            "network"
        }
    }

    /**
     * Asks the administrator of the chosen server for an invitation (api.md 5.5).
     * Null when the server took it, else a code of [InvitationRequest].
     */
    suspend fun requestInvitation(selfHosted: Boolean, address: String, email: String, name: String, message: String): String? = withContext(Dispatchers.IO) {
        val url = UrlConnectionTransport.normalizeServerUrl(ServerChoice.serverUrl(selfHosted, address))
        val client = runCatching { DingenApi(UrlConnectionTransport(url)) }.getOrNull() ?: return@withContext "network"
        when (val result = client.request("POST", "/api/auth/invitation-request", InvitationRequest.body(email, name, message))) {
            is ApiResult.Ok -> null
            is ApiResult.Failed -> InvitationRequest.errorCode(result.error)
        }
    }

    /** What the chosen server offers on the sign-in screen, before anyone is signed in. */
    data class ServerOffer(val demo: List<DemoAccount> = emptyList(), val invitationRequest: Boolean = false, val passwordReset: Boolean = false, val register: Boolean = false)

    /** Asks the chosen server what it offers; nothing when it cannot be reached. */
    suspend fun serverOffer(selfHosted: Boolean, address: String): ServerOffer = withContext(Dispatchers.IO) {
        val status = authStatus(selfHosted, address) ?: return@withContext ServerOffer()
        ServerOffer(demoAccounts(selfHosted, address, status), InvitationRequest.offered(status), InvitationRequest.resetOffered(status), InvitationRequest.registerOffered(status))
    }

    /** A demo account a demo server offers (api.md 5.3). */
    data class DemoAccount(val email: String, val name: String, val description: String)

    /** The demo accounts of the chosen server; empty when it is not a demo server or cannot be reached. */
    private suspend fun demoAccounts(selfHosted: Boolean, address: String, status: kotlinx.serialization.json.JsonObject): List<DemoAccount> = withContext(Dispatchers.IO) {
        if (status["demo"]?.toString() != "true") return@withContext emptyList()
        val url = UrlConnectionTransport.normalizeServerUrl(ServerChoice.serverUrl(selfHosted, address))
        val client = runCatching { DingenApi(UrlConnectionTransport(url)) }.getOrNull() ?: return@withContext emptyList()
        val answer = (client.request("GET", "/api/auth/demo") as? ApiResult.Ok)?.value ?: return@withContext emptyList()
        (answer["accounts"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { a ->
            val o = a as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            DemoAccount(o.string("email") ?: return@mapNotNull null, o.string("name") ?: "", o.string("description") ?: "")
        } ?: emptyList()
    }

    /** Signs in as a demo account, as [signIn] does. */
    suspend fun demoSignIn(selfHosted: Boolean, address: String, email: String): SignInResult = withContext(Dispatchers.IO) {
        val url = UrlConnectionTransport.normalizeServerUrl(ServerChoice.serverUrl(selfHosted, address))
        val client = runCatching { DingenApi(UrlConnectionTransport(url)) }.getOrNull()
            ?: return@withContext SignInResult.Failed(SignInError.UNREACHABLE)
        sessions.selfHosted = selfHosted
        if (selfHosted) sessions.lastServerUrl = url
        when (val result = client.demoSignIn(email)) {
            is ApiResult.Ok -> finishSignIn(url, client, result.value)
            is ApiResult.Failed -> SignInResult.Failed(signInError(result.error))
        }
    }

    /** The second step: a code from the authenticator app, or a recovery code. */
    suspend fun submitCode(code: String): SignInResult = withContext(Dispatchers.IO) {
        val step = pending ?: return@withContext SignInResult.Failed(SignInError.CHALLENGE_EXPIRED)
        when (val result = step.api.loginTwoStep(step.challenge, code.trim())) {
            is ApiResult.Ok -> {
                pending = null
                finishSignIn(step.serverUrl, step.api, result.value)
            }
            is ApiResult.Failed -> {
                val error = signInError(result.error)
                // A wrong code may be tried again on the same challenge; the others end it.
                if (error != SignInError.INVALID_CODE && error != SignInError.UNREACHABLE) pending = null
                SignInResult.Failed(error)
            }
        }
    }

    fun cancelCode() {
        pending = null
    }

    /** Asks the server who is signed in; keeps the last answer when it cannot be reached. */
    suspend fun refreshUser() = withContext(Dispatchers.IO) {
        val client = api ?: return@withContext
        if (client.sessionToken == null) return@withContext
        (client.me() as? ApiResult.Ok)?.let { _user.value = it.value }
    }

    /**
     * Calls an endpoint of api.md with the session. Null when there is no
     * session; otherwise the server's answer or why it failed.
     */
    suspend fun call(method: String, path: String, body: kotlinx.serialization.json.JsonObject? = null): ApiResult<kotlinx.serialization.json.JsonObject>? =
        withContext(Dispatchers.IO) {
            val client = api ?: return@withContext null
            val result = client.request(method, path, body)
            // Only `unauthorized` means the session ended; a wrong password or
            // code is a 401 too (invalid_credentials, invalid_code; api.md 7).
            val error = (result as? ApiResult.Failed)?.error as? ApiError.Http
            if (error != null && error.status == 401 && (error.code == null || error.code == "unauthorized")) {
                sessions.clearToken()
                client.sessionToken = null
                _status.value = SyncStatus.SignedOut
            }
            result
        }

    /** The server's version and build (api.md 3.7). */
    suspend fun health(): app.dingen.core.sync.ServerHealth? = withContext(Dispatchers.IO) {
        (api?.health() as? ApiResult.Ok)?.value
    }

    private suspend fun finishSignIn(url: String, client: DingenApi, login: LoginResult.SignedIn): SignInResult {
        val userId = login.user.string("id") ?: return SignInResult.Failed(SignInError.UNEXPECTED)
        if (_linking.value && standalone) return beginLink(url, client, login, userId)
        val session = Session(url, userId, login.user.string("email") ?: "")
        mutex.withLock {
            sessions.save(session, login.token)
            open(session, login.token)
        }
        _user.value = login.user
        sync()
        return SignInResult.SignedIn(login.recoveryCodesLeft)
    }

    private fun signInError(error: ApiError): SignInError = when (error) {
        is ApiError.Network -> SignInError.UNREACHABLE
        is ApiError.Malformed -> SignInError.UNEXPECTED
        is ApiError.Http -> when (error.code) {
            "invalid_body" -> SignInError.INVALID_INPUT
            "invalid_credentials" -> SignInError.INVALID_CREDENTIALS
            "account_blocked" -> SignInError.ACCOUNT_BLOCKED
            "too_many_attempts" -> SignInError.TOO_MANY_ATTEMPTS
            "invalid_code" -> SignInError.INVALID_CODE
            "challenge_expired" -> SignInError.CHALLENGE_EXPIRED
            else -> SignInError.UNEXPECTED
        }
    }

    /**
     * Signs out: ends the session on the server and forgets it here. The
     * replica is removed too, unless it still holds changes that were never
     * sent; those wait for the same user to sign in again.
     */
    suspend fun signOut() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val session = _session.value
            // A local profile has no account to sign out of; leaving it comes with linking.
            if (session?.local == true) return@withLock
            val unsent = engine?.queueSize() ?: 0
            runCatching { api?.logout() }
            close()
            sessions.clear()
            if (session != null && unsent == 0) context.deleteDatabase(replicaName(session))
            _session.value = null
            _snapshot.value = Snapshot.EMPTY
            _user.value = null
            _todaySeenHere.value = null
            _status.value = SyncStatus.Idle
            _lastSyncedAt.value = null
        }
    }


    // --- Linking to a server (standalone.md §5, §6) --------------------------

    private var resumeLink: LinkState? = null
    private val _linking = MutableStateFlow(false)
    private val _linkWorking = MutableStateFlow(false)
    private val _linkQuestion = MutableStateFlow<String?>(null)
    private val _linkNotice = MutableStateFlow<LinkNotice?>(null)

    /** True while the sign-in form is shown to link the local profile. */
    val linking: StateFlow<Boolean> = _linking.asStateFlow()

    /** True while the link runs; the app takes no edits then ("Linking…"). */
    val linkWorking: StateFlow<Boolean> = _linkWorking.asStateFlow()

    /** The account (its e-mail) that already has data: the app asks (§6). */
    val linkQuestion: StateFlow<String?> = _linkQuestion.asStateFlow()

    /** What the link ended with, shown once. */
    val linkNotice: StateFlow<LinkNotice?> = _linkNotice.asStateFlow()

    fun linkNoticeShown() {
        _linkNotice.value = null
    }

    /** "Link to a server…" in Settings: the sign-in form, to link. */
    fun startLink() {
        if (standalone) _linking.value = true
    }

    /** Back on the form before signing in: nothing happened. */
    fun cancelLink() {
        if (!_linkWorking.value && _linkQuestion.value == null) _linking.value = false
    }

    /** The replica of the account, opened next to the local one (§5.3, step 2). */
    private class LinkTarget(val session: Session, val token: String, val client: DingenApi, val driver: AndroidSqliteDriver, val engine: SyncEngine)

    private var target: LinkTarget? = null

    private fun openTarget(session: Session, token: String, client: DingenApi): LinkTarget {
        client.sessionToken = token
        val sqlDriver = AndroidSqliteDriver(SqlReplicaStore.Schema, context, replicaName(session))
        return LinkTarget(session, token, client, sqlDriver, SyncEngine(SqlReplicaStore(sqlDriver), client, BuildConfig.VERSION_NAME))
    }

    /** Steps 1 and 2: signed in, then a pull into a new replica of the account. */
    private suspend fun beginLink(url: String, client: DingenApi, login: LoginResult.SignedIn, userId: String): SignInResult {
        val session = Session(url, userId, login.user.string("email") ?: "")
        _linkWorking.value = true
        // The link state first: a stored session without it would open the account at start-up.
        linkStates.save(LinkState(url, userId, LinkState.SIGNED_IN))
        sessions.save(session, login.token)
        val t = openTarget(session, login.token, client)
        target = t
        when (val outcome = t.engine.sync()) {
            SyncOutcome.Synced -> Unit
            else -> {
                abortLink(signOut = true)
                return linkFailed(outcomeFailure(outcome), null)
            }
        }
        if (t.engine.hasLiveData() && !onlyOurData(t)) {
            _linkWorking.value = false
            _linkQuestion.value = session.email
            return SignInResult.SignedIn(login.recoveryCodesLeft)
        }
        continueLink(LinkChoice.MERGE)
        return SignInResult.SignedIn(login.recoveryCodesLeft)
    }

    /**
     * Whether every live entity of the account has an id the link file will
     * send (§6): the data of an earlier attempt that reached the server. Then
     * the app merges without asking.
     */
    private fun onlyOurData(t: LinkTarget): Boolean {
        val local = engine?.takeIf { it.standalone } ?: return false
        val from = localProfiles.linkedFrom
        val ids = if (Profiles.needsNewIds(from, t.session.serverUrl, t.session.userId)) localProfiles.ids(t.session.serverUrl, t.session.userId) else null
        val ours = app.dingen.core.Backup.idsInLinkFile(local.storedRecords(), ids, withTombstones = from != null)
        return t.engine.storedRecords().filter { it.record.data.boolean("deleted") != true }.all { "${it.record.entityType}:${it.record.id}" in ours }
    }

    enum class LinkChoice { MERGE, ACCOUNT_ONLY, CANCEL }

    /** The answer to the question of §6, or MERGE for an empty account. */
    suspend fun continueLink(choice: LinkChoice) = withContext(Dispatchers.IO) {
        _linkQuestion.value = null
        val t = target ?: return@withContext
        if (choice == LinkChoice.CANCEL) {
            abortLink(signOut = true)
            _linking.value = false
            return@withContext
        }
        _linkWorking.value = true
        // Step 3: the safety copy, before anything is sent.
        val copy = try {
            val file = exportFile() ?: error("no local replica")
            SafetyCopies.save(context, app.dingen.core.Backup.fileName(LocalDate.now().toString()), file.toString().toByteArray())
        } catch (e: Exception) {
            abortLink(signOut = true)
            linkFailed(LinkFailure.OTHER, e.message)
            return@withContext
        }
        if (choice == LinkChoice.MERGE) {
            val failure = importStep(t)
            if (failure != null) {
                abortLink(signOut = failure.first == LinkFailure.SIGNED_OUT)
                linkFailed(failure.first, failure.second)
                return@withContext
            }
        }
        switchStep(t, copy, accountOnly = choice == LinkChoice.ACCOUNT_ONLY)
    }

    /** Step 4: the link file, sent with POST /api/import?mode=merge. Null when it went in. */
    private fun importStep(t: LinkTarget): Pair<LinkFailure, String?>? {
        val local = engine?.takeIf { it.standalone } ?: return LinkFailure.OTHER to "no local replica"
        val profile = localProfiles.load() ?: return LinkFailure.OTHER to "no local profile"
        var records = local.storedRecords()
        var linked = localProfiles.linkedFrom != null
        // A copy linked to another account on its own server: new ids, only in
        // the file, from the map the profile keeps for that account, so every
        // later link to it names the same entities (§5.4). The local replica
        // keeps its ids; tombstones go only for entities in the map.
        if (Profiles.needsNewIds(localProfiles.linkedFrom, t.session.serverUrl, t.session.userId)) {
            val ids = HashMap(localProfiles.ids(t.session.serverUrl, t.session.userId))
            records = app.dingen.core.Backup.reIdForLink(records, ids) { app.dingen.core.Ids.ulid() }
            // The map is on the device before the file is sent.
            localProfiles.saveIds(t.session.serverUrl, t.session.userId, ids)
            linked = true
        }
        linkStates.save(LinkState(t.session.serverUrl, t.session.userId, LinkState.IMPORTING))
        val now = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC).format(Instant.now())
        val file = app.dingen.core.Backup.linkFile(
            records, listOf(app.dingen.core.Backup.Space(profile.spaceId, "personal")),
            BuildConfig.VERSION_NAME, now, linked = linked,
        )
        return when (val answer = t.client.request("POST", "/api/import?mode=merge", file)) {
            is ApiResult.Ok -> null
            is ApiResult.Failed -> when (val e = answer.error) {
                is ApiError.Network -> LinkFailure.NETWORK to null
                is ApiError.Malformed -> LinkFailure.INVALID to e.detail
                is ApiError.Http -> when {
                    e.status == 401 -> LinkFailure.SIGNED_OUT to null
                    e.status == 413 || e.code == "too_large" -> LinkFailure.TOO_LARGE to null
                    else -> LinkFailure.INVALID to (e.body?.array("issues")?.firstOrNull()?.asStringOrNull() ?: e.code ?: e.status.toString())
                }
            }
        }
    }

    /** Step 5: "New in Today", a sync round, then the app on the account's replica. */
    private suspend fun switchStep(t: LinkTarget, copy: String?, accountOnly: Boolean) {
        linkStates.save(LinkState(t.session.serverUrl, t.session.userId, LinkState.SWITCHING))
        val profile = localProfiles.load()
        val localKey = profile?.let { TodaySeen.key(LocalProfile.LOCAL_SERVER, it.userId) }
        localKey?.let { seenPrefs.getString("seen:$it", null) }?.let { day ->
            t.client.request("POST", "/api/auth/today-seen", app.dingen.core.jsonObjectOf("date" to kotlinx.serialization.json.JsonPrimitive(day)))
        }
        t.engine.sync()
        t.driver.close()
        target = null
        mutex.withLock {
            open(t.session, t.token)
            profile?.let { context.deleteDatabase(replicaName(it.session())) }
            localKey?.let { seenPrefs.edit().remove("seen:$it").remove("pending:$it").apply() }
            localProfiles.clear()
            linkStates.clear()
        }
        _linkWorking.value = false
        _linking.value = false
        _linkNotice.value = LinkNotice.Done(t.session.serverUrl, t.session.email, copy, accountOnly)
        sync()
        refreshUser()
    }

    /** A failure or Cancel: the app goes on stand-alone as before (§5.3). */
    private fun abortLink(signOut: Boolean) {
        val t = target
        target = null
        if (t != null) {
            if (signOut) runCatching { t.client.logout() }
            t.driver.close()
            context.deleteDatabase(replicaName(t.session))
        }
        sessions.clear()
        linkStates.clear()
        _linkWorking.value = false
    }

    private fun linkFailed(failure: LinkFailure, issue: String?): SignInResult {
        _linking.value = false
        _linkNotice.value = LinkNotice.Failed(failure, issue)
        return SignInResult.SignedIn(null)
    }

    private fun outcomeFailure(outcome: SyncOutcome): LinkFailure = when (outcome) {
        is SyncOutcome.Offline -> LinkFailure.NETWORK
        is SyncOutcome.SignedOut -> LinkFailure.SIGNED_OUT
        else -> LinkFailure.OTHER
    }

    /** An unfinished link at start-up (§5.3). */
    private suspend fun resumeLink(state: LinkState) = withContext(Dispatchers.IO) {
        resumeLink = null
        val stored = sessions.load()
        val token = stored?.second
        val resume = Profiles.resume(state.phase, stored != null && token != null && stored.first.userId == state.userId)
        if (resume == Profiles.Resume.BACK_TO_STANDALONE) {
            stored?.let { context.deleteDatabase(replicaName(it.first)) }
            sessions.clear()
            linkStates.clear()
            return@withContext
        }
        val session = stored!!.first
        val t = openTarget(session, token!!, DingenApi(UrlConnectionTransport(session.serverUrl), token))
        target = t
        _linking.value = true
        _linkWorking.value = true
        if (resume == Profiles.Resume.IMPORT_AGAIN) {
            importStep(t)?.let { failure ->
                abortLink(signOut = failure.first == LinkFailure.SIGNED_OUT)
                linkFailed(failure.first, failure.second)
                return@withContext
            }
        }
        switchStep(t, copy = null, accountOnly = false)
    }

    // --- Signing out with a copy (standalone.md §7) --------------------------

    /**
     * "Continue without a server, with a copy": a new local profile with the
     * records of the spaces the user owns, tombstones included, all in the
     * new local space. True when unsent changes went into the copy (12.4).
     */
    suspend fun signOutKeepingCopy(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val session = _session.value?.takeIf { !it.local } ?: return@withLock false
            val syncEngine = engine ?: return@withLock false
            val unsent = syncEngine.queueSize()
            // The spaces the user owns, from `owner` kept with the cursor; also offline (§7).
            val owned = syncEngine.spaces().filter { it.owned }.mapTo(HashSet()) { it.id }
            val personal = syncEngine.spaces().firstOrNull { it.kind == "personal" }?.id
            val kept = syncEngine.storedRecords().filter { (it.spaceId ?: personal) in owned }
            val day = seenPrefs.getString("seen:" + TodaySeen.key(session.serverUrl, session.userId), null)
            runCatching { api?.logout() }
            close()

            val profile = LocalProfile.create()
            val copyDriver = AndroidSqliteDriver(SqlReplicaStore.Schema, context, replicaName(profile.session()))
            try {
                SqlReplicaStore(copyDriver).transaction { for (r in kept) putRecord(r.copy(spaceId = profile.spaceId)) }
            } finally {
                copyDriver.close()
            }
            localProfiles.save(profile)
            localProfiles.linkedFrom = session.serverUrl to session.userId
            localProfiles.noticeShown = false
            day?.let { seenPrefs.edit().putString("seen:" + TodaySeen.key(LocalProfile.LOCAL_SERVER, profile.userId), it).apply() }
            sessions.clear()
            context.deleteDatabase(replicaName(session))
            _user.value = null
            openLocal(profile)
            unsent > 0
        }
    }

    companion object {
        /** The wait after a local edit before it is pushed; a burst of edits goes in one push. */
        const val SYNC_DELAY_MS = 300L

        /** A round this often while the app is visible (protocol.md 8.8). */
        const val POLL_MS = 15_000L
    }

    private fun replicaName(session: Session): String = replicaFileName(session.serverUrl, session.userId)
}

/**
 * The database file of a replica, one per server and user (protocol.md
 * 8.9). A test pins it: an update must never move an existing user's data.
 */
internal fun replicaFileName(serverUrl: String, userId: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest("$serverUrl\n$userId".toByteArray())
    return "replica-" + digest.take(12).joinToString("") { "%02x".format(it) } + ".db"
}
