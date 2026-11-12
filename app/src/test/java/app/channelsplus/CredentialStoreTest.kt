package app.channelsplus

import app.channelsplus.data.CredentialStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyStoreException
import java.security.ProviderException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class CredentialStoreTest {
    @Test
    fun aKeySealedWithAnotherKeyIsUnreadable() {
        val iv = ByteArray(12)
        val sealed = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(ByteArray(32) { 1 }, "AES"), GCMParameterSpec(128, iv))
            doFinal("example".toByteArray())
        }
        val error = runCatching {
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(ByteArray(32) { 2 }, "AES"), GCMParameterSpec(128, iv))
                doFinal(sealed)
            }
        }.exceptionOrNull()!!
        assertTrue(error is AEADBadTagException)
        assertTrue(CredentialStore.isUnreadable(error))
        // Too short or not Base64.
        assertTrue(CredentialStore.isUnreadable(IllegalArgumentException("bad base-64")))
    }

    @Test
    fun anUnreadableKeyIsForgottenAndAReadableOneReturned() {
        val forgotten = mutableListOf<Throwable>()
        assertEquals("plain", CredentialStore.readOrForget("sealed", { "plain" }) { forgotten += it })
        assertNull(CredentialStore.readOrForget(null, { error("not called") }) { forgotten += it })
        assertTrue(forgotten.isEmpty())

        assertNull(CredentialStore.readOrForget("damaged", { throw AEADBadTagException("tag mismatch") }) { forgotten += it })
        assertNull(CredentialStore.readOrForget("short", { throw IllegalArgumentException("bad base-64") }) { forgotten += it })
        assertEquals(2, forgotten.size)
    }

    @Test
    fun aKeystoreHiccupKeepsTheSavedKey() {
        val forgotten = mutableListOf<Throwable>()
        for (error in listOf(KeyStoreException("not ready"), ProviderException("busy"), IllegalStateException("locked"))) {
            assertNull(CredentialStore.readOrForget("sealed", { throw error }) { forgotten += it })
        }
        assertTrue(forgotten.isEmpty())
    }

    @Test
    fun keystoreTroubleKeepsTheSavedKey() {
        assertFalse(CredentialStore.isUnreadable(KeyStoreException("not ready")))
        assertFalse(CredentialStore.isUnreadable(ProviderException("busy")))
        assertFalse(CredentialStore.isUnreadable(IllegalStateException("locked")))
    }
}
