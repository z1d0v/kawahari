package io.github.z1d0v.kawahari.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import io.github.z1d0v.kawahari.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

data class ReleaseUpdateInfo(
    val tagName: String,
    val versionName: String,
    val apkName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val expectedSha256: String?,
    val releaseUrl: String,
)

data class AppUpdateState(
    val checking: Boolean = false,
    val available: ReleaseUpdateInfo? = null,
    val upToDateChecked: Boolean = false,
    val downloading: Boolean = false,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val downloadedApk: File? = null,
    val statusText: String? = null,
    val error: String? = null,
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f

    val percentInt: Int
        get() = (fraction * 100f).toInt().coerceIn(0, 100)

    val sizeSummary: String
        get() {
            val doneMb = bytesDownloaded / (1024.0 * 1024.0)
            return if (totalBytes > 0L) {
                val totMb = totalBytes / (1024.0 * 1024.0)
                String.format(Locale.US, "%.1f / %.1f MB", doneMb, totMb)
            } else {
                String.format(Locale.US, "%.1f MB", doneMb)
            }
        }
}

/**
 * Checks GitHub Releases (`z1d0v/kawahari`) for a newer `.apk` release, streams it with live progress,
 * verifies its SHA-256 digest when provided by GitHub, and launches Android's Package Installer via FileProvider.
 */
class AppUpdateManager(
    private val context: Context,
    private val currentVersion: String = BuildConfig.VERSION_NAME,
) {
    private val _state = MutableStateFlow(AppUpdateState())
    val state: StateFlow<AppUpdateState> = _state
    private val cancelled = AtomicBoolean(false)

    suspend fun checkForUpdates(silent: Boolean = false) = withContext(Dispatchers.IO) {
        if (_state.value.checking || _state.value.downloading) return@withContext
        _state.value = _state.value.copy(
            checking = true,
            error = null,
            statusText = if (silent) _state.value.statusText else "Checking GitHub Releases…",
        )
        runCatching {
            val conn = (URL(RELEASES_API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Kawahari-Android/$currentVersion")
            }
            val code = conn.responseCode
            check(code in 200..299) { "GitHub API HTTP $code" }
            val json = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            parseLatestRelease(json, currentVersion)
        }.onSuccess { newer ->
            _state.value = if (newer != null) {
                AppUpdateState(
                    available = newer,
                    upToDateChecked = false,
                    statusText = "New release ${newer.tagName} available",
                )
            } else {
                AppUpdateState(
                    available = null,
                    upToDateChecked = true,
                    statusText = if (silent) null else "Up to date (v$currentVersion)",
                )
            }
        }.onFailure { err ->
            _state.value = _state.value.copy(
                checking = false,
                error = if (silent) null else (err.message ?: "Update check failed"),
                statusText = null,
            )
        }
    }

    fun cancelDownload() {
        cancelled.set(true)
        _state.value = _state.value.copy(
            downloading = false,
            bytesDownloaded = 0L,
            totalBytes = -1L,
            statusText = "Update download cancelled",
        )
    }

    suspend fun downloadAndPromptInstall(info: ReleaseUpdateInfo? = _state.value.available) =
        withContext(Dispatchers.IO) {
            val target = info ?: return@withContext
            if (_state.value.downloading) return@withContext
            cancelled.set(false)
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val destApk = File(updatesDir, target.apkName.ifBlank { "kawahari-${target.versionName}.apk" })
            val tmpApk = File(updatesDir, "${destApk.name}.part")

            _state.value = _state.value.copy(
                downloading = true,
                bytesDownloaded = 0L,
                totalBytes = target.sizeBytes,
                error = null,
                statusText = "Downloading ${target.apkName}…",
            )

            runCatching {
                val conn = (URL(target.downloadUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 45_000
                    setRequestProperty("User-Agent", "Kawahari-Android/$currentVersion")
                }
                check(conn.responseCode in 200..299) { "HTTP ${conn.responseCode} downloading APK" }
                val total = conn.contentLengthLong.takeIf { it > 0L } ?: target.sizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                val buf = ByteArray(64 * 1024)
                var readTotal = 0L
                var lastEmitMs = 0L

                conn.inputStream.use { input ->
                    tmpApk.outputStream().use { output ->
                        while (true) {
                            if (cancelled.get()) error("Cancelled")
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            readTotal += n
                            val nowMs = System.currentTimeMillis()
                            if (nowMs - lastEmitMs >= 120L || (total > 0L && readTotal >= total)) {
                                lastEmitMs = nowMs
                                _state.value = _state.value.copy(
                                    downloading = true,
                                    bytesDownloaded = readTotal,
                                    totalBytes = total,
                                )
                            }
                        }
                    }
                }
                conn.disconnect()

                if (!target.expectedSha256.isNullOrBlank()) {
                    val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
                    check(actualHex.equals(target.expectedSha256, ignoreCase = true)) {
                        "SHA-256 verification failed"
                    }
                }

                if (destApk.exists()) destApk.delete()
                check(tmpApk.renameTo(destApk)) { "Could not save APK file" }
                destApk
            }.onSuccess { apkFile ->
                _state.value = _state.value.copy(
                    downloading = false,
                    downloadedApk = apkFile,
                    statusText = "Verified ${target.tagName} • ready to install",
                    error = null,
                )
                withContext(Dispatchers.Main) {
                    launchSystemInstaller(apkFile)
                }
            }.onFailure { err ->
                if (tmpApk.exists()) tmpApk.delete()
                if (!cancelled.get()) {
                    _state.value = _state.value.copy(
                        downloading = false,
                        error = err.message ?: "Download failed",
                        statusText = null,
                    )
                }
            }
        }

    fun launchSystemInstaller(apkFile: File? = _state.value.downloadedApk) {
        val file = apkFile ?: return
        if (!file.isFile) return
        if (!context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            _state.value = _state.value.copy(
                statusText = "Allow 'Install unknown apps' for Kawahari, then tap Install again.",
            )
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
    }

    companion object {
        const val RELEASES_API_URL = "https://api.github.com/repos/z1d0v/kawahari/releases?per_page=5"

        internal fun parseLatestRelease(json: String, currentVersion: String): ReleaseUpdateInfo? {
            val arr = JSONArray(json)
            var best: ReleaseUpdateInfo? = null
            for (i in 0 until arr.length()) {
                val rel = arr.optJSONObject(i) ?: continue
                if (rel.optBoolean("draft", false)) continue
                val tag = rel.optString("tag_name").trim()
                if (tag.isBlank()) continue
                val ver = tag.removePrefix("v").removePrefix("V")
                if (!isNewerVersion(ver, currentVersion)) continue

                val assets = rel.optJSONArray("assets") ?: continue
                var apkAssetUrl: String? = null
                var apkName: String? = null
                var apkSize = -1L
                var sha256: String? = null
                for (a in 0 until assets.length()) {
                    val asset = assets.optJSONObject(a) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true) && !name.contains("unsigned", ignoreCase = true)) {
                        apkName = name
                        apkAssetUrl = asset.optString("browser_download_url")
                        apkSize = asset.optLong("size", -1L)
                        val digest = asset.optString("digest", "")
                        if (digest.startsWith("sha256:", ignoreCase = true)) {
                            sha256 = digest.substringAfter(':').trim()
                        }
                        break
                    }
                }
                if (apkAssetUrl.isNullOrBlank() || apkName.isNullOrBlank()) continue
                val candidate = ReleaseUpdateInfo(
                    tagName = tag,
                    versionName = ver,
                    apkName = apkName,
                    downloadUrl = apkAssetUrl,
                    sizeBytes = apkSize,
                    expectedSha256 = sha256,
                    releaseUrl = rel.optString("html_url"),
                )
                if (best == null || isNewerVersion(candidate.versionName, best.versionName)) {
                    best = candidate
                }
            }
            return best
        }

        internal fun isNewerVersion(remote: String, current: String): Boolean {
            val r = parseSemverParts(remote)
            val c = parseSemverParts(current)
            val len = maxOf(r.size, c.size)
            for (i in 0 until len) {
                val rv = r.getOrElse(i) { 0 }
                val cv = c.getOrElse(i) { 0 }
                if (rv != cv) return rv > cv
            }
            return false
        }

        private fun parseSemverParts(v: String): List<Int> =
            v.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .split('.')
                .map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    }
}
