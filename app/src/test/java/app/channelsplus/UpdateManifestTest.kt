package app.channelsplus

import app.channelsplus.update.UpdateCheck
import app.channelsplus.update.UpdateManifest
import app.channelsplus.update.UpdateManifests
import app.channelsplus.update.UpdateState
import app.channelsplus.update.UpdateWorker
import app.channelsplus.update.copyVerified
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManifestTest {
    private val sha = "a".repeat(64)
    private fun manifest(code: Long = 201, url: String = "https://${UpdateManifests.HOST}/releases/ChannelsPlus-2.0.1.apk", hash: String = sha) =
        """{"versionCode":$code,"versionName":"2.0.1","apkUrl":"$url","sha256":"$hash","changelog":"Fixes","extra":1}"""

    @Test
    fun newerValidReleaseIsOffered() {
        val check = UpdateManifests.evaluate(manifest(), installedVersionCode = 200)
        check as UpdateCheck.Available
        assertEquals(201L, check.manifest.versionCode)
        assertEquals("2.0.1", check.manifest.versionName)
        assertEquals("Fixes", check.manifest.changelog)
    }

    @Test
    fun sameOrOlderVersionIsUpToDateEvenWhenTheRestIsIncomplete() {
        // The live file at the time of writing: version 3 with an empty checksum.
        val live = """{"versionCode":3,"versionName":"1.0.3","apkUrl":"https://channelsplus-updates.pages.dev/x.apk","sha256":""}"""
        assertEquals(UpdateCheck.UpToDate, UpdateManifests.evaluate(live, installedVersionCode = 200))
        assertEquals(UpdateCheck.UpToDate, UpdateManifests.evaluate(manifest(code = 200), installedVersionCode = 200))
    }

    @Test
    fun backgroundInstallRetriesOnlyWhenAndroidCouldNotStartIt() {
        val manifest = UpdateManifest(201, "2.0.1", "https://${UpdateManifests.HOST}/releases/a.apk", sha, "")
        assertTrue(UpdateWorker.shouldRetryInstall(started = false, UpdateState.Failed("couldn't start", manifest)))
        assertFalse(UpdateWorker.shouldRetryInstall(started = false, UpdateState.NeedsPermission(manifest)))
        assertFalse(UpdateWorker.shouldRetryInstall(started = false, UpdateState.Ready(manifest)))
        assertFalse(UpdateWorker.shouldRetryInstall(started = true, UpdateState.Installing(manifest)))
    }

    @Test
    fun personalBuildsReadTheirOwnFeedOnTheSameHost() {
        assertEquals("https://${UpdateManifests.HOST}/version.json", UpdateManifests.manifestUrl(personal = false))
        assertEquals("https://${UpdateManifests.HOST}/personal/version.json", UpdateManifests.manifestUrl(personal = true))
        assertEquals(UpdateManifests.manifestUrl(BuildConfig.PERSONAL), UpdateManifests.MANIFEST_URL)
    }

    @Test
    fun newerReleaseWithoutAUsableChecksumIsRefused() {
        assertTrue(UpdateManifests.evaluate(manifest(hash = ""), 200) is UpdateCheck.Invalid)
        assertTrue(UpdateManifests.evaluate(manifest(hash = "xyz"), 200) is UpdateCheck.Invalid)
    }

    @Test
    fun onlyHttpsReleasesOnTheUpdateHostAreTrusted() {
        val host = UpdateManifests.HOST
        assertTrue(UpdateManifests.isTrustedApkUrl("https://$host/releases/ChannelsPlus-2.0.1.apk"))
        listOf(
            "http://$host/releases/a.apk",
            "https://evil.example/releases/a.apk",
            "https://$host.evil.example/releases/a.apk",
            "https://user@$host/releases/a.apk",
            "https://$host:8443/releases/a.apk",
            "https://$host/other/a.apk",
            "https://$host/releases/../a.apk",
            "https://$host/releases/a.apk?x=1",
            "https://$host/releases/a.zip",
        ).forEach { assertFalse(it, UpdateManifests.isTrustedApkUrl(it)) }
        assertTrue(UpdateManifests.evaluate(manifest(url = "https://evil.example/releases/a.apk"), 200) is UpdateCheck.Invalid)
    }

    @Test
    fun unreadableBodyIsInvalid() {
        assertTrue(UpdateManifests.evaluate("<html>", 200) is UpdateCheck.Invalid)
    }

    @Test
    fun downloadsAreCheckedAgainstTheirHashAndSize() {
        val bytes = ByteArray(200_000) { (it % 251).toByte() }
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        val out = ByteArrayOutputStream()
        assertEquals(bytes.size.toLong(), copyVerified(ByteArrayInputStream(bytes), out, hash, maxBytes = 1_000_000))
        assertTrue(bytes.contentEquals(out.toByteArray()))

        val wrongHash = runCatching { copyVerified(ByteArrayInputStream(bytes), ByteArrayOutputStream(), sha, 1_000_000) }
        assertTrue(wrongHash.exceptionOrNull() is IOException)
        val tooLarge = runCatching { copyVerified(ByteArrayInputStream(bytes), ByteArrayOutputStream(), hash, maxBytes = 1_000) }
        assertTrue(tooLarge.exceptionOrNull() is IOException)
    }
}
