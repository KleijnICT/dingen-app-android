package app.dingen.android.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Who is signed in, and where. [local] for the local profile of a
 * stand-alone app ([LocalProfile]): then there is no server and no token.
 */
data class Session(val serverUrl: String, val userId: String, val email: String, val local: Boolean = false)

/**
 * Keeps the session on the device. The session token is encrypted with an
 * AES key that lives in the Android Keystore and never leaves it; only the
 * ciphertext is written to the app's private preferences.
 */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): Pair<Session, String?>? {
        val server = prefs.getString(KEY_SERVER, null) ?: return null
        val userId = prefs.getString(KEY_USER, null) ?: return null
        val email = prefs.getString(KEY_EMAIL, null) ?: ""
        val token = prefs.getString(KEY_TOKEN, null)?.let { decrypt(it) }
        return Session(server, userId, email) to token
    }

    fun save(session: Session, token: String) {
        prefs.edit()
            .putString(KEY_SERVER, session.serverUrl)
            .putString(KEY_USER, session.userId)
            .putString(KEY_EMAIL, session.email)
            .putString(KEY_TOKEN, encrypt(token))
            .apply()
    }

    /** Forgets the token but remembers who was signed in, to sign in again on the same replica. */
    fun clearToken() {
        prefs.edit().remove(KEY_TOKEN).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    /** The last server address and email, to fill in the sign-in form. */
    var lastServerUrl: String?
        get() = hints.getString(KEY_SERVER, null)
        set(value) = hints.edit().putString(KEY_SERVER, value).apply()

    var lastEmail: String?
        get() = hints.getString(KEY_EMAIL, null)
        set(value) = hints.edit().putString(KEY_EMAIL, value).apply()

    /** Whether the user chose "Self-hosted" on the sign-in form; null when never chosen. */
    var selfHosted: Boolean?
        get() = if (hints.contains(KEY_SELF_HOSTED)) hints.getBoolean(KEY_SELF_HOSTED, false) else null
        set(value) = hints.edit().apply { if (value == null) remove(KEY_SELF_HOSTED) else putBoolean(KEY_SELF_HOSTED, value) }.apply()

    private val hints = context.getSharedPreferences("sign-in-hints", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    /** Null when the token cannot be read any more (the key is gone, for example after a restore). */
    private fun decrypt(stored: String): String? =
        try {
            val (iv, encrypted) = stored.split(":", limit = 2).map { Base64.decode(it, Base64.NO_WRAP) }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            cipher.doFinal(encrypted).toString(Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }

    internal companion object {
        const val PREFS = "session"
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "dingen-session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_SERVER = "serverUrl"
        const val KEY_USER = "userId"
        const val KEY_EMAIL = "email"
        const val KEY_TOKEN = "token"
        const val KEY_SELF_HOSTED = "selfHosted"
    }
}
