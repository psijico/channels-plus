package app.channelsplus.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class Credential(val prefKey: String) {
    Tmdb("tmdb"),
    MdbList("mdblist"),
    SportsStreams("sports"),
}

/**
 * The viewer's own API keys, sealed with an Android Keystore key that never leaves the device.
 * Values are never logged and are only read back for network calls.
 */
class CredentialStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("credentials", Context.MODE_PRIVATE)
    private val _saved = MutableStateFlow(savedSet())

    /** Which keys are present, for the UI. The values themselves are not exposed here. */
    val saved: StateFlow<Set<Credential>> = _saved.asStateFlow()

    fun get(credential: Credential): String? = readOrForget(prefs.getString(credential.prefKey, null), ::open) { error ->
        Log.w(TAG, "Saved ${credential.name} key can't be read: ${error.javaClass.simpleName}")
        prefs.edit().remove(credential.prefKey).apply()
        _saved.value = savedSet()
    }

    fun set(credential: Credential, value: String?) {
        val trimmed = value?.trim().orEmpty()
        prefs.edit().apply {
            if (trimmed.isEmpty()) remove(credential.prefKey) else putString(credential.prefKey, seal(trimmed))
        }.apply()
        _saved.value = savedSet()
    }

    private fun savedSet(): Set<Credential> = Credential.entries.filter { prefs.contains(it.prefKey) }.toSet()

    private fun seal(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + body, Base64.NO_WRAP)
    }

    private fun open(sealed: String): String {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        }
        return String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }

    internal companion object {
        /** True when stored ciphertext is damaged or was sealed with a key that no longer exists. */
        fun isUnreadable(error: Throwable): Boolean = error is AEADBadTagException || error is IllegalArgumentException

        /**
         * Opens [sealed]. A key that can never be read again is passed to [forget], so the app asks for
         * it instead of showing it as saved. Other errors may pass, such as the Keystore not being ready
         * yet, so they leave it alone.
         */
        fun readOrForget(sealed: String?, open: (String) -> String, forget: (Throwable) -> Unit): String? {
            if (sealed == null) return null
            return runCatching { open(sealed) }.getOrElse { error ->
                if (isUnreadable(error)) forget(error)
                null
            }
        }

        private const val TAG = "ChannelsPlus"
        private const val KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "channelsplus.credentials"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
    }
}
