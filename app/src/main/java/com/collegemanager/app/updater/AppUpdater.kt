package com.collegemanager.app.updater

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.collegemanager.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** GitHub Releases APK updater. Edit [GITHUB_RELEASES_API] to point at your repo. */
object AppUpdater {

    // Points at the public GitHub repo's latest release.
    const val GITHUB_RELEASES_API =
        "https://api.github.com/repos/aman-dev103/College-Tracker/releases/latest"

    sealed interface UpdateState {
        data object Idle : UpdateState
        data object Checking : UpdateState
        data class Available(
            val version: String,
            val notes: String,
            val apkUrl: String,
            val sizeBytes: Long
        ) : UpdateState
        data object UpToDate : UpdateState
        data class Downloading(val progress: Float) : UpdateState
        data object ReadyToInstall : UpdateState
        data class Error(val message: String) : UpdateState
    }

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    private fun parseVersion(v: String): List<Int> =
        v.trim().trimStart('v', 'V').split('.').mapNotNull {
            it.filter(Char::isDigit).toIntOrNull()
        }

    fun isNewer(remote: String, local: String = BuildConfig.VERSION_NAME): Boolean {
        val r = parseVersion(remote)
        val l = parseVersion(local)
        for (i in 0 until maxOf(r.size, l.size)) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    suspend fun checkForUpdates() {
        _state.value = UpdateState.Checking
        _state.value = withContext(Dispatchers.IO) {
            try {
                val conn = (URL(GITHUB_RELEASES_API).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "CollegeTracker-Updater")
                }
                // 404 = no releases published yet (or private/missing repo) —
                // treat as up to date rather than showing a raw error.
                if (conn.responseCode == 404) {
                    conn.disconnect()
                    return@withContext UpdateState.UpToDate
                }
                if (conn.responseCode != 200) {
                    conn.disconnect()
                    return@withContext UpdateState.Error("Server returned ${conn.responseCode}")
                }
                val json = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val release = JSONObject(json)
                val tag = release.optString("tag_name", "")
                if (!isNewer(tag)) return@withContext UpdateState.UpToDate
                val apkAsset = release.optJSONArray("assets")?.let { arr ->
                    (0 until arr.length()).map { arr.getJSONObject(it) }
                        .firstOrNull { it.optString("name").endsWith(".apk", true) }
                } ?: return@withContext UpdateState.Error("No APK asset in latest release")
                UpdateState.Available(
                    version = tag.trimStart('v', 'V'),
                    notes = release.optString("body", "").take(500),
                    apkUrl = apkAsset.getString("browser_download_url"),
                    sizeBytes = apkAsset.optLong("size", 0)
                )
            } catch (e: Exception) {
                UpdateState.Error(e.message ?: "Update check failed")
            }
        }
    }

    private var apkFile: File? = null

    /** Streams the APK to cacheDir/updates/update.apk, reporting progress 0..1. */
    suspend fun download(context: Context, url: String) {
        _state.value = UpdateState.Downloading(0f)
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val out = File(dir, "update.apk")
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 60_000
                }
                val total = conn.contentLengthLong.coerceAtLeast(1)
                conn.inputStream.use { input ->
                    out.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var read: Int
                        var downloaded = 0L
                        while (input.read(buf).also { read = it } != -1) {
                            output.write(buf, 0, read)
                            downloaded += read
                            _state.value = UpdateState.Downloading(
                                (downloaded.toFloat() / total).coerceIn(0f, 1f)
                            )
                        }
                    }
                }
                conn.disconnect()
                apkFile = out
                _state.value = UpdateState.ReadyToInstall
            } catch (e: Exception) {
                out.delete()
                _state.value = UpdateState.Error(e.message ?: "Download failed")
            }
        }
    }

    /** Returns true if the install intent was launched. */
    fun install(context: Context): Boolean {
        val file = apkFile ?: return false
        // Android 8+: app must be allowed to install unknown packages.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return true
        }
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        return try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(
                        uri, "application/vnd.android.package-archive"
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    fun reset() { _state.value = UpdateState.Idle }
}
