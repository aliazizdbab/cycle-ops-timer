package com.aliazizdbab.cycleopstimer.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.aliazizdbab.cycleopstimer.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class GitHubReleaseResponse(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L
)

data class AppReleaseInfo(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

class GitHubUpdateManager(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
    }

    val installedVersion: String
        get() = BuildConfig.VERSION_NAME

    private val latestReleaseApiUrl: String
        get() = "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest"

    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val connection = (URL(latestReleaseApiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "CycleOpsTimer-Android/${BuildConfig.VERSION_NAME}")
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult.UpToDate(installedVersion)
            }
            if (code !in 200..299) {
                val errBody = runCatching { connection.errorStream?.bufferedReader()?.readText() }.getOrNull()
                return@withContext UpdateCheckResult.Error("HTTP $code ${errBody?.take(120).orEmpty()}".trim())
            }

            val bodyText = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()

            val parsed = json.decodeFromString<GitHubReleaseResponse>(bodyText)
            if (parsed.tagName.isBlank()) {
                return@withContext UpdateCheckResult.UpToDate(installedVersion)
            }

            val apkAsset = parsed.assets.firstOrNull {
                it.name.endsWith(".apk", ignoreCase = true)
            }

            if (VersionComparator.isNewerVersion(parsed.tagName, installedVersion)) {
                UpdateCheckResult.UpdateAvailable(
                    AppReleaseInfo(
                        tagName = parsed.tagName,
                        title = parsed.name.ifBlank { parsed.tagName },
                        releaseNotes = parsed.body.trim(),
                        htmlUrl = parsed.htmlUrl,
                        apkDownloadUrl = apkAsset?.browserDownloadUrl,
                        apkFileName = apkAsset?.name,
                        apkSizeBytes = apkAsset?.size ?: 0L
                    )
                )
            } else {
                UpdateCheckResult.UpToDate(installedVersion)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.localizedMessage ?: e.javaClass.simpleName)
        }
    }

    suspend fun downloadApk(
        downloadUrl: String,
        fileName: String,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean previous downloaded APKs
            updatesDir.listFiles()?.forEach { it.delete() }

            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
            val outFile = File(updatesDir, safeName)

            val connection = openFollowingRedirects(downloadUrl)
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    error("HTTP $code")
                }
                val totalBytes = connection.contentLengthLong
                var downloaded = 0L
                var lastPct = -1

                connection.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                }
                onProgress(100)
                outFile
            } finally {
                connection.disconnect()
            }
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun createUnknownSourcesSettingsIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun createInstallApkIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun openFollowingRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "CycleOpsTimer-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in 301..308) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) error("Redirect without Location header")
                currentUrl = location
            } else {
                return conn
            }
        }
        error("Too many redirects while downloading APK")
    }
}
