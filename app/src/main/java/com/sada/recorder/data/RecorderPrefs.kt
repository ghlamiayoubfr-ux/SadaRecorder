package com.sada.recorder.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class RecorderPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun getCurrent(): AppSettings = _settings.value

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        save(next)
        _settings.value = next
    }

    private fun load(): AppSettings {
        val mode = prefs.getString(KEY_TRIGGER_MODE, TriggerMode.POWER_DOUBLE.name)
            ?.let { runCatching { TriggerMode.valueOf(it) }.getOrNull() }
            ?: TriggerMode.POWER_DOUBLE

        val format = prefs.getString(KEY_FORMAT, AudioFormatOption.WAV_48K.name)
            ?.let { runCatching { AudioFormatOption.valueOf(it) }.getOrNull() }
            ?: AudioFormatOption.WAV_48K

        val source = prefs.getString(KEY_SOURCE, AudioSourceOption.UNPROCESSED.name)
            ?.let { runCatching { AudioSourceOption.valueOf(it) }.getOrNull() }
            ?: AudioSourceOption.UNPROCESSED

        return AppSettings(
            triggerEnabled = prefs.getBoolean(KEY_TRIGGER_ENABLED, true),
            triggerMode = mode,
            powerWindowMs = prefs.getLong(KEY_POWER_WINDOW, 1200L).coerceIn(500L, 2500L),
            volumeWindowMs = prefs.getLong(KEY_VOLUME_WINDOW, 550L).coerceIn(250L, 1200L),
            ignoreVolumeWhenMediaPlaying = prefs.getBoolean(KEY_IGNORE_MEDIA, true),
            debounceMs = prefs.getLong(KEY_DEBOUNCE, 1500L).coerceIn(500L, 4000L),
            audioFormat = format,
            audioSource = source,
            stereo = prefs.getBoolean(KEY_STEREO, false),
            sampleRate = prefs.getInt(KEY_SAMPLE_RATE, 48000),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            pauseOnCall = prefs.getBoolean(KEY_PAUSE_CALL, true)
        )
    }

    private fun save(s: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_TRIGGER_ENABLED, s.triggerEnabled)
            .putString(KEY_TRIGGER_MODE, s.triggerMode.name)
            .putLong(KEY_POWER_WINDOW, s.powerWindowMs)
            .putLong(KEY_VOLUME_WINDOW, s.volumeWindowMs)
            .putBoolean(KEY_IGNORE_MEDIA, s.ignoreVolumeWhenMediaPlaying)
            .putLong(KEY_DEBOUNCE, s.debounceMs)
            .putString(KEY_FORMAT, s.audioFormat.name)
            .putString(KEY_SOURCE, s.audioSource.name)
            .putBoolean(KEY_STEREO, s.stereo)
            .putInt(KEY_SAMPLE_RATE, s.sampleRate)
            .putBoolean(KEY_HAPTICS, s.hapticsEnabled)
            .putBoolean(KEY_PAUSE_CALL, s.pauseOnCall)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "sada_recorder_prefs"
        private const val KEY_TRIGGER_ENABLED = "trigger_enabled"
        private const val KEY_TRIGGER_MODE = "trigger_mode"
        private const val KEY_POWER_WINDOW = "power_window_ms"
        private const val KEY_VOLUME_WINDOW = "volume_window_ms"
        private const val KEY_IGNORE_MEDIA = "ignore_media"
        private const val KEY_DEBOUNCE = "debounce_ms"
        private const val KEY_FORMAT = "audio_format"
        private const val KEY_SOURCE = "audio_source"
        private const val KEY_STEREO = "stereo"
        private const val KEY_SAMPLE_RATE = "sample_rate"
        private const val KEY_HAPTICS = "haptics"
        private const val KEY_PAUSE_CALL = "pause_on_call"

        @Volatile
        private var instance: RecorderPrefs? = null

        fun getInstance(context: Context): RecorderPrefs {
            return instance ?: synchronized(this) {
                instance ?: RecorderPrefs(context.applicationContext).also { instance = it }
            }
        }
    }
}
