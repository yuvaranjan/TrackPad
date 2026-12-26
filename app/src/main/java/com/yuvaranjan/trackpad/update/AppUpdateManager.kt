package com.yuvaranjan.trackpad.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.yuvaranjan.trackpad.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val versionName: String,
    val title: String,
    val notes: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long
)

sealed class UpdateState {
    data object Idle : UpdateState()
    data object Checking : UpdateState()
    data object UpToDate : UpdateState()
    data class Available(val release: ReleaseInfo) : UpdateState()
    data class Downloading(val release: ReleaseInfo, val progress: Float) : UpdateState()
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File) : UpdateState()
    data class Error(val message: String) : UpdateState()
}

class AppUpdateManager(
    private val owner: String = GITHUB_OWNER,
    private val repo: String = GITHUB_REPO
) {
    companion object {
        const val GITHUB_OWNER = "yuvaranjan"
        const val GITHUB_REPO = "TrackPad"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 20_000
        private const val PREFS_NAME = "trackpad_update_prefs"
        private const val KEY_SKIPPED_VERSION = "skipped_version"
    }

    private var appContext: Context? = null
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _hasAvailableUpdate = MutableStateFlow(false)
    val hasAvailableUpdate: StateFlow<Boolean> = _hasAvailableUpdate.asStateFlow()

    private var pendingInstallFile: File? = null

    fun attachContext(context: Context) {
        appContext = context.applicationContext
    }

    suspend fun checkForUpdate(silent: Boolean = false) {
        if (_state.value is UpdateState.Checking || _state.value is UpdateState.Downloading) return
        if (!silent) {
            _state.value = UpdateState.Checking
        }

        val result = withContext(Dispatchers.IO) {
            runCatching { fetchLatestRelease() }
        }

        result.onSuccess { release ->
            if (release == null) {
                if (!silent) {
                    _state.value = UpdateState.UpToDate
                }
                return@onSuccess
            }
            if (isNewerVersion(release.versionName, BuildConfig.VERSION_NAME)) {
                _hasAvailableUpdate.value = true
                val skipped = getSkippedVersion()
                if (silent && skipped == release.versionName) {
                    return@onSuccess
                }
                _state.value = UpdateState.Available(release)
            } else {
                _hasAvailableUpdate.value = false
                if (!silent) {
                    _state.value = UpdateState.UpToDate
                }
            }
        }.onFailure { err ->
            if (!silent) {
                _state.value = UpdateState.Error(err.message ?: "Failed to check for updates")
            }
        }
    }

    suspend fun downloadAndInstall(context: Context, release: ReleaseInfo) {
        if (_state.value is UpdateState.Downloading) return
        clearSkippedVersion()
        _state.value = UpdateState.Downloading(release, 0f)

        val downloadResult = withContext(Dispatchers.IO) {
            runCatching { downloadApk(context, release) }
        }

        downloadResult.onSuccess { apkFile ->
            pendingInstallFile = apkFile
            _state.value = UpdateState.ReadyToInstall(release, apkFile)
            installApk(context, apkFile)
        }.onFailure { err ->
            _state.value = UpdateState.Error(err.message ?: "Download failed")
        }
    }

    fun resumePendingInstallIfPermitted(context: Context) {
        val file = pendingInstallFile ?: return
        if (file.exists() && context.packageManager.canRequestPackageInstalls()) {
            pendingInstallFile = null
            launchInstaller(context, file)
        }
    }

    fun installApk(context: Context, apkFile: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            pendingInstallFile = apkFile
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return
        }
        launchInstaller(context, apkFile)
    }

    fun dismissPrompt(skipVersion: String? = null) {
        if (!skipVersion.isNullOrBlank()) {
            setSkippedVersion(skipVersion)
        }
        when (_state.value) {
            is UpdateState.Available,
            is UpdateState.ReadyToInstall,
            is UpdateState.UpToDate,
            is UpdateState.Error -> _state.value = UpdateState.Idle
            else -> Unit
        }
    }

    private fun getSkippedVersion(): String? {
        val ctx = appContext ?: return null
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SKIPPED_VERSION, null)
    }

    private fun setSkippedVersion(version: String) {
        val ctx = appContext ?: return
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SKIPPED_VERSION, version)
            .apply()
    }

    private fun clearSkippedVersion() {
        val ctx = appContext ?: return
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SKIPPED_VERSION)
            .apply()
    }

    private fun launchInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun fetchLatestRelease(): ReleaseInfo? {
        val apiUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "TrackPad-Android/${BuildConfig.VERSION_NAME}")
        }

        try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (code !in 200..299) {
                throw IllegalStateException("GitHub API returned HTTP $code")
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            if (json.optBoolean("draft", false)) return null

            val tagName = json.optString("tag_name", "").trim()
            val cleanVersion = tagName.removePrefix("v").removePrefix("V")
            if (cleanVersion.isBlank()) return null

            val assets = json.optJSONArray("assets") ?: return null
            var apkName: String? = null
            var apkUrl: String? = null
            var apkSize = 0L

            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkName = name
                    apkUrl = asset.optString("browser_download_url", "")
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }

            if (apkName.isNullOrBlank() || apkUrl.isNullOrBlank()) return null

            return ReleaseInfo(
                versionName = cleanVersion,
                title = json.optString("name", tagName).ifBlank { tagName },
                notes = json.optString("body", "").trim(),
                apkName = apkName,
                apkDownloadUrl = apkUrl,
                apkSizeBytes = apkSize
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadApk(context: Context, release: ReleaseInfo): File {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean previous APKs in updates cache
        updatesDir.listFiles()?.forEach { old ->
            if (old.name.endsWith(".apk", ignoreCase = true)) {
                old.delete()
            }
        }

        val targetFile = File(updatesDir, release.apkName)
        val tempFile = File(updatesDir, "${release.apkName}.tmp")
        if (tempFile.exists()) tempFile.delete()
        var currentUrl = release.apkDownloadUrl
        var redirects = 0

        while (true) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "TrackPad-Android/${BuildConfig.VERSION_NAME}")
            }

            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Redirect missing Location header")
                    if (++redirects > 5) throw IllegalStateException("Too many redirects")
                    currentUrl = location
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Download failed with HTTP $code")
                }

                val totalBytes = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSizeBytes
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)

                conn.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val progress = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                _state.value = UpdateState.Downloading(release, progress)
                            }
                        }
                    }
                }
                if (tempFile.length() <= 0L) {
                    tempFile.delete()
                    throw IllegalStateException("Downloaded APK is empty")
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                return targetFile
            } finally {
                conn.disconnect()
            }
        }
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val remoteParts = parseVersionParts(remote)
        val currentParts = parseVersionParts(current)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun parseVersionParts(version: String): List<Int> {
        return version
            .removePrefix("v")
            .removePrefix("V")
            .split(".", "-")
            .mapNotNull { part ->
                part.takeWhile { it.isDigit() }.toIntOrNull()
            }
    }
}
