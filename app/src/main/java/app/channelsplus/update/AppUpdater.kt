package app.channelsplus.update

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val checkedAt: Long) : UpdateState
    data class Available(val manifest: UpdateManifest) : UpdateState
    data class Downloading(val manifest: UpdateManifest, val percent: Int) : UpdateState
    /** Downloaded, checksum and signature verified, waiting to be installed. */
    data class Ready(val manifest: UpdateManifest) : UpdateState
    data class Installing(val manifest: UpdateManifest) : UpdateState
    /** Android needs "Install unknown apps" turned on for Channels+ first. */
    data class NeedsPermission(val manifest: UpdateManifest) : UpdateState
    data class Failed(val message: String, val manifest: UpdateManifest? = null) : UpdateState
}

/**
 * In-app updates from the Cloudflare endpoint (D23). Android only accepts an update signed with the
 * installed app's key; this checks that, the package name, the version and the checksum before
 * handing the file over, so a bad file fails here with a clear message.
 */
class AppUpdater(context: Context) {
    private val context = context.applicationContext
    private val prefs = this.context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val directory = File(this.context.noBackupFilesDir, "updates")
    private val mutex = Mutex()
    private val _state = MutableStateFlow(restore())
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    // Set while the viewer is the one installing, so Android's confirmation screen may be shown.
    @Volatile private var interactiveInstall = false

    val installedVersionCode: Long
        get() = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))

    suspend fun check(): UpdateCheck = mutex.withLock {
        withContext(Dispatchers.IO) {
            _state.value = UpdateState.Checking
            val result = runCatching { UpdateManifests.evaluate(fetchManifest(), installedVersionCode) }
                .getOrElse {
                    Log.w(TAG, "Update check failed: ${it.javaClass.simpleName}")
                    _state.value = UpdateState.Failed("Couldn't reach the update server. Check the TV's connection.")
                    return@withContext UpdateCheck.Invalid("unreachable")
                }
            _state.value = when (result) {
                UpdateCheck.UpToDate -> {
                    clearDownloads()
                    UpdateState.UpToDate(System.currentTimeMillis())
                }
                is UpdateCheck.Available -> if (isVerifiedDownload(result.manifest)) {
                    UpdateState.Ready(result.manifest)
                } else {
                    UpdateState.Available(result.manifest)
                }
                is UpdateCheck.Invalid -> UpdateState.Failed(result.reason)
            }
            // Named here because R8 renames the classes in release builds.
            val outcome = when (result) {
                UpdateCheck.UpToDate -> "up to date"
                is UpdateCheck.Available -> "available ${result.manifest.versionCode}"
                is UpdateCheck.Invalid -> "invalid"
            }
            Log.i(TAG, "Update check: $outcome")
            result
        }
    }

    /** Downloads and verifies [manifest]. Returns true when the file is ready to install. */
    suspend fun download(manifest: UpdateManifest): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (isVerifiedDownload(manifest)) {
                _state.value = UpdateState.Ready(manifest)
                return@withContext true
            }
            clearDownloads()
            directory.mkdirs()
            val target = apkFile(manifest)
            val temp = File(directory, "${target.name}.part")
            _state.value = UpdateState.Downloading(manifest, 0)
            try {
                val connection = open(manifest.apkUrl, APK_READ_TIMEOUT_MS)
                try {
                    if (connection.responseCode !in 200..299) throw IOException("HTTP ${connection.responseCode}")
                    val total = connection.contentLengthLong.takeIf { it in 1..MAX_APK_BYTES }
                    connection.inputStream.use { input ->
                        temp.outputStream().use { output ->
                            copyVerified(input, output, manifest.sha256, MAX_APK_BYTES) { copied ->
                                if (total != null) _state.value = UpdateState.Downloading(manifest, (copied * 100 / total).toInt())
                            }
                        }
                    }
                } finally {
                    connection.disconnect()
                }
                verifyArchive(temp, manifest)?.let { problem ->
                    _state.value = UpdateState.Failed(problem, manifest)
                    return@withContext false
                }
                if (!temp.renameTo(target)) throw IOException("Could not store update")
                remember(manifest)
                _state.value = UpdateState.Ready(manifest)
                Log.i(TAG, "Update downloaded and verified: ${manifest.versionName}")
                true
            } catch (error: Exception) {
                Log.w(TAG, "Update download failed: ${error.javaClass.simpleName}")
                _state.value = UpdateState.Failed("The update couldn't be downloaded. Try again.", manifest)
                false
            } finally {
                if (temp.exists()) temp.delete()
            }
        }
    }

    /**
     * Hands a verified update to Android. [interactive] is true when the viewer pressed Install, so
     * Android may show its confirmation screen; from the background it only installs when Android
     * allows that without asking, and otherwise waits for the viewer.
     */
    suspend fun install(manifest: UpdateManifest, interactive: Boolean): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            val file = apkFile(manifest)
            if (!isVerifiedDownload(manifest)) {
                _state.value = UpdateState.Available(manifest)
                return@withContext false
            }
            if (!context.packageManager.canRequestPackageInstalls()) {
                _state.value = UpdateState.NeedsPermission(manifest)
                if (interactive) openInstallPermission()
                return@withContext false
            }
            interactiveInstall = interactive
            _state.value = UpdateState.Installing(manifest)
            runCatching { commitSession(file) }
                .onFailure {
                    Log.w(TAG, "Update install could not start: ${it.javaClass.simpleName}")
                    _state.value = UpdateState.Failed("Android couldn't start the update. Try again.", manifest)
                }
                .isSuccess
        }
    }

    /** Called by [UpdateInstallReceiver] with Android's answer. */
    internal fun onInstallResult(status: Int, sessionId: Int, confirm: Intent?) {
        val manifest = restoreManifest()
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                if (interactiveInstall && confirm != null) {
                    runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .onFailure { fallBackToReady(sessionId, manifest) }
                } else {
                    // Android wants the viewer to confirm, which can't happen from the background.
                    fallBackToReady(sessionId, manifest)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Log.i(TAG, "Update installed")
                clearDownloads()
                _state.value = UpdateState.UpToDate(System.currentTimeMillis())
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                _state.value = manifest?.let { UpdateState.Ready(it) } ?: UpdateState.Idle
            }
            else -> {
                Log.w(TAG, "Update install failed: status=$status")
                _state.value = UpdateState.Failed("Android didn't install the update (code $status).", manifest)
            }
        }
    }

    fun openInstallPermission() {
        val forApp = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        // Some TVs only offer the setting under Security.
        val intent = listOf(forApp, Intent(Settings.ACTION_SECURITY_SETTINGS))
            .firstOrNull { it.resolveActivity(context.packageManager) != null } ?: return
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun fallBackToReady(sessionId: Int, manifest: UpdateManifest?) {
        runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
        _state.value = manifest?.let { UpdateState.Ready(it) } ?: UpdateState.Idle
    }

    private fun commitSession(file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
            // Lets Android skip its prompt when it allows that, which is when Channels+ installed itself.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                file.inputStream().use { input ->
                    session.openWrite("update.apk", 0, file.length()).use { output ->
                        input.copyTo(output)
                        session.fsync(output)
                    }
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                val callback = PendingIntent.getBroadcast(context, sessionId, Intent(context, UpdateInstallReceiver::class.java), flags)
                session.commit(callback.intentSender)
            }
        } catch (error: Exception) {
            runCatching { installer.abandonSession(sessionId) }
            throw error
        }
    }

    /** Null when the file is the expected Channels+ release, signed with this app's key. */
    private fun verifyArchive(file: File, manifest: UpdateManifest): String? {
        val archive = archiveInfo(file) ?: return "The downloaded update isn't a valid app."
        if (archive.packageName != context.packageName) return "This update is for a different build of Channels+."
        if (PackageInfoCompat.getLongVersionCode(archive) != manifest.versionCode) return "The update's version doesn't match the server."
        val installed = signerDigests(installedInfo())
        val offered = signerDigests(archive)
        if (installed.isEmpty() || installed != offered) return "The update isn't signed with the Channels+ key."
        return null
    }

    private fun isVerifiedDownload(manifest: UpdateManifest): Boolean {
        val file = apkFile(manifest)
        return file.isFile && restoreManifest() == manifest && runCatching {
            file.inputStream().use { copyVerified(it, NullOutput, manifest.sha256, MAX_APK_BYTES) }
        }.isSuccess
    }

    @SuppressLint("PackageManagerGetSignatures")
    @Suppress("DEPRECATION")
    private fun archiveInfo(file: File): PackageInfo? =
        context.packageManager.getPackageArchiveInfo(file.path, signingFlag())

    @SuppressLint("PackageManagerGetSignatures")
    @Suppress("DEPRECATION")
    private fun installedInfo(): PackageInfo = context.packageManager.getPackageInfo(context.packageName, signingFlag())

    @Suppress("DEPRECATION")
    private fun signingFlag(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun signerDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = info.signingInfo ?: return emptySet()
            if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
        } else {
            info.signatures
        }
        return signatures.orEmpty().map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun fetchManifest(): String {
        val connection = open(UpdateManifests.MANIFEST_URL, MANIFEST_READ_TIMEOUT_MS)
        try {
            if (connection.responseCode !in 200..299) throw IOException("HTTP ${connection.responseCode}")
            val out = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (out.size() + count > MAX_MANIFEST_BYTES) throw IOException("Update information too large")
                    out.write(buffer, 0, count)
                }
            }
            return out.toString(Charsets.UTF_8.name())
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String, readTimeoutMs: Int): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            // A redirect could leave the update host, so it is treated as a failure.
            instanceFollowRedirects = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = readTimeoutMs
            useCaches = false
        }

    private fun apkFile(manifest: UpdateManifest) = File(directory, "ChannelsPlus-${manifest.versionCode}.apk")

    private fun clearDownloads() {
        directory.listFiles().orEmpty().forEach { it.delete() }
        prefs.edit().clear().apply()
    }

    private fun remember(manifest: UpdateManifest) {
        prefs.edit()
            .putLong(CODE, manifest.versionCode)
            .putString(NAME, manifest.versionName)
            .putString(URL_KEY, manifest.apkUrl)
            .putString(SHA, manifest.sha256)
            .putString(CHANGELOG, manifest.changelog)
            .apply()
    }

    private fun restoreManifest(): UpdateManifest? {
        val code = prefs.getLong(CODE, 0L).takeIf { it > 0 } ?: return null
        return UpdateManifest(
            code,
            prefs.getString(NAME, null) ?: return null,
            prefs.getString(URL_KEY, null) ?: return null,
            prefs.getString(SHA, null) ?: return null,
            prefs.getString(CHANGELOG, "").orEmpty(),
        )
    }

    /** A verified download survives restarts; one for a version already installed is cleared. */
    private fun restore(): UpdateState {
        val manifest = restoreManifest() ?: return UpdateState.Idle
        val installed = runCatching { installedVersionCode }.getOrDefault(0L)
        if (manifest.versionCode <= installed || !apkFile(manifest).isFile) {
            clearDownloads()
            return UpdateState.Idle
        }
        return UpdateState.Ready(manifest)
    }

    private object NullOutput : java.io.OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }

    private companion object {
        const val TAG = "ChannelsPlusUpdate"
        const val MAX_APK_BYTES = 150L * 1024L * 1024L
        const val MAX_MANIFEST_BYTES = 64 * 1024
        const val CONNECT_TIMEOUT_MS = 15_000
        const val MANIFEST_READ_TIMEOUT_MS = 15_000
        const val APK_READ_TIMEOUT_MS = 30_000
        const val CODE = "version_code"
        const val NAME = "version_name"
        const val URL_KEY = "apk_url"
        const val SHA = "sha256"
        const val CHANGELOG = "changelog"
    }
}
