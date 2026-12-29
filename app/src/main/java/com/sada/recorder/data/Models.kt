package com.sada.recorder.data

enum class AudioFormatOption(
    val displayName: String,
    val shortName: String,
    val extension: String,
    val mimeType: String,
    val description: String
) {
    WAV_48K(
        displayName = "WAV خام بدون فقدان (48 kHz)",
        shortName = "WAV 48kHz",
        extension = "wav",
        mimeType = "audio/wav",
        description = "أعلى نقاء صوتي للاستوديو والمونتاج (~5.5 MB/دقيقة Mono)"
    ),
    M4A_AAC(
        displayName = "M4A / AAC-LC عالي الجودة (256 kbps)",
        shortName = "M4A 256k",
        extension = "m4a",
        mimeType = "audio/mp4",
        description = "جودة ممتازة جداً وحجم صغير للتسجيلات الطويلة (~1.9 MB/دقيقة)"
    )
}

enum class AudioSourceOption(
    val displayName: String,
    val description: String
) {
    UNPROCESSED(
        displayName = "خام (Unprocessed)",
        description = "أنقى صوت بدون معالجة آلية (يتحول تلقائياً إذا لم يدعمه الهاتف)"
    ),
    VOICE_RECOGNITION(
        displayName = "صوت واضح (Voice)",
        description = "مناسب للمحاضرات والمقابلات والاجتماعات"
    ),
    MIC(
        displayName = "ميكروفون قياسي (Mic)",
        description = "توافق عام مع جميع هواتف سامسونج وأندرويد"
    )
}

data class AppSettings(
    val triggerEnabled: Boolean = true,
    val powerWindowMs: Long = 1200L,
    val debounceMs: Long = 1500L,
    val audioFormat: AudioFormatOption = AudioFormatOption.WAV_48K,
    val audioSource: AudioSourceOption = AudioSourceOption.UNPROCESSED,
    val stereo: Boolean = false,
    val sampleRate: Int = 48000,
    val hapticsEnabled: Boolean = true,
    val pauseOnCall: Boolean = true
)

data class RecordingItem(
    val id: String,
    val title: String,
    val filePath: String,
    val format: String,
    val sampleRate: Int,
    val channels: Int,
    val sizeBytes: Long,
    val durationMs: Long,
    val createdAtMs: Long,
    val bookmarksMs: List<Long> = emptyList(),
    val waveformPeaks: List<Float> = emptyList(),
    val tags: List<String> = emptyList()
)

enum class RecorderStatus {
    IDLE,
    RECORDING,
    PAUSED
}

data class LiveRecorderState(
    val status: RecorderStatus = RecorderStatus.IDLE,
    val serviceRunning: Boolean = false,
    val elapsedMs: Long = 0L,
    val currentTitle: String = "",
    val currentFormatLabel: String = "WAV 48kHz",
    val activeAudioSourceLabel: String = "",
    val currentAmplitude: Float = 0f,
    val liveAmplitudes: List<Float> = emptyList(),
    val bookmarksMs: List<Long> = emptyList(),
    val lastMessage: String? = null,
    val lastError: String? = null,
    val lastSavedId: String? = null
)
