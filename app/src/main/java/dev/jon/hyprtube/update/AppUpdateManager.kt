package dev.jon.hyprtube.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.FileProvider
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.extractor.SharedHttpClient
import dev.jon.hyprtube.storage.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

enum class UpdatePhase {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    READY,
    ERROR,
}

enum class InstallLaunchResult {
    LAUNCHED,
    NEEDS_INSTALL_PERMISSION,
    MISSING_APK,
    ERROR,
}

data class ReleaseInfo(
    val versionName: String,
    val versionCode: Int,
    val tagName: String,
    val apkName: String,
    val downloadUrl: String,
    val expectedSize: Long,
    val expectedSha256: String?,
    val releaseNotes: String,
    val htmlUrl: String,
)

data class UpdateState(
    val phase: UpdatePhase = UpdatePhase.IDLE,
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    val release: ReleaseInfo? = null,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val apkFilePath: String? = null,
    val bannerDismissedForTag: String? = null,
    val lastCheckedAtMs: Long = 0L,
    val errorMessage: String? = null,
) {
    val shouldShowBanner: Boolean
        get() = release != null &&
            bannerDismissedForTag != release.tagName &&
            (phase == UpdatePhase.DOWNLOADING || phase == UpdatePhase.READY)
}

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    val digest: String? = null,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

@Serializable
private data class UpdateManifestDto(
    val versionCode: Int = 0,
    val versionName: String = "",
    val tag: String = "",
    val apkName: String = "",
    val size: Long = 0L,
    val sha256: String = "",
)

/**
 * Automatic GitHub Releases updater for HyprTube Android:
 * - Polls `JonFloz/hyprtube-android` latest release using ETag (`If-None-Match`) so idle checks
 *   cost 0 GitHub API rate-limit quota.
 * - Automatically downloads the universal APK in background into `cacheDir/updates/`.
 * - Exposes reactive [state] for the global floating banner and Settings UI.
 * - Automatically deletes downloaded APKs after the update is installed (both via
 *   [UpdateCleanupReceiver] on `MY_PACKAGE_REPLACED` and on startup in [cleanupInstalledApks]).
 */
class AppUpdateManager(
    context: Context,
    private val settingsStore: SettingsStore,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val checkInFlight = AtomicBoolean(false)
    private var downloadJob: Job? = null

    @Volatile
    private var waitingForInstallPermission: Boolean = false

    @Volatile
    private var lastAutoCheckElapsedMs: Long = 0L

    init {
        scope.launch {
            cleanupInstalledApksAndRestorePending()
        }
    }

    /**
     * Called when the app enters foreground or during periodic foreground polling.
     * Respects [autoUpdateEnabled] and minimum cooldown between automatic checks.
     */
    fun checkIfAutoEnabled(force: Boolean = false) {
        scope.launch {
            val settings = runCatching { settingsStore.getSnapshot() }.getOrNull() ?: return@launch
            if (!settings.autoUpdateEnabled) return@launch
            val nowElapsed = SystemClock.elapsedRealtime()
            if (!force && lastAutoCheckElapsedMs > 0L && (nowElapsed - lastAutoCheckElapsedMs) < AUTO_CHECK_COOLDOWN_MS) {
                return@launch
            }
            lastAutoCheckElapsedMs = nowElapsed
            checkForUpdatesInternal(
                manual = false,
                wifiOnly = settings.autoUpdateWifiOnly,
            )
        }
    }

    /**
     * Explicit user-initiated check from Settings (always bypasses cooldown and ETag).
     */
    fun checkNowManual() {
        scope.launch {
            val settings = runCatching { settingsStore.getSnapshot() }.getOrNull()
            checkForUpdatesInternal(
                manual = true,
                wifiOnly = false.takeIf { settings == null } ?: false, // manual tap downloads even on mobile data
            )
        }
    }

    /**
     * Starts downloading a release that was previously detected as [UpdatePhase.AVAILABLE]
     * (e.g. deferred because of Wi-Fi only mode).
     */
    fun downloadPendingRelease() {
        val release = _state.value.release ?: return
        startDownload(release)
    }

    fun dismissBanner() {
        val tag = _state.value.release?.tagName ?: return
        _state.update { it.copy(bannerDismissedForTag = tag) }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val release = _state.value.release
        _state.update {
            it.copy(
                phase = if (release != null) UpdatePhase.AVAILABLE else UpdatePhase.IDLE,
                progress = 0f,
                downloadedBytes = 0L,
            )
        }
    }

    /**
     * Launches the Android package installer for the downloaded APK.
     * If `REQUEST_INSTALL_PACKAGES` hasn't been granted by the user yet (Android 8+),
     * opens the exact per-app system permission screen and remembers intent to resume on return.
     */
    fun installReadyApk(callerContext: Context): InstallLaunchResult {
        val path = _state.value.apkFilePath ?: prefs.getString(KEY_PENDING_APK_PATH, null)
        val apkFile = path?.let { File(it) }
        if (apkFile == null || !apkFile.exists() || apkFile.length() <= 0L) {
            _state.update { it.copy(phase = UpdatePhase.IDLE, apkFilePath = null) }
            return InstallLaunchResult.MISSING_APK
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            waitingForInstallPermission = true
            return runCatching {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${appContext.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                callerContext.startActivity(permIntent)
                InstallLaunchResult.NEEDS_INSTALL_PERMISSION
            }.getOrElse {
                waitingForInstallPermission = false
                InstallLaunchResult.ERROR
            }
        }

        waitingForInstallPermission = false
        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile,
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            callerContext.startActivity(installIntent)
            InstallLaunchResult.LAUNCHED
        }.getOrElse {
            _state.update { s -> s.copy(errorMessage = "No se pudo abrir el instalador: ${it.message}") }
            InstallLaunchResult.ERROR
        }
    }

    /**
     * Called from MainActivity.onResume(): if the user just returned from granting
     * "Install unknown apps" permission, resume the install prompt automatically.
     */
    fun onHostResumed(callerContext: Context) {
        if (waitingForInstallPermission) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                appContext.packageManager.canRequestPackageInstalls()
            ) {
                waitingForInstallPermission = false
                if (_state.value.phase == UpdatePhase.READY) {
                    installReadyApk(callerContext)
                }
            } else {
                waitingForInstallPermission = false
            }
        }
    }

    private suspend fun checkForUpdatesInternal(manual: Boolean, wifiOnly: Boolean) {
        if (!checkInFlight.compareAndSet(false, true)) return
        try {
            val currentPhase = _state.value.phase
            if (currentPhase == UpdatePhase.DOWNLOADING) return

            if (manual || currentPhase == UpdatePhase.IDLE || currentPhase == UpdatePhase.ERROR) {
                _state.update { it.copy(phase = UpdatePhase.CHECKING, errorMessage = null) }
            }

            val reqBuilder = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "HyprTube-Android/${BuildConfig.VERSION_NAME}")

            val savedEtag = if (!manual) prefs.getString(KEY_LAST_ETAG, null) else null
            if (!savedEtag.isNullOrBlank()) {
                reqBuilder.header("If-None-Match", savedEtag)
            }

            val response = withContext(Dispatchers.IO) {
                SharedHttpClient.client.newCall(reqBuilder.build()).execute()
            }

            response.use { resp ->
                val now = System.currentTimeMillis()
                when (resp.code) {
                    304 -> {
                        // Release unchanged since last check; keep READY if already cached, else UP_TO_DATE
                        _state.update { s ->
                            if (s.phase == UpdatePhase.READY || s.phase == UpdatePhase.AVAILABLE) {
                                s.copy(lastCheckedAtMs = now)
                            } else {
                                s.copy(phase = UpdatePhase.UP_TO_DATE, lastCheckedAtMs = now, errorMessage = null)
                            }
                        }
                        return
                    }
                    404 -> {
                        _state.update {
                            it.copy(
                                phase = UpdatePhase.UP_TO_DATE,
                                lastCheckedAtMs = now,
                                errorMessage = null,
                            )
                        }
                        return
                    }
                    403, 429 -> {
                        if (manual) {
                            _state.update {
                                it.copy(
                                    phase = UpdatePhase.ERROR,
                                    lastCheckedAtMs = now,
                                    errorMessage = "Límite temporal de GitHub API alcanzado. Intenta en unos minutos.",
                                )
                            }
                        }
                        return
                    }
                    !in 200..299 -> {
                        if (manual) {
                            _state.update {
                                it.copy(
                                    phase = UpdatePhase.ERROR,
                                    lastCheckedAtMs = now,
                                    errorMessage = "Error HTTP ${resp.code} al consultar GitHub",
                                )
                            }
                        }
                        return
                    }
                }

                val newEtag = resp.header("ETag")
                if (!newEtag.isNullOrBlank()) {
                    prefs.edit().putString(KEY_LAST_ETAG, newEtag).apply()
                }

                val rawBody = resp.body?.string().orEmpty()
                val dto = json.decodeFromString<GitHubReleaseDto>(rawBody)
                if (dto.draft) {
                    _state.update { it.copy(phase = UpdatePhase.UP_TO_DATE, lastCheckedAtMs = now) }
                    return
                }

                val releaseInfo = resolveReleaseInfo(dto)
                if (releaseInfo == null) {
                    _state.update {
                        it.copy(
                            phase = if (manual) UpdatePhase.ERROR else UpdatePhase.UP_TO_DATE,
                            lastCheckedAtMs = now,
                            errorMessage = if (manual) "El último release no contiene una APK universal" else null,
                        )
                    }
                    return
                }

                val newer = isRemoteNewer(
                    remoteVersionCode = releaseInfo.versionCode,
                    remoteVersionName = releaseInfo.versionName,
                    localVersionCode = BuildConfig.VERSION_CODE,
                    localVersionName = BuildConfig.VERSION_NAME,
                )

                if (!newer) {
                    // Already up to date -> clean any leftover cached APKs
                    cleanupAllUpdateFiles(appContext)
                    _state.update {
                        it.copy(
                            phase = UpdatePhase.UP_TO_DATE,
                            release = null,
                            apkFilePath = null,
                            progress = 0f,
                            lastCheckedAtMs = now,
                            errorMessage = null,
                        )
                    }
                    return
                }

                // Check if this exact APK is already downloaded and verified on disk
                val cachedApk = File(getUpdatesDir(appContext), sanitizeApkFileName(releaseInfo.apkName))
                if (cachedApk.exists() && isValidDownloadedApk(cachedApk, releaseInfo)) {
                    persistPendingMeta(cachedApk, releaseInfo)
                    _state.update {
                        it.copy(
                            phase = UpdatePhase.READY,
                            release = releaseInfo,
                            apkFilePath = cachedApk.absolutePath,
                            progress = 1f,
                            downloadedBytes = cachedApk.length(),
                            totalBytes = cachedApk.length(),
                            bannerDismissedForTag = if (manual) null else it.bannerDismissedForTag,
                            lastCheckedAtMs = now,
                            errorMessage = null,
                        )
                    }
                    return
                }

                _state.update {
                    it.copy(
                        phase = UpdatePhase.AVAILABLE,
                        release = releaseInfo,
                        bannerDismissedForTag = if (manual) null else it.bannerDismissedForTag,
                        lastCheckedAtMs = now,
                        errorMessage = null,
                    )
                }

                // Auto-download unless restricted to Wi-Fi while currently on mobile data
                if (!wifiOnly || isOnUnmeteredWifi()) {
                    startDownload(releaseInfo)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (manual) {
                _state.update {
                    it.copy(
                        phase = UpdatePhase.ERROR,
                        lastCheckedAtMs = System.currentTimeMillis(),
                        errorMessage = "Sin conexión o error al comprobar: ${t.message ?: "desconocido"}",
                    )
                }
            } else if (_state.value.phase == UpdatePhase.CHECKING) {
                _state.update { it.copy(phase = UpdatePhase.IDLE) }
            }
        } finally {
            checkInFlight.set(false)
        }
    }

    private suspend fun resolveReleaseInfo(dto: GitHubReleaseDto): ReleaseInfo? {
        val apkAssets = dto.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        val universalAsset = apkAssets.firstOrNull { it.name.contains("universal", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
            ?: return null

        val manifestAsset = dto.assets.firstOrNull { it.name.equals("update.json", ignoreCase = true) }
        val manifest = if (manifestAsset != null && manifestAsset.browserDownloadUrl.isNotBlank()) {
            runCatching {
                val req = Request.Builder()
                    .url(manifestAsset.browserDownloadUrl)
                    .header("User-Agent", "HyprTube-Android/${BuildConfig.VERSION_NAME}")
                    .build()
                SharedHttpClient.client.newCall(req).execute().use { r ->
                    if (r.isSuccessful) {
                        json.decodeFromString<UpdateManifestDto>(r.body?.string().orEmpty())
                    } else null
                }
            }.getOrNull()
        } else null

        val cleanTag = (manifest?.tag?.takeIf { it.isNotBlank() } ?: dto.tagName).trim()
        val versionName = (manifest?.versionName?.takeIf { it.isNotBlank() }
            ?: cleanTag.removePrefix("v").removePrefix("V")).trim()
        val versionCode = manifest?.versionCode ?: 0
        val sha256 = manifest?.sha256?.takeIf { it.isNotBlank() }
            ?: universalAsset.digest?.removePrefix("sha256:")?.takeIf { it.isNotBlank() }

        return ReleaseInfo(
            versionName = versionName,
            versionCode = versionCode,
            tagName = cleanTag.ifBlank { "v$versionName" },
            apkName = universalAsset.name,
            downloadUrl = universalAsset.browserDownloadUrl,
            expectedSize = universalAsset.size.takeIf { it > 0L } ?: (manifest?.size ?: 0L),
            expectedSha256 = sha256,
            releaseNotes = dto.body.trim(),
            htmlUrl = dto.htmlUrl,
        )
    }

    private fun startDownload(release: ReleaseInfo) {
        downloadJob?.cancel()
        downloadJob = scope.launch {
            val updatesDir = getUpdatesDir(appContext).apply { mkdirs() }
            val targetFile = File(updatesDir, sanitizeApkFileName(release.apkName))
            val partFile = File(updatesDir, "${targetFile.name}.part")

            _state.update {
                it.copy(
                    phase = UpdatePhase.DOWNLOADING,
                    release = release,
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = release.expectedSize,
                    errorMessage = null,
                )
            }

            try {
                // Clean any older APKs from previous versions before downloading the new one
                updatesDir.listFiles()?.forEach { f ->
                    if (f.name != targetFile.name && f.name != partFile.name) {
                        f.delete()
                    }
                }
                if (partFile.exists()) partFile.delete()

                val req = Request.Builder()
                    .url(release.downloadUrl)
                    .header("User-Agent", "HyprTube-Android/${BuildConfig.VERSION_NAME}")
                    .build()

                SharedHttpClient.downloadClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("HTTP ${resp.code} al descargar APK")
                    }
                    val body = resp.body ?: error("Respuesta vacía al descargar APK")
                    val total = body.contentLength().takeIf { it > 0L } ?: release.expectedSize
                    val digest = MessageDigest.getInstance("SHA-256")
                    var downloaded = 0L
                    var lastEmitMs = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                downloaded += read
                                val now = SystemClock.elapsedRealtime()
                                if (now - lastEmitMs >= 120L || (total > 0L && downloaded >= total)) {
                                    lastEmitMs = now
                                    val pct = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                    _state.update { s ->
                                        s.copy(
                                            phase = UpdatePhase.DOWNLOADING,
                                            progress = pct,
                                            downloadedBytes = downloaded,
                                            totalBytes = total,
                                        )
                                    }
                                }
                            }
                            output.fd.sync()
                        }
                    }

                    if (!isActive) {
                        partFile.delete()
                        return@launch
                    }

                    if (release.expectedSize > 0L && partFile.length() != release.expectedSize) {
                        partFile.delete()
                        error("Tamaño de APK incompleto (${partFile.length()} / ${release.expectedSize})")
                    }

                    val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                    val expectedSha = release.expectedSha256?.trim()?.lowercase()
                    if (!expectedSha.isNullOrBlank() && actualSha != expectedSha) {
                        partFile.delete()
                        error("Verificación SHA-256 fallida; descarga descartada")
                    }

                    if (!isValidApkArchive(partFile)) {
                        partFile.delete()
                        error("La APK descargada está dañada o no corresponde a HyprTube")
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }

                    persistPendingMeta(targetFile, release)
                    _state.update {
                        it.copy(
                            phase = UpdatePhase.READY,
                            release = release,
                            apkFilePath = targetFile.absolutePath,
                            progress = 1f,
                            downloadedBytes = targetFile.length(),
                            totalBytes = targetFile.length(),
                            errorMessage = null,
                        )
                    }
                }
            } catch (ce: CancellationException) {
                partFile.delete()
                throw ce
            } catch (t: Throwable) {
                partFile.delete()
                _state.update {
                    it.copy(
                        phase = UpdatePhase.ERROR,
                        progress = 0f,
                        errorMessage = t.message ?: "Error al descargar la actualización",
                    )
                }
            }
        }
    }

    /**
     * Runs on startup:
     * 1. Deletes any `.part` temp files and any cached APKs whose version is <= the installed version
     *    (guarantees automatic cleanup after installing an update even if MY_PACKAGE_REPLACED didn't fire).
     * 2. If a newer verified APK is still cached (user didn't install it yet), restores [UpdatePhase.READY]
     *    so the update banner shows immediately without re-downloading.
     */
    private fun cleanupInstalledApksAndRestorePending() {
        val updatesDir = getUpdatesDir(appContext)
        if (!updatesDir.exists()) return

        // Always remove incomplete .part files on cold start
        updatesDir.listFiles { f -> f.name.endsWith(".part") }?.forEach { it.delete() }

        val pendingPath = prefs.getString(KEY_PENDING_APK_PATH, null)
        val pendingVersionCode = prefs.getInt(KEY_PENDING_VERSION_CODE, 0)
        val pendingVersionName = prefs.getString(KEY_PENDING_VERSION_NAME, "").orEmpty()
        val pendingTag = prefs.getString(KEY_PENDING_TAG, "").orEmpty()
        val pendingUrl = prefs.getString(KEY_PENDING_URL, "").orEmpty()

        val pendingFile = pendingPath?.let { File(it) }
        val stillNewer = pendingFile != null &&
            pendingFile.exists() &&
            isRemoteNewer(
                remoteVersionCode = pendingVersionCode,
                remoteVersionName = pendingVersionName,
                localVersionCode = BuildConfig.VERSION_CODE,
                localVersionName = BuildConfig.VERSION_NAME,
            ) &&
            isValidApkArchive(pendingFile)

        if (stillNewer && pendingFile != null) {
            // Delete any other stray files, keep the valid newer APK
            updatesDir.listFiles()?.forEach { f ->
                if (f.absolutePath != pendingFile.absolutePath) f.delete()
            }
            val restoredRelease = ReleaseInfo(
                versionName = pendingVersionName.ifBlank { pendingTag.removePrefix("v") },
                versionCode = pendingVersionCode,
                tagName = pendingTag.ifBlank { "v$pendingVersionName" },
                apkName = pendingFile.name,
                downloadUrl = pendingUrl,
                expectedSize = pendingFile.length(),
                expectedSha256 = null,
                releaseNotes = "",
                htmlUrl = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases",
            )
            _state.update {
                it.copy(
                    phase = UpdatePhase.READY,
                    release = restoredRelease,
                    apkFilePath = pendingFile.absolutePath,
                    progress = 1f,
                    downloadedBytes = pendingFile.length(),
                    totalBytes = pendingFile.length(),
                )
            }
        } else {
            // Installed version is now >= downloaded APK (or APK invalid): wipe everything!
            cleanupAllUpdateFiles(appContext)
        }
    }

    private fun isValidDownloadedApk(file: File, release: ReleaseInfo): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        if (release.expectedSize > 0L && file.length() != release.expectedSize) return false
        val expectedSha = release.expectedSha256?.trim()?.lowercase()
        if (!expectedSha.isNullOrBlank()) {
            val actualSha = computeSha256(file) ?: return false
            if (actualSha != expectedSha) return false
        }
        return isValidApkArchive(file)
    }

    private fun isValidApkArchive(file: File): Boolean {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            }
            info != null && info.packageName == appContext.packageName
        }.getOrDefault(false)
    }

    private fun computeSha256(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n == -1) break
                digest.update(buf, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun persistPendingMeta(file: File, release: ReleaseInfo) {
        prefs.edit()
            .putString(KEY_PENDING_APK_PATH, file.absolutePath)
            .putInt(KEY_PENDING_VERSION_CODE, release.versionCode)
            .putString(KEY_PENDING_VERSION_NAME, release.versionName)
            .putString(KEY_PENDING_TAG, release.tagName)
            .putString(KEY_PENDING_URL, release.downloadUrl)
            .apply()
    }

    private fun isOnUnmeteredWifi(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun sanitizeApkFileName(raw: String): String {
        val clean = raw.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (clean.endsWith(".apk", ignoreCase = true)) clean else "$clean.apk"
    }

    companion object {
        const val GITHUB_OWNER = "JonFloz"
        const val GITHUB_REPO = "hyprtube-android"
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
        const val POLL_INTERVAL_MS = 5L * 60L * 1000L // 5 min while app is open (0 quota cost on ETag 304)
        private const val AUTO_CHECK_COOLDOWN_MS = 60L * 1000L // 1 min cooldown on rapid activity bounces

        private const val PREFS_NAME = "hyprtube_updater"
        private const val KEY_LAST_ETAG = "last_etag"
        private const val KEY_PENDING_APK_PATH = "pending_apk_path"
        private const val KEY_PENDING_VERSION_CODE = "pending_version_code"
        private const val KEY_PENDING_VERSION_NAME = "pending_version_name"
        private const val KEY_PENDING_TAG = "pending_tag"
        private const val KEY_PENDING_URL = "pending_url"

        fun getUpdatesDir(context: Context): File = File(context.cacheDir, "updates")

        /**
         * Deletes all downloaded update APKs and clears persisted pending update metadata.
         * Safe to call from both [UpdateCleanupReceiver] (`MY_PACKAGE_REPLACED`) and app startup.
         */
        fun cleanupAllUpdateFiles(context: Context) {
            runCatching {
                val dir = getUpdatesDir(context.applicationContext)
                if (dir.exists()) {
                    dir.listFiles()?.forEach { it.deleteRecursively() }
                }
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .remove(KEY_PENDING_APK_PATH)
                    .remove(KEY_PENDING_VERSION_CODE)
                    .remove(KEY_PENDING_VERSION_NAME)
                    .remove(KEY_PENDING_TAG)
                    .remove(KEY_PENDING_URL)
                    .apply()
            }
        }

        fun isRemoteNewer(
            remoteVersionCode: Int,
            remoteVersionName: String,
            localVersionCode: Int,
            localVersionName: String,
        ): Boolean {
            if (remoteVersionCode > 0) {
                if (remoteVersionCode > localVersionCode) return true
                if (remoteVersionCode < localVersionCode) return false
            }
            return compareSemver(remoteVersionName, localVersionName) > 0
        }

        fun compareSemver(remote: String, local: String): Int {
            val rParts = parseSemverParts(remote)
            val lParts = parseSemverParts(local)
            val maxLen = maxOf(rParts.size, lParts.size, 3)
            for (i in 0 until maxLen) {
                val r = rParts.getOrElse(i) { 0 }
                val l = lParts.getOrElse(i) { 0 }
                if (r != l) return r.compareTo(l)
            }
            return 0
        }

        private fun parseSemverParts(raw: String): List<Int> {
            val match = Regex("""(\d+(?:\.\d+)*)""").find(raw) ?: return listOf(0, 0, 0)
            return match.groupValues[1].split('.').map { it.toIntOrNull() ?: 0 }
        }
    }
}
