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

    /** Whether the no-back-up notice was shown for this profile (standalone.md §4.3): once, never again. */
    var noticeShown: Boolean
        get() = prefs.getBoolean(KEY_NOTICE, false)
        set(value) = prefs.edit().putBoolean(KEY_NOTICE, value).apply()

    companion object {
        /** Not "session": a test holds that the two stores never share a file. */
        const val PREFS = "local-profile"
        private const val KEY_USER = "userId"
        private const val KEY_SPACE = "spaceId"
        private const val KEY_NOTICE = "noBackupNoticeShown"
    }
}

/** Which profile opens at start-up: a server session always wins, so a user with a server notices nothing. */
object Profiles {
    enum class Start { SERVER, LOCAL, NONE }

    fun atStart(hasSession: Boolean, hasLocalProfile: Boolean): Start = when {
        hasSession -> Start.SERVER
        hasLocalProfile -> Start.LOCAL
        else -> Start.NONE
    }
}
