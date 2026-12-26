package com.collegemanager.app.updater

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.collegemanager.app.BuildConfig
import com.collegemanager.app.R
import com.collegemanager.app.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

/** GitHub Releases full-APK updater with history, telemetry, verification & auto-check. */
object AppUpdater {

    const val GITHUB_RELEASES_API =
        "https://api.github.com/repos/aman-dev103/College-Tracker/releases/latest"
    const val GITHUB_RELEASES_LIST =
        "https://api.github.com/repos/aman-dev103/College-Tracker/releases?per_page=10"

    private const val UPDATE_CHANNEL_ID = "app_updates"
    private const val UPDATE_NOTIFICATION_ID = 9100
    private const val AUTO_CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000
    private const val SPEED_WINDOW_MS = 500L

    /** One entry from the GitHub releases list. */
    data class ReleaseInfo(
        val tag: String,
        val version: String,
        val notes: String,
        val publishedAt: Long,
        val apkUrl: String,
        val sizeBytes: Long
    )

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
        data class Downloading(
            val progress: Float,
            val downloadedBytes: Long,
            val totalBytes: Long,
            val speedBytesPerSec: Long = 0L
        ) : UpdateState
        data object Verifying : UpdateState
        data object ReadyToInstall : UpdateState
        data class Error(val message: String) : UpdateState
    }

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    /** Cached release history for the Software Update screen (newest first). */
    private val _releaseHistory = MutableStateFlow<List<ReleaseInfo>>(emptyList())
    val releaseHistory: StateFlow<List<ReleaseInfo>> = _releaseHistory

    /** Version tag (no "v") found by the last auto-check that isn't skipped. */
    private val _pendingUpdateVersion = MutableStateFlow<String?>(null)
    val pendingUpdateVersion: StateFlow<String?> = _pendingUpdateVersion

    /** One-shot prompt request — non-null tag means "show the update sheet". */
    private val _promptRequest = MutableStateFlow<String?>(null)
    val promptRequest: StateFlow<String?> = _promptRequest

    /** App-scoped so downloads survive leaving the update screen. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var downloadJob: Job? = null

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

    private fun openConnection(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "CollegeTracker-Android")
            setRequestProperty("Connection", "close")
        }

    private fun fetchJson(url: String): JSONObject? {
        val conn = openConnection(url)
        return try {
            if (conn.responseCode == 404) {
                conn.disconnect()
                return null
            }
            if (conn.responseCode != 200) {
                val code = conn.responseCode
                conn.disconnect()
                return JSONObject("{\"__error\":\"HTTP $code\"}")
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

    private fun fetchJsonArray(url: String): JSONArray? {
        val conn = openConnection(url)
        return try {
            if (conn.responseCode != 200) {
                conn.disconnect()
                return null
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            JSONArray(text)
        } catch (e: Exception) {
            conn.disconnect()
            null
        }
    }

    /** One automatic retry after 500ms for transient IOException failures. */
    private suspend fun <T> withRetry(block: suspend () -> T): T = try {
        block()
    } catch (e: java.io.IOException) {
        delay(500)
        block()
    }

    private fun apkAsset(release: JSONObject): Asset? {
        val assets = release.optJSONArray("assets") ?: return null
        val found = (0 until assets.length()).map {
            val o = assets.getJSONObject(it)
            Asset(
                o.optString("name"),
                o.optString("browser_download_url"),
                o.optLong("size", 0)
            )
        }
        return found.firstOrNull {
            it.name.equals("app-release.apk", ignoreCase = true)
        } ?: found.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
    }

    private fun parsePublishedAt(iso: String): Long = try {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).parse(iso)?.time ?: 0L
    } catch (e: Exception) { 0L }

    suspend fun checkForUpdates() {
        _state.value = UpdateState.Checking
        AppSettings.markUpdateChecked()
        _state.value = withContext(Dispatchers.IO) {
            try {
                val release = withRetry { fetchJson(GITHUB_RELEASES_API) }
                    ?: return@withContext UpdateState.UpToDate
                if (release.has("__error")) {
                    return@withContext UpdateState.Error(release.getString("__error"))
                }
                val tag = release.optString("tag_name", "")
                if (!isNewer(tag)) return@withContext UpdateState.UpToDate

                val apk = apkAsset(release)
                    ?: return@withContext UpdateState.Error("No APK asset in latest release")

                UpdateState.Available(
                    version = tag.trimStart('v', 'V'),
                    notes = release.optString("body", "").take(2000),
                    apkUrl = apk.url,
                    sizeBytes = apk.size
                )
            } catch (e: Exception) {
                UpdateState.Error(e.message ?: "Update check failed")
            }
        }
    }

    /** Fetches the last ~10 GitHub releases for the history timeline. */
    suspend fun fetchReleases(): List<ReleaseInfo> = withContext(Dispatchers.IO) {
        try {
            val arr = withRetry { fetchJsonArray(GITHUB_RELEASES_LIST) } ?: return@withContext emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val tag = o.optString("tag_name", "")
                if (tag.isBlank()) return@mapNotNull null
                val apk = apkAsset(o)
                ReleaseInfo(
                    tag = tag,
                    version = tag.trimStart('v', 'V'),
                    notes = o.optString("body", "").take(4000),
                    publishedAt = parsePublishedAt(o.optString("published_at", "")),
                    apkUrl = apk?.url ?: "",
                    sizeBytes = apk?.size ?: 0L
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Refreshes the cached release history (call from the update screen). */
    fun loadReleaseHistory() {
        appScope.launch {
            val list = fetchReleases()
            if (list.isNotEmpty()) _releaseHistory.value = list
        }
    }

    // ---------- Auto-check on launch (throttled to once per 6h) ----------

    /** True when the active network is unmetered (Wi-Fi/Ethernet). */
    fun isUnmetered(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val net = cm.activeNetwork ?: return true
        val caps = cm.getNetworkCapabilities(net) ?: return true
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /**
     * Throttled auto-check run at app start. When it finds a newer, non-skipped
     * version it raises the badge + one-shot prompt for the nav layer.
     */
    private val autoCheckLock = Any()

    suspend fun maybeAutoCheck(context: Context) {
        // Claim the throttle slot up-front so concurrent callers (Application +
        // Activity) can't double-fetch.
        synchronized(autoCheckLock) {
            if (!AppSettings.updateAutoCheck.value) return
            val last = AppSettings.updateLastCheck.value
            if (System.currentTimeMillis() - last < AUTO_CHECK_INTERVAL_MS) return
            AppSettings.markUpdateChecked()
        }
        checkForUpdates()
        val s = _state.value
        if (s is UpdateState.Available &&
            s.version != AppSettings.updateSkippedVersion.value.trimStart('v', 'V')
        ) {
            _pendingUpdateVersion.value = s.version
            _promptRequest.value = "v${s.version}"
        }
    }

    fun dismissPrompt() { _promptRequest.value = null }

    fun clearPendingUpdate() { _pendingUpdateVersion.value = null }

    // ---------- Download with telemetry, speed & cancel ----------

    private var apkFile: File? = null
    private var appContext: Context? = null
    private var expectedSizeBytes = 0L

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

    /** Launches the download on the app scope — survives leaving the screen. */
    fun startDownload(context: Context, available: UpdateState.Available) {
        appContext = context.applicationContext
        expectedSizeBytes = available.sizeBytes
        downloadJob?.cancel()
        downloadJob = appScope.launch { downloadInternal(available) }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        appContext?.let { cancelProgressNotification(it) }
        _state.value = UpdateState.Idle
    }

    private suspend fun downloadInternal(available: UpdateState.Available) {
        val context = appContext ?: return
        ensureUpdateChannel(context)
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clear stale/partial downloads from previous attempts.
        File(dir, "update.apk").delete()
        File(dir, "update.bsdiff").delete()

        val apk = File(dir, "update.apk")
        // Speed window: bytes & nanos at the start of the current ~500ms slice.
        var winBytes = 0L
        var winNanos = System.nanoTime()
        var speed = 0L
        var lastNotifAt = 0L
        var lastNotifPct = -1
        try {
            withRetry {
                downloadTo(available.apkUrl, apk) { p, d, t ->
                    val now = System.nanoTime()
                    val elapsedMs = (now - winNanos) / 1_000_000
                    if (elapsedMs >= SPEED_WINDOW_MS) {
                        speed = ((d - winBytes) * 1000L / elapsedMs.coerceAtLeast(1))
                        winBytes = d
                        winNanos = now
                    }
                    val pct = (p * 100).toInt()
                    _state.value = UpdateState.Downloading(p, d, t, speed)
                    val nowMs = System.currentTimeMillis()
                    if (pct != lastNotifPct || nowMs - lastNotifAt > 400) {
                        lastNotifPct = pct
                        lastNotifAt = nowMs
                        postProgressNotification(context, pct, d, t)
                    }
                }
            }
            apkFile = apk
            _state.value = UpdateState.ReadyToInstall
            notifyReady(context)
        } catch (e: CancellationException) {
            apk.delete()
            apkFile = null
            cancelProgressNotification(context)
            _state.value = UpdateState.Idle
            throw e
        } catch (e: Exception) {
            apk.delete()
            apkFile = null
            cancelProgressNotification(context)
            _state.value = UpdateState.Error(
                "Download failed: ${e.message ?: e.javaClass.simpleName}"
            )
        }
    }

    // ---------- APK verification ----------

    private fun verifyApk(context: Context, file: File, expectedSize: Long): Boolean {
        if (!file.exists() || file.length() < 1024) return false
        if (expectedSize > 1 && file.length() != expectedSize) return false
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                file.absolutePath, PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(file.absolutePath, 0)
        }
        return info?.packageName == context.packageName
    }

    /**
     * Verifies then launches the package installer. Returns true if the install
     * intent was handed to Android.
     */
    suspend fun install(context: Context): Boolean {
        val file = apkFile
        if (file == null || !file.exists()) {
            _state.value = UpdateState.Error("Download not found — please download again.")
            return false
        }
        _state.value = UpdateState.Verifying
        val ok = withContext(Dispatchers.IO) {
            verifyApk(context.applicationContext, file, expectedSizeBytes)
        }
        if (!ok) {
            file.delete()
            apkFile = null
            _state.value = UpdateState.Error(
                "Package verification failed — the download may be corrupt. Please try again."
            )
            return false
        }
        val launched = launchInstaller(context.applicationContext, file)
        _state.value = if (launched) UpdateState.ReadyToInstall
        else UpdateState.Error("No package installer found on this device.")
        return launched
    }

    private fun launchInstaller(context: Context, file: File): Boolean {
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

    // ---------- Startup cleanup ----------

    /** Deletes leftover update APKs — call once per process on Dispatchers.IO. */
    fun cleanupOldApks(context: Context) {
        val dir = File(context.cacheDir, "updates")
        dir.listFiles()?.forEach { f ->
            if (f.isFile && (f.extension.equals("apk", true) ||
                        f.extension.equals("bsdiff", true))) {
                f.delete()
            }
        }
        apkFile = null
    }

    // ---------- Progress notification ----------

    private fun ensureUpdateChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            nm.createNotificationChannel(
                NotificationChannel(
                    UPDATE_CHANNEL_ID,
                    "App updates",
                    NotificationManager.IMPORTANCE_LOW
                ).apply { description = "Download progress for app updates" }
            )
        } catch (e: Exception) { /* channel creation must never crash */ }
    }

    private fun openAppIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent(),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun postProgressNotification(
        context: Context, percent: Int, downloaded: Long, total: Long
    ) {
        if (!com.collegemanager.app.notifications.Notifications.canPost(context)) return
        ensureUpdateChannel(context)
        val pct = percent.coerceIn(0, 100)
        val text = if (total > 1) {
            "${formatMb(downloaded)} / ${formatMb(total)}"
        } else formatMb(downloaded)
        val n = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle("Downloading update")
            .setContentText("$pct% • $text")
            .setProgress(100, pct, total <= 1)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent(context))
            .build()
        com.collegemanager.app.notifications.Notifications.notify(
            context, UPDATE_NOTIFICATION_ID, n
        )
    }

    private fun notifyReady(context: Context) {
        if (!com.collegemanager.app.notifications.Notifications.canPost(context)) return
        ensureUpdateChannel(context)
        val n = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle("Update ready")
            .setContentText("College Tracker update downloaded — tap to install")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        com.collegemanager.app.notifications.Notifications.notify(
            context, UPDATE_NOTIFICATION_ID, n
        )
    }

    private fun cancelProgressNotification(context: Context) {
        try {
            context.getSystemService(NotificationManager::class.java)
                ?.cancel(UPDATE_NOTIFICATION_ID)
        } catch (e: Exception) { }
    }

    private fun formatMb(bytes: Long): String = when {
        bytes <= 0 -> "0 KB"
        bytes < 1024 * 1024 -> "${(bytes / 1024).coerceAtLeast(1)} KB"
        else -> "%.1f MB".format(bytes / (1024f * 1024f))
    }

    fun reset() { _state.value = UpdateState.Idle }
}
