package app.channelsplus.update

import app.channelsplus.Features
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import java.security.MessageDigest

/** A release the update server offers, already checked to be safe to download. */
data class UpdateManifest(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val changelog: String,
)

sealed interface UpdateCheck {
    data object UpToDate : UpdateCheck
    data class Available(val manifest: UpdateManifest) : UpdateCheck
    /** The server offered a newer version, but its details can't be trusted or used. */
    data class Invalid(val reason: String) : UpdateCheck
}

/** Reads `version.json` from the Cloudflare update endpoint (D23). */
object UpdateManifests {
    const val HOST = "channelsplusupdates.failfallunited.workers.dev"
    val MANIFEST_URL = manifestUrl(Features.sports)

    /** Personal builds have their own feed, so they never update to a public build without Sports. */
    fun manifestUrl(personal: Boolean): String = if (personal) "https://$HOST/personal/version.json" else "https://$HOST/version.json"
    private const val MAX_NAME = 40
    private const val MAX_CHANGELOG = 2_000
    private val SHA256 = Regex("[0-9a-f]{64}")
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Raw(
        val versionCode: Long = 0,
        val versionName: String = "",
        val apkUrl: String = "",
        val sha256: String = "",
        val changelog: String = "",
    )

    /**
     * Only a newer version is checked further, so an old or half-filled file on the server simply
     * means there is nothing to install.
     */
    fun evaluate(body: String, installedVersionCode: Long): UpdateCheck {
        val raw = runCatching { json.decodeFromString<Raw>(body) }.getOrNull()
            ?: return UpdateCheck.Invalid("The update information could not be read.")
        if (raw.versionCode <= installedVersionCode) return UpdateCheck.UpToDate

        val name = raw.versionName.trim()
        val sha = raw.sha256.trim().lowercase()
        return when {
            name.isEmpty() || name.length > MAX_NAME -> UpdateCheck.Invalid("The update has no usable version name.")
            !SHA256.matches(sha) -> UpdateCheck.Invalid("The update has no checksum, so it can't be verified.")
            !isTrustedApkUrl(raw.apkUrl.trim()) -> UpdateCheck.Invalid("The update is not hosted on the Channels+ update server.")
            else -> UpdateCheck.Available(
                UpdateManifest(raw.versionCode, name, raw.apkUrl.trim(), sha, raw.changelog.trim().take(MAX_CHANGELOG)),
            )
        }
    }

    /** HTTPS, on the update host, under /releases/, ending in .apk. Nothing else is downloaded. */
    fun isTrustedApkUrl(url: String): Boolean = runCatching {
        val uri = URI(url)
        uri.scheme == "https" && uri.host == HOST && uri.port == -1 && uri.userInfo == null &&
            uri.rawQuery == null && uri.rawFragment == null &&
            uri.rawPath.startsWith("/releases/") && uri.rawPath.endsWith(".apk") && ".." !in uri.rawPath
    }.getOrDefault(false)
}

/**
 * Copies a download while hashing it, refusing anything larger than [maxBytes] and anything whose
 * SHA-256 differs from [expectedSha256]. The caller deletes the output when this throws.
 */
internal fun copyVerified(
    input: InputStream,
    output: OutputStream,
    expectedSha256: String,
    maxBytes: Long,
    onProgress: (copied: Long) -> Unit = {},
): Long {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    var copied = 0L
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        copied += count
        if (copied > maxBytes) throw IOException("Update is larger than allowed")
        digest.update(buffer, 0, count)
        output.write(buffer, 0, count)
        onProgress(copied)
    }
    val actual = digest.digest().joinToString("") { "%02x".format(it) }
    if (actual != expectedSha256) throw IOException("Update checksum does not match")
    return copied
}
