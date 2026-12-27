package dev.jon.hyprtube.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.jon.hyprtube.model.AppSettings
import dev.jon.hyprtube.model.AppThemeMode
import dev.jon.hyprtube.model.EqualizerConfig
import dev.jon.hyprtube.model.LocalSortDirection
import dev.jon.hyprtube.model.LocalSortField
import dev.jon.hyprtube.model.LoopMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.hyprTubeDataStore: DataStore<Preferences> by preferencesDataStore(name = "hyprtube_settings")

class SettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val dataStore = appContext.hyprTubeDataStore
    private val bootPrefs = appContext.getSharedPreferences("hyprtube_fast_boot", Context.MODE_PRIVATE)

    /**
     * Synchronous <0.2ms read of the persisted theme mode so MainActivity renders Frame 1
     * directly in the user's chosen theme without an initial AMBIENT -> VOID/AKIRA teardown.
     */
    fun getInitialThemeModeSync(): AppThemeMode =
        AppThemeMode.fromKey(bootPrefs.getString("theme_mode", null))

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PREFERRED_QUALITY = stringPreferencesKey("preferred_quality")
        val MOBILE_DATA_QUALITY = stringPreferencesKey("mobile_data_quality")
        val DATA_SAVER = booleanPreferencesKey("data_saver_enabled")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val AUDIO_ONLY = booleanPreferencesKey("audio_only")
        val SPEED = floatPreferencesKey("speed")
        val LOOP_MODE = stringPreferencesKey("loop_mode")
        val AUTOPLAY_RELATED = booleanPreferencesKey("autoplay_related")
        val RESUME_PLAYBACK = booleanPreferencesKey("resume_playback")
        val SPONSOR_BLOCK = booleanPreferencesKey("sponsor_block_enabled")
        val PIP_AUTO_ENTER = booleanPreferencesKey("pip_auto_enter")
        val LOUDNESS_BOOST_MB = intPreferencesKey("loudness_boost_mb")
        val FALLBACK_INSTANCE_URL = stringPreferencesKey("fallback_instance_url")
        val LOCAL_MIN_DURATION_SEC = intPreferencesKey("local_min_duration_sec")
        val LOCAL_EXCLUDE_VOICE_NOTES = booleanPreferencesKey("local_exclude_voice_notes")
        val LOCAL_EXCLUDED_FOLDERS = stringSetPreferencesKey("local_excluded_folders")
        val LOCAL_FORCE_INCLUDED_FOLDERS = stringSetPreferencesKey("local_force_included_folders")
        val LOCAL_SORT_FIELD = stringPreferencesKey("local_sort_field")
        val LOCAL_SORT_DIRECTION = stringPreferencesKey("local_sort_direction")
        val PAUSE_FADE_ENABLED = booleanPreferencesKey("pause_fade_enabled")
        val PAUSE_FADE_DURATION_MS = intPreferencesKey("pause_fade_duration_ms")
        val IGNORE_BLUETOOTH_BUTTONS = booleanPreferencesKey("ignore_bluetooth_buttons")
        val AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
        val AUTO_UPDATE_WIFI_ONLY = booleanPreferencesKey("auto_update_wifi_only")
        val EQUALIZER_JSON = stringPreferencesKey("equalizer_config_json")
    }

    private val eqJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun decodeEqualizer(raw: String?): EqualizerConfig {
        if (raw.isNullOrBlank()) return EqualizerConfig()
        return runCatching { eqJson.decodeFromString<EqualizerConfig>(raw).normalized() }
            .getOrDefault(EqualizerConfig())
    }

    val settingsFlow: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            themeMode = AppThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            preferredQuality = prefs[Keys.PREFERRED_QUALITY] ?: "auto",
            mobileDataQuality = prefs[Keys.MOBILE_DATA_QUALITY] ?: "480",
            dataSaverEnabled = prefs[Keys.DATA_SAVER] ?: false,
            wifiOnlyDownloads = prefs[Keys.WIFI_ONLY_DOWNLOADS] ?: false,
            audioOnly = prefs[Keys.AUDIO_ONLY] ?: false,
            speed = (prefs[Keys.SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
            loopMode = LoopMode.fromKey(prefs[Keys.LOOP_MODE]),
            autoplayRelated = prefs[Keys.AUTOPLAY_RELATED] ?: true,
            resumePlayback = prefs[Keys.RESUME_PLAYBACK] ?: true,
            sponsorBlockEnabled = prefs[Keys.SPONSOR_BLOCK] ?: true,
            pipAutoEnter = prefs[Keys.PIP_AUTO_ENTER] ?: true,
            loudnessBoostMb = (prefs[Keys.LOUDNESS_BOOST_MB] ?: 0).coerceIn(0, 1500),
            fallbackInstanceUrl = prefs[Keys.FALLBACK_INSTANCE_URL] ?: "",
            localMinDurationSec = (prefs[Keys.LOCAL_MIN_DURATION_SEC] ?: 30).coerceIn(0, 600),
            localExcludeVoiceNotes = prefs[Keys.LOCAL_EXCLUDE_VOICE_NOTES] ?: true,
            localExcludedFolders = (prefs[Keys.LOCAL_EXCLUDED_FOLDERS] ?: emptySet()).sorted(),
            localForceIncludedFolders = (prefs[Keys.LOCAL_FORCE_INCLUDED_FOLDERS] ?: emptySet()).sorted(),
            localSortField = LocalSortField.fromKey(prefs[Keys.LOCAL_SORT_FIELD]),
            localSortDirection = LocalSortDirection.fromKey(prefs[Keys.LOCAL_SORT_DIRECTION]),
            pauseFadeEnabled = prefs[Keys.PAUSE_FADE_ENABLED] ?: false,
            pauseFadeDurationMs = (prefs[Keys.PAUSE_FADE_DURATION_MS] ?: 400).coerceIn(200, 700),
            ignoreBluetoothButtons = prefs[Keys.IGNORE_BLUETOOTH_BUTTONS] ?: false,
            autoUpdateEnabled = prefs[Keys.AUTO_UPDATE_ENABLED] ?: true,
            autoUpdateWifiOnly = prefs[Keys.AUTO_UPDATE_WIFI_ONLY] ?: false,
            equalizer = decodeEqualizer(prefs[Keys.EQUALIZER_JSON]),
        )
    }

    suspend fun getSnapshot(): AppSettings = settingsFlow.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(getSnapshot())
        saveAll(next)
    }

    suspend fun saveAll(settings: AppSettings) {
        bootPrefs.edit().putString("theme_mode", settings.themeMode.key).apply()
        dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = settings.themeMode.key
            prefs[Keys.PREFERRED_QUALITY] = settings.preferredQuality
            prefs[Keys.MOBILE_DATA_QUALITY] = settings.mobileDataQuality
            prefs[Keys.DATA_SAVER] = settings.dataSaverEnabled
            prefs[Keys.WIFI_ONLY_DOWNLOADS] = settings.wifiOnlyDownloads
            prefs[Keys.AUDIO_ONLY] = settings.audioOnly
            prefs[Keys.SPEED] = settings.speed.coerceIn(0.5f, 2.0f)
            prefs[Keys.LOOP_MODE] = settings.loopMode.key
            prefs[Keys.AUTOPLAY_RELATED] = settings.autoplayRelated
            prefs[Keys.RESUME_PLAYBACK] = settings.resumePlayback
            prefs[Keys.SPONSOR_BLOCK] = settings.sponsorBlockEnabled
            prefs[Keys.PIP_AUTO_ENTER] = settings.pipAutoEnter
            prefs[Keys.LOUDNESS_BOOST_MB] = settings.loudnessBoostMb.coerceIn(0, 1500)
            prefs[Keys.FALLBACK_INSTANCE_URL] = settings.fallbackInstanceUrl.trim()
            prefs[Keys.LOCAL_MIN_DURATION_SEC] = settings.localMinDurationSec.coerceIn(0, 600)
            prefs[Keys.LOCAL_EXCLUDE_VOICE_NOTES] = settings.localExcludeVoiceNotes
            prefs[Keys.LOCAL_EXCLUDED_FOLDERS] = settings.localExcludedFolders.toSet()
            prefs[Keys.LOCAL_FORCE_INCLUDED_FOLDERS] = settings.localForceIncludedFolders.toSet()
            prefs[Keys.LOCAL_SORT_FIELD] = settings.localSortField.key
            prefs[Keys.LOCAL_SORT_DIRECTION] = settings.localSortDirection.key
            prefs[Keys.PAUSE_FADE_ENABLED] = settings.pauseFadeEnabled
            prefs[Keys.PAUSE_FADE_DURATION_MS] = settings.pauseFadeDurationMs.coerceIn(200, 700)
            prefs[Keys.IGNORE_BLUETOOTH_BUTTONS] = settings.ignoreBluetoothButtons
            prefs[Keys.AUTO_UPDATE_ENABLED] = settings.autoUpdateEnabled
            prefs[Keys.AUTO_UPDATE_WIFI_ONLY] = settings.autoUpdateWifiOnly
            prefs[Keys.EQUALIZER_JSON] = eqJson.encodeToString(settings.equalizer.normalized())
        }
    }
}
