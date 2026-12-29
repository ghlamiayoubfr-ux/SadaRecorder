package com.sada.recorder.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.sada.recorder.data.AppSettings
import com.sada.recorder.data.AudioFormatOption
import com.sada.recorder.data.AudioSourceOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

data class EngineStartResult(
    val success: Boolean,
    val activeSourceLabel: String = "",
    val errorMessage: String? = null
)

data class EngineStopResult(
    val file: File,
    val durationMs: Long,
    val sizeBytes: Long,
    val sampleRate: Int,
    val channels: Int,
    val waveformPeaks: List<Float>
)

class AudioEngine(
    private val context: Context,
    private val onAmplitude: (amplitude: Float, elapsedMs: Long) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var currentFile: File? = null
    private var currentSettings: AppSettings? = null
    private var recordingJob: Job? = null
    private var amplitudeJob: Job? = null

    private var audioRecord: AudioRecord? = null
    private var mediaRecorder: MediaRecorder? = null

    private val isRunning = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)

    private var accumulatedActiveMs = 0L
    private var segmentStartElapsedMs = 0L

    private val collectedPeaks = mutableListOf<Float>()
    private val peaksLock = Any()

    fun isActive(): Boolean = isRunning.get()
    fun isCurrentlyPaused(): Boolean = isPaused.get()

    fun getCurrentElapsedMs(): Long {
        return if (!isRunning.get()) 0L
        else if (isPaused.get()) accumulatedActiveMs
        else accumulatedActiveMs + (SystemClock.elapsedRealtime() - segmentStartElapsedMs)
    }

    @SuppressLint("MissingPermission")
    fun start(outputFile: File, settings: AppSettings): EngineStartResult {
        if (isRunning.get()) {
            return EngineStartResult(false, errorMessage = "التسجيل يعمل بالفعل")
        }

        currentFile = outputFile
        currentSettings = settings
        accumulatedActiveMs = 0L
        synchronized(peaksLock) { collectedPeaks.clear() }
        isPaused.set(false)

        return when (settings.audioFormat) {
            AudioFormatOption.WAV_48K -> startWav(outputFile, settings)
            AudioFormatOption.M4A_AAC -> startM4a(outputFile, settings)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startWav(outputFile: File, settings: AppSettings): EngineStartResult {
        val sampleRate = settings.sampleRate
        val channelConfig = if (settings.stereo) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
        val channels = if (settings.stereo) 2 else 1
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT

        val minBuffer = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBuffer <= 0) {
            return EngineStartResult(false, errorMessage = "تنسيق الصوت غير مدعوم على هذا الجهاز")
        }
        val bufferSize = maxOf(minBuffer * 2, sampleRate / 5 * 2 * channels)

        val candidates = sourceCandidates(settings.audioSource)
        var initializedRecord: AudioRecord? = null
        var chosenLabel = ""

        for ((sourceInt, label) in candidates) {
            val rec = runCatching {
                AudioRecord(sourceInt, sampleRate, channelConfig, audioFormat, bufferSize)
            }.getOrNull()
            if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                val startedOk = runCatching {
                    rec.startRecording()
                    rec.recordingState == AudioRecord.RECORDSTATE_RECORDING
                }.getOrDefault(false)
                if (startedOk) {
                    initializedRecord = rec
                    chosenLabel = label
                    break
                } else {
                    runCatching { rec.release() }
                }
            } else {
                runCatching { rec?.release() }
            }
        }

        if (initializedRecord == null) {
            return EngineStartResult(false, errorMessage = "تعذّر الوصول إلى الميكروفون (قد يكون مشغولاً بتطبيق آخر)")
        }

        audioRecord = initializedRecord
        isRunning.set(true)
        segmentStartElapsedMs = SystemClock.elapsedRealtime()

        recordingJob = scope.launch {
            var raf: RandomAccessFile? = null
            var totalDataBytes = 0L
            var lastHeaderFlush = SystemClock.elapsedRealtime()
            val pcmBuffer = ByteArray(bufferSize)

            try {
                raf = RandomAccessFile(outputFile, "rw")
                raf.setLength(0L)
                raf.write(createWavHeader(0L, sampleRate, channels, 16))

                while (isActive && isRunning.get()) {
                    if (isPaused.get()) {
                        delay(40)
                        continue
                    }

                    val read = initializedRecord.read(pcmBuffer, 0, pcmBuffer.size)
                    if (read > 0) {
                        raf.write(pcmBuffer, 0, read)
                        totalDataBytes += read

                        val amp = computeRmsNormalized(pcmBuffer, read)
                        recordPeak(amp)
                        onAmplitude(amp, getCurrentElapsedMs())

                        val now = SystemClock.elapsedRealtime()
                        if (now - lastHeaderFlush >= 2000L) {
                            flushWavHeader(raf, totalDataBytes, sampleRate, channels, 16)
                            lastHeaderFlush = now
                        }
                    } else if (read < 0) {
                        delay(20)
                    }
                }

                flushWavHeader(raf, totalDataBytes, sampleRate, channels, 16)
            } catch (_: Exception) {
                // Keep whatever audio was already written
            } finally {
                runCatching {
                    raf?.let { flushWavHeader(it, totalDataBytes, sampleRate, channels, 16) }
                }
                runCatching { raf?.close() }
            }
        }

        return EngineStartResult(success = true, activeSourceLabel = chosenLabel)
    }

    private fun startM4a(outputFile: File, settings: AppSettings): EngineStartResult {
        val sampleRate = settings.sampleRate
        val channels = if (settings.stereo) 2 else 1
        val candidates = sourceCandidates(settings.audioSource)

        var startedRecorder: MediaRecorder? = null
        var chosenLabel = ""

        for ((sourceInt, label) in candidates) {
            val mr = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
            }.getOrNull() ?: continue

            val ok = runCatching {
                mr.setAudioSource(sourceInt)
                mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mr.setAudioSamplingRate(sampleRate)
                mr.setAudioChannels(channels)
                mr.setAudioEncodingBitRate(if (settings.stereo) 320_000 else 256_000)
                mr.setOutputFile(outputFile.absolutePath)
                mr.prepare()
                mr.start()
                true
            }.getOrDefault(false)

            if (ok) {
                startedRecorder = mr
                chosenLabel = label
                break
            } else {
                runCatching { mr.reset() }
                runCatching { mr.release() }
            }
        }

        if (startedRecorder == null) {
            return EngineStartResult(false, errorMessage = "تعذّر بدء تسجيل AAC على هذا الجهاز")
        }

        mediaRecorder = startedRecorder
        isRunning.set(true)
        segmentStartElapsedMs = SystemClock.elapsedRealtime()

        amplitudeJob = scope.launch {
            while (isActive && isRunning.get()) {
                if (!isPaused.get()) {
                    val raw = runCatching { startedRecorder.maxAmplitude }.getOrDefault(0)
                    val normalized = (raw / 28000f).coerceIn(0f, 1f)
                    recordPeak(normalized)
                    onAmplitude(normalized, getCurrentElapsedMs())
                }
                delay(65)
            }
        }

        return EngineStartResult(success = true, activeSourceLabel = chosenLabel)
    }

    fun pause() {
        if (!isRunning.get() || isPaused.get()) return
        accumulatedActiveMs += SystemClock.elapsedRealtime() - segmentStartElapsedMs
        isPaused.set(true)
        mediaRecorder?.let {
            runCatching { it.pause() }
        }
        onAmplitude(0f, accumulatedActiveMs)
    }

    fun resume() {
        if (!isRunning.get() || !isPaused.get()) return
        segmentStartElapsedMs = SystemClock.elapsedRealtime()
        isPaused.set(false)
        mediaRecorder?.let {
            runCatching { it.resume() }
        }
    }

    fun stop(discard: Boolean = false): EngineStopResult? {
        if (!isRunning.getAndSet(false)) return null
        val durationMs = if (isPaused.get()) {
            accumulatedActiveMs
        } else {
            accumulatedActiveMs + (SystemClock.elapsedRealtime() - segmentStartElapsedMs)
        }
        isPaused.set(false)

        val file = currentFile ?: return null
        val settings = currentSettings ?: AppSettings()

        // Stop AudioRecord cleanly
        audioRecord?.let { rec ->
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        audioRecord = null

        val job = recordingJob
        recordingJob = null
        if (job != null) {
            runCatching {
                kotlinx.coroutines.runBlocking(Dispatchers.IO) { job.join() }
            }
        }

        // Stop MediaRecorder cleanly
        amplitudeJob?.cancel()
        amplitudeJob = null
        mediaRecorder?.let { mr ->
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }
        mediaRecorder = null

        val peaks = synchronized(peaksLock) { downsamplePeaks(collectedPeaks, 72) }

        currentFile = null
        currentSettings = null

        if (discard) {
            runCatching { file.delete() }
            return null
        }

        return EngineStopResult(
            file = file,
            durationMs = durationMs.coerceAtLeast(100L),
            sizeBytes = file.length(),
            sampleRate = settings.sampleRate,
            channels = if (settings.stereo) 2 else 1,
            waveformPeaks = peaks
        )
    }

    private fun recordPeak(value: Float) {
        synchronized(peaksLock) {
            collectedPeaks.add(value.coerceIn(0.03f, 1f))
            // Keep memory bounded even for multi-hour recordings
            if (collectedPeaks.size > 6000) {
                val compressed = ArrayList<Float>(3000)
                var i = 0
                while (i < collectedPeaks.size - 1) {
                    compressed.add(maxOf(collectedPeaks[i], collectedPeaks[i + 1]))
                    i += 2
                }
                collectedPeaks.clear()
                collectedPeaks.addAll(compressed)
            }
        }
    }

    private fun downsamplePeaks(raw: List<Float>, targetCount: Int): List<Float> {
        if (raw.isEmpty()) return List(24) { 0.12f }
        if (raw.size <= targetCount) return raw.toList()
        val bucketSize = raw.size.toFloat() / targetCount
        return List(targetCount) { idx ->
            val start = (idx * bucketSize).toInt()
            val end = (((idx + 1) * bucketSize).toInt()).coerceAtMost(raw.size)
            var peak = 0.05f
            for (j in start until end) {
                if (raw[j] > peak) peak = raw[j]
            }
            peak
        }
    }

    private fun computeRmsNormalized(buffer: ByteArray, length: Int): Float {
        if (length < 2) return 0f
        var sumSq = 0.0
        val samples = length / 2
        var i = 0
        while (i + 1 < length) {
            val lo = buffer[i].toInt() and 0xFF
            val hi = buffer[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toDouble() / 32768.0
            sumSq += sample * sample
            i += 2
        }
        val rms = sqrt(sumSq / samples)
        // Boost softly so normal voice shows clear lively waveform bars
        return (rms * 4.2).toFloat().coerceIn(0f, 1f)
    }

    private fun sourceCandidates(preferred: AudioSourceOption): List<Pair<Int, String>> {
        val unprocessed = MediaRecorder.AudioSource.UNPROCESSED to "خام (Unprocessed)"
        val voice = MediaRecorder.AudioSource.VOICE_RECOGNITION to "صوت واضح (Voice)"
        val mic = MediaRecorder.AudioSource.MIC to "ميكروفون قياسي (Mic)"
        return when (preferred) {
            AudioSourceOption.UNPROCESSED -> listOf(unprocessed, voice, mic)
            AudioSourceOption.VOICE_RECOGNITION -> listOf(voice, mic)
            AudioSourceOption.MIC -> listOf(mic, voice)
        }
    }

    private fun flushWavHeader(
        raf: RandomAccessFile,
        dataLength: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val pos = raf.filePointer
        raf.seek(0L)
        raf.write(createWavHeader(dataLength, sampleRate, channels, bitsPerSample))
        raf.seek(pos)
    }

    private fun createWavHeader(
        dataLength: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val totalDataLen = dataLength + 36L
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalDataLen.toInt())
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // AudioFormat = PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign)
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataLength.toInt())
        return header.array()
    }
}
