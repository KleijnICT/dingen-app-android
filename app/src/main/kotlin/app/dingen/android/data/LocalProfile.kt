package app.dingen.android.data

import android.content.Context
import app.dingen.core.Ids

/**
 * The local profile of standalone.md §2.2: it stands in for the account when
 * Dingen is used without a server. Both ids are ULIDs made on this device;
 * the user id names the profile and its replica and is never sent, the
 * space id is the `spaceId` of every record.
 */
data class LocalProfile(val userId: String, val spaceId: String) {
    /** The session the rest of the app sees: no server, no token, no email. */
    fun session(): Session = Session(LOCAL_SERVER, userId, "", local = true)

    companion object {
        /** Stands in for a server address; never a URL, never contacted. */
        const val LOCAL_SERVER = "local:"

        fun create(): LocalProfile = LocalProfile(Ids.ulid(), Ids.ulid())
    }
}

/**
 * Keeps the local profile, in preferences of its own: the session of a
 * server account ([SessionStore], with its key in the Keystore) is never
 * read or written here.
 */
class LocalProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): LocalProfile? {
        val user = prefs.getString(KEY_USER, null) ?: return null
        val space = prefs.getString(KEY_SPACE, null) ?: return null
        return LocalProfile(user, space)
    }

    fun save(profile: LocalProfile) {
        prefs.edit().putString(KEY_USER, profile.userId).putString(KEY_SPACE, profile.spaceId).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    /**
     * Where a copy came from (standalone.md §7): the server and user id, or
     * null for a profile that was always stand-alone. A copy sends its
     * tombstones when linked (§5.3).
     */
    var linkedFrom: Pair<String, String>?
        get() {
            val server = prefs.getString(KEY_FROM_SERVER, null) ?: return null
            val user = prefs.getString(KEY_FROM_USER, null) ?: return null
            return server to user
        }
        set(value) = prefs.edit().apply {
            if (value == null) remove(KEY_FROM_SERVER).remove(KEY_FROM_USER) else putString(KEY_FROM_SERVER, value.first).putString(KEY_FROM_USER, value.second)
        }.apply()

    /** Whether the no-back-up notice was shown for this profile (standalone.md §4.3): once, never again. */
    var noticeShown: Boolean
        get() = prefs.getBoolean(KEY_NOTICE, false)
        set(value) = prefs.edit().putBoolean(KEY_NOTICE, value).apply()

    /**
     * A copy's new ids for one account (standalone.md §5.4): `<entityType>:<old
     * id>` to the new id, kept for every later link to that account, also
     * after a link that stopped. Empty for an account it was never linked
     * to. They go with the profile ([clear]).
     */
    fun ids(server: String, userId: String): Map<String, String> =
        (prefs.getString(idsKey(server, userId), null)?.let { app.dingen.core.parseJsonOrNull(it) } as? kotlinx.serialization.json.JsonObject)
            ?.mapNotNull { (k, v) -> (v as? kotlinx.serialization.json.JsonPrimitive)?.content?.let { k to it } }?.toMap() ?: emptyMap()

    /** Written at once (commit): the map must be on the device before the file is sent. */
    fun saveIds(server: String, userId: String, ids: Map<String, String>) {
        val json = kotlinx.serialization.json.JsonObject(ids.mapValues { kotlinx.serialization.json.JsonPrimitive(it.value) })
        prefs.edit().putString(idsKey(server, userId), json.toString()).commit()
    }

    private fun idsKey(server: String, userId: String) = "ids:$server|$userId"

    companion object {
        /** Not "session": a test holds that the two stores never share a file. */
        const val PREFS = "local-profile"
        private const val KEY_USER = "userId"
        private const val KEY_SPACE = "spaceId"
        private const val KEY_NOTICE = "noBackupNoticeShown"
        private const val KEY_FROM_SERVER = "linkedFromServer"
        private const val KEY_FROM_USER = "linkedFromUser"
    }
}

/**
 * The link state of standalone.md §5.3, next to the local replica: written
 * before each step of a link, removed at the end. At start-up it means a
 * link did not finish.
 */
data class LinkState(val server: String, val userId: String, val phase: String) {
    companion object {
        const val SIGNED_IN = "signed-in"
        const val IMPORTING = "importing"
        const val SWITCHING = "switching"
    }
}

class LinkStateStore(context: Context) {
    private val prefs = context.getSharedPreferences("link-state", Context.MODE_PRIVATE)

    fun load(): LinkState? {
        val server = prefs.getString("server", null) ?: return null
        val user = prefs.getString("userId", null) ?: return null
        val phase = prefs.getString("phase", null) ?: return null
        return LinkState(server, user, phase)
    }

    /** Written at once (commit): a crash right after must find it. */
    fun save(state: LinkState) {
        prefs.edit().putString("server", state.server).putString("userId", state.userId).putString("phase", state.phase).remove("ids").commit()
    }

    fun clear() {
        prefs.edit().clear().commit()
    }
}

/** Which profile opens at start-up: a server session always wins, so a user with a server notices nothing. */
object Profiles {
    enum class Start { SERVER, LOCAL, NONE, RESUME_LINK }

    /**
     * An unfinished link of a local profile comes first: during a link the
     * account's session is already stored, but the local replica is still
     * the app's data (standalone.md §5.3).
     */
    fun atStart(hasSession: Boolean, hasLocalProfile: Boolean, hasLinkState: Boolean = false): Start = when {
        hasLinkState && hasLocalProfile -> Start.RESUME_LINK
        hasSession -> Start.SERVER
        hasLocalProfile -> Start.LOCAL
        else -> Start.NONE
    }

    /** What an unfinished link does at start-up (§5.3): back to stand-alone, send the file again, or switch. */
    enum class Resume { BACK_TO_STANDALONE, IMPORT_AGAIN, SWITCH }

    fun resume(phase: String, hasSession: Boolean): Resume = when {
        !hasSession -> Resume.BACK_TO_STANDALONE
        phase == LinkState.IMPORTING -> Resume.IMPORT_AGAIN
        phase == LinkState.SWITCHING -> Resume.SWITCH
        else -> Resume.BACK_TO_STANDALONE
    }

    /** A copy linked to another account on its own server gets new ids first (§5.4). */
    fun needsNewIds(linkedFrom: Pair<String, String>?, server: String, userId: String): Boolean =
        linkedFrom != null && linkedFrom.first == server && linkedFrom.second != userId
}
