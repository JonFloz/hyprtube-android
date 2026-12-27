package dev.jon.hyprtube

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.jon.hyprtube.local.LocalMediaScanner
import dev.jon.hyprtube.model.AppThemeMode
import dev.jon.hyprtube.player.PlaybackBridge
import dev.jon.hyprtube.player.PlaybackService
import dev.jon.hyprtube.ui.HyprTubeRoot
import dev.jon.hyprtube.ui.theme.HyprTheme
import dev.jon.hyprtube.update.AppUpdateManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var container: AppContainer

    private var isInPipModeState by mutableStateOf(false)
    private var isFullscreenState by mutableStateOf(false)
    private var externalUrlTrigger by mutableStateOf<String?>(null)
    private var openPlayerTrigger by mutableIntStateOf(0)

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        container.localMediaRepo.refreshPermissionState()
        if (LocalMediaScanner.hasAudioPermission(this) || LocalMediaScanner.hasVideoPermission(this)) {
            container.localMediaRepo.scanNow(triggerSystemRescan = false)
        }
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            runCatching {
                val payload = container.libraryRepo.exportBackupJson()
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(this@MainActivity, "Backup exportado correctamente", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this@MainActivity, "Error al exportar: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            runCatching {
                val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: error("Archivo vacío")
                container.libraryRepo.importBackupJson(raw)
            }.onSuccess { count ->
                Toast.makeText(this@MainActivity, "Backup importado ($count elementos)", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this@MainActivity, "Error al importar: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = (application as HyprTubeApp).container
        container.playerController.ensureServiceConnected()

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        requestNotificationPermissionIfNeeded()
        handleIncomingIntent(intent)

        // Check GitHub Releases automatically on launch & periodically while app stays open in foreground
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.updateManager.checkIfAutoEnabled(force = false)
                while (true) {
                    delay(AppUpdateManager.POLL_INTERVAL_MS)
                    container.updateManager.checkIfAutoEnabled(force = true)
                }
            }
        }

        // Keep API 31+ auto-PiP state synced ONLY when PiP eligibility, aspect ratio, or setting changes
        // (avoids hammering ActivityTaskManager Binder IPC every 500ms position tick)
        lifecycleScope.launch {
            combine(
                container.playerController.state
                    .map { st ->
                        Triple(
                            st.isPlaying && !st.effectiveAudioOnly && st.hasActiveMedia,
                            (st.videoAspectRatio * 100f).toInt(),
                            st.videoAspectRatio,
                        )
                    }
                    .distinctUntilChangedBy { it.first to it.second },
                container.settingsStore.settingsFlow
                    .map { it.pipAutoEnter }
                    .distinctUntilChanged(),
            ) { (canAutoPip, _, ratio), pipAutoEnter ->
                (canAutoPip && pipAutoEnter) to ratio
            }
                .distinctUntilChanged()
                .collect { (allowAutoPip, aspectRatio) ->
                    updateAutoPipParams(
                        allowAutoPip = allowAutoPip,
                        aspectRatio = aspectRatio,
                    )
                }
        }

        setContent {
            val initialTheme = remember { container.settingsStore.getInitialThemeModeSync() }
            val themeMode by remember(container) {
                container.settingsStore.settingsFlow
                    .map { it.themeMode }
                    .distinctUntilChanged()
            }.collectAsState(initial = initialTheme)

            HyprTheme(themeMode = themeMode) {
                HyprTubeRoot(
                    container = container,
                    isInPipMode = isInPipModeState,
                    isFullscreen = isFullscreenState,
                    externalUrlTrigger = externalUrlTrigger,
                    openPlayerTrigger = openPlayerTrigger,
                    onExternalUrlConsumed = { externalUrlTrigger = null },
                    onToggleFullscreen = { toggleFullscreen(!isFullscreenState) },
                    onEnterPip = { enterPipIfPossible() },
                    onOpenBatterySettings = { openBatteryOptimizationSettings() },
                    onExportBackup = { exportBackupLauncher.launch("hyprtube-backup.json") },
                    onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "text/plain")) },
                    onRequestStoragePermissionIfNeeded = { requestLegacyStoragePermissionIfNeeded() },
                    onRequestMediaPermissions = { requestOfflineMediaPermissions() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Re-sync live ExoPlayer playback state cleanly without interrupting active audio/video
        container.playerController.ensureServiceConnected()
        container.playerController.syncFromLivePlayer()
        container.localMediaRepo.refreshPermissionState()
        container.updateManager.onHostResumed(this)
    }

    override fun onPause() {
        container.playerController.persistCheckpointNow()
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val fromHistory = (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0

        if (intent.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false)) {
            intent.removeExtra(PlaybackService.EXTRA_OPEN_PLAYER)
            container.playerController.ensureServiceConnected()
            container.playerController.syncFromLivePlayer()
            openPlayerTrigger++
            return
        }

        if (fromHistory) return

        when (intent.action) {
            Intent.ACTION_SEND -> {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
                intent.action = null
                intent.removeExtra(Intent.EXTRA_TEXT)
                if (!shared.isNullOrBlank()) externalUrlTrigger = shared
            }
            Intent.ACTION_VIEW -> {
                val uriStr = intent.dataString
                intent.action = null
                intent.data = null
                if (!uriStr.isNullOrBlank()) externalUrlTrigger = uriStr
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val st = container.playerController.state.value
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S) {
            if (st.isPlaying && !st.effectiveAudioOnly && st.hasActiveMedia) {
                lifecycleScope.launch {
                    if (container.settingsStore.getSnapshot().pipAutoEnter) {
                        enterPipIfPossible()
                    }
                }
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
        if (isInPictureInPictureMode && isFullscreenState) {
            toggleFullscreen(false)
        }
    }

    private fun enterPipIfPossible() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(this, "PiP requiere Android 8.0 o superior", Toast.LENGTH_SHORT).show()
            return
        }
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            Toast.makeText(this, "PiP no soportado en este dispositivo", Toast.LENGTH_SHORT).show()
            return
        }
        val ratio = container.playerController.state.value.videoAspectRatio.coerceIn(0.45f, 2.35f)
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }

    private fun updateAutoPipParams(allowAutoPip: Boolean, aspectRatio: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val clamped = aspectRatio.coerceIn(0.45f, 2.35f)
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational((clamped * 1000).toInt(), 1000))
            .setAutoEnterEnabled(allowAutoPip)
            .build()
        runCatching { setPictureInPictureParams(params) }
    }

    private fun toggleFullscreen(enable: Boolean) {
        isFullscreenState = enable
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (enable) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (PlaybackBridge.ignoreBluetoothButtons && PlaybackBridge.isBlockedHeadsetKeyCode(event.keyCode)) {
            // Silently ignore Bluetooth/headset media button events while app is in foreground
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    // Hardware keyboard shortcuts for Samsung DeX, tablets, and external keyboards
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val st = container.playerController.state.value
        if (st.hasActiveMedia) {
            when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_K -> {
                    container.playerController.togglePlayPause()
                    return true
                }
                KeyEvent.KEYCODE_J -> {
                    container.playerController.seekBy(-10_000L)
                    return true
                }
                KeyEvent.KEYCODE_L -> {
                    container.playerController.seekBy(10_000L)
                    return true
                }
                KeyEvent.KEYCODE_F -> {
                    if (!st.effectiveAudioOnly) toggleFullscreen(!isFullscreenState)
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionsLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        }
    }

    private fun requestLegacyStoragePermissionIfNeeded() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionsLauncher.launch(
                    arrayOf(
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                    )
                )
            }
        }
    }

    private fun requestOfflineMediaPermissions() {
        val required = LocalMediaScanner.requiredMediaPermissions()
        val missing = required.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            container.localMediaRepo.refreshPermissionState()
            container.localMediaRepo.scanNow(triggerSystemRescan = true)
            return
        }
        val askedBefore = getPreferences(MODE_PRIVATE).getBoolean("asked_media_perms", false)
        val shouldShowRationale = missing.any { ActivityCompat.shouldShowRequestPermissionRationale(this, it) }
        if (askedBefore && !shouldShowRationale) {
            // User previously chose "Don't ask again" — guide cleanly to App Settings
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", packageName, null)
                    }
                )
                Toast.makeText(this, "Activa permisos de Música y audio / Videos", Toast.LENGTH_LONG).show()
            }.onFailure {
                requestPermissionsLauncher.launch(missing.toTypedArray())
            }
        } else {
            getPreferences(MODE_PRIVATE).edit().putBoolean("asked_media_perms", true).apply()
            requestPermissionsLauncher.launch(missing.toTypedArray())
        }
    }

    private fun openBatteryOptimizationSettings() {
        runCatching {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            } else {
                Intent(Settings.ACTION_SETTINGS)
            }
            startActivity(intent)
        }.onFailure {
            Toast.makeText(this, "Abre Ajustes → Batería → HyprTube → Sin restricciones", Toast.LENGTH_LONG).show()
        }
    }
}
