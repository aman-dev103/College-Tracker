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

/** GitHub Releases APK updater with optional bsdiff delta patches. */
object AppUpdater {

    const val GITHUB_RELEASES_API =
        "https://api.github.com/repos/aman-dev103/College-Tracker/releases/latest"

    sealed interface UpdateState {
        data object Idle : UpdateState
        data object Checking : UpdateState
        data class Available(
            val version: String,
            val notes: String,
            val apkUrl: String,
            val sizeBytes: Long,
            val isDelta: Boolean,
            val patchUrl: String?,
            val patchSizeBytes: Long
        ) : UpdateState
        data object UpToDate : UpdateState
        data class Downloading(
            val progress: Float,
            val downloadedBytes: Long,
            val totalBytes: Long
        ) : UpdateState
        data object Patching : UpdateState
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

    private data class Asset(val name: String, val url: String, val size: Long)

    private fun fetchJson(url: String): JSONObject? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "CollegeTracker-Android")
            setRequestProperty("Connection", "close")
        }
        return try {
            if (conn.responseCode == 404) {
                conn.disconnect()
                return null
            }
            if (conn.responseCode != 200) {
                conn.disconnect()
                return JSONObject("{\"__error\":\"${conn.responseCode}\"}")
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            JSONObject(text)
        } catch (e: java.io.IOException) {
            conn.disconnect()
            throw e // let the caller retry transient socket errors
        } catch (e: Exception) {
            conn.disconnect()
            JSONObject("{\"__error\":\"${e.message ?: "fetch failed"}\"}")
        }
    }

    /** One automatic retry after 500ms for transient IOException failures. */
    private suspend fun <T> withRetry(block: suspend () -> T): T = try {
        block()
    } catch (e: java.io.IOException) {
        kotlinx.coroutines.delay(500)
        block()
    }

    suspend fun checkForUpdates() {
        _state.value = UpdateState.Checking
        _state.value = withContext(Dispatchers.IO) {
            try {
                val release = withRetry { fetchJson(GITHUB_RELEASES_API) }
                    ?: return@withContext UpdateState.UpToDate
                if (release.has("__error")) {
                    return@withContext UpdateState.Error(release.getString("__error"))
                }
                val tag = release.optString("tag_name", "")
                if (!isNewer(tag)) return@withContext UpdateState.UpToDate

                val assets = release.optJSONArray("assets")?.let { arr ->
                    (0 until arr.length()).map {
                        val o = arr.getJSONObject(it)
                        Asset(
                            o.optString("name"),
                            o.optString("browser_download_url"),
                            o.optLong("size", 0)
                        )
                    }
                } ?: emptyList()

                val apk = assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true)
                } ?: return@withContext UpdateState.Error("No APK asset in latest release")

                // Delta-first: look for patch_v<installed>_to_v<new>.bsdiff
                val newVer = tag.trimStart('v', 'V')
                val patchName = "patch_v${BuildConfig.VERSION_NAME}_to_v$newVer.bsdiff"
                val patch = assets.firstOrNull { it.name.equals(patchName, true) }

                UpdateState.Available(
                    version = newVer,
                    notes = release.optString("body", "").take(2000),
                    apkUrl = apk.url,
                    sizeBytes = apk.size,
                    isDelta = patch != null,
                    patchUrl = patch?.url,
                    patchSizeBytes = patch?.size ?: 0
                )
            } catch (e: Exception) {
                UpdateState.Error(e.message ?: "Update check failed")
            }
        }
    }

    private var apkFile: File? = null
    private var pendingPatchUrl: String? = null
    private var pendingApkUrl: String? = null
    private var appContext: Context? = null

    private fun openAssetConnection(url: String): Pair<HttpURLConnection, Int> {
        // GitHub asset URLs 302 to a signed CDN URL — follow redirects manually
        // (up to 5 hops) and request raw bytes, not the GitHub API JSON.
        var current = url
        var hops = 0
        while (true) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("User-Agent", "CollegeTracker-Android")
                setRequestProperty("Connection", "close")
            }
            conn.connect()
            val code = conn.responseCode
            if (code !in intArrayOf(301, 302, 303, 307, 308)) {
                return conn to code
            }
            val location = conn.getHeaderField("Location")
            conn.disconnect()
            if (location.isNullOrBlank()) throw java.io.IOException("Redirect without Location")
            hops++
            if (hops > 5) throw java.io.IOException("Too many redirects")
            current = if (location.startsWith("http")) location
            else URL(URL(current), location).toString()
        }
    }

    private suspend fun downloadTo(url: String, dest: File, onProgress: (Float, Long, Long) -> Unit) {
        // All socket + file I/O strictly on Dispatchers.IO — calling this from
        // the main thread throws NetworkOnMainThreadException.
        withContext(Dispatchers.IO) {
            val (conn, code) = openAssetConnection(url)
            try {
                if (code !in 200..299) {
                    throw java.io.IOException("HTTP $code")
                }
                val total = conn.contentLengthLong.coerceAtLeast(1)
                conn.inputStream.use { input ->
                    dest.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var read: Int
                        var downloaded = 0L
                        while (input.read(buf).also { read = it } != -1) {
                            output.write(buf, 0, read)
                            downloaded += read
                            onProgress(
                                (downloaded.toFloat() / total).coerceIn(0f, 1f),
                                downloaded, total
                            )
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * Downloads the update. For delta releases, fetches the .bsdiff patch and
     * reconstructs the APK locally; falls back to the full APK on any failure.
     */
    suspend fun download(context: Context, available: UpdateState.Available) {
        appContext = context.applicationContext
        pendingPatchUrl = available.patchUrl
        pendingApkUrl = available.apkUrl
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clear stale/partial downloads from previous attempts.
        File(dir, "update.apk").delete()
        File(dir, "update.bsdiff").delete()

        if (available.isDelta && available.patchUrl != null) {
            val patchFile = File(dir, "update.bsdiff")
            try {
                withRetry {
                    downloadTo(available.patchUrl, patchFile) { p, d, t ->
                        _state.value = UpdateState.Downloading(p, d, t)
                    }
                }
                _state.value = UpdateState.Patching
                val result = withContext(Dispatchers.IO) {
                    try {
                        val oldApk = File(context.applicationInfo.sourceDir)
                        val out = File(dir, "update.apk")
                        val patched = BsPatch.patch(
                            oldApk.readBytes(), patchFile.readBytes()
                        )
                        out.writeBytes(patched)
                        out
                    } catch (e: Exception) {
                        null
                    }
                }
                if (result != null) {
                    apkFile = result
                    _state.value = UpdateState.ReadyToInstall
                    return
                }
                // Patch failed — fall through to full APK download.
            } catch (e: Exception) {
                // Fall through to full APK download.
            }
        }

        val apk = File(dir, "update.apk")
        try {
            withRetry {
                downloadTo(available.apkUrl, apk) { p, d, t ->
                    _state.value = UpdateState.Downloading(p, d, t)
                }
            }
            apkFile = apk
            _state.value = UpdateState.ReadyToInstall
        } catch (e: Exception) {
            apk.delete()
            _state.value = UpdateState.Error(
                "Download failed: ${e.message ?: e.javaClass.simpleName}"
            )
        }
    }

    /** Returns true if the install intent was launched. */
    fun install(context: Context): Boolean {
        val file = apkFile ?: return false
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
