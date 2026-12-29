package com.sada.recorder.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.StatFs
import android.os.SystemClock
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.sada.recorder.MainActivity
import com.sada.recorder.R
import com.sada.recorder.SadaApp
import com.sada.recorder.audio.AudioEngine
import com.sada.recorder.data.RecorderPrefs
import com.sada.recorder.data.RecorderStatus
import com.sada.recorder.data.RecordingItem
import com.sada.recorder.data.RecordingRepository
import com.sada.recorder.data.TriggerMode
import com.sada.recorder.state.RecorderStateHolder
import com.sada.recorder.util.Haptics
import com.sada.recorder.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class RecorderForegroundService : Service() {

    private lateinit var prefs: RecorderPrefs
    private lateinit var repository: RecordingRepository
    private lateinit var engine: AudioEngine
    private lateinit var notificationManager: NotificationManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null

    private var screenReceiverRegistered = false
    private var lastScreenEventTimeMs = 0L
    private var lastScreenAction: String? = null
    private var recordingStartedRealtimeMs = 0L
    private var currentTitle = ""
    private var currentBookmarks = mutableListOf<Long>()
    private var liveAmplitudes = ArrayDeque<Float>(48)
    private var pausedByCall = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action != Intent.ACTION_SCREEN_ON && action != Intent.ACTION_SCREEN_OFF) return
            handleScreenToggle(action)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = RecorderPrefs.getInstance(this)
        repository = RecordingRepository.getInstance(this)
        notificationManager = getSystemService(NotificationManager::class.java)

        engine = AudioEngine(this) { amp, elapsedMs ->
            if (liveAmplitudes.size >= 44) liveAmplitudes.removeFirst()
            liveAmplitudes.addLast(amp.coerceIn(0.04f, 1f))
            val snapshot = liveAmplitudes.toList()
            RecorderStateHolder.update {
                it.copy(
                    elapsedMs = elapsedMs,
                    currentAmplitude = amp,
                    liveAmplitudes = snapshot
                )
            }
        }

        registerScreenReceiverIfNeeded()
        startCallAndStorageMonitor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForeground(buildCurrentNotification())
        RecorderStateHolder.update { it.copy(serviceRunning = true) }

        when (intent?.action) {
            ACTION_ARM -> {
                registerScreenReceiverIfNeeded()
                refreshNotification()
            }
            ACTION_TOGGLE -> {
                toggleRecording(fromHardwareShortcut = intent.getBooleanExtra(EXTRA_FROM_SHORTCUT, true))
            }
            ACTION_START -> startRecording()
            ACTION_PAUSE_RESUME -> togglePauseResume()
            ACTION_BOOKMARK -> addBookmark()
            ACTION_STOP_SAVE -> stopAndSave(discard = false)
            ACTION_CANCEL -> stopAndSave(discard = true)
            ACTION_STOP_SERVICE -> {
                if (engine.isActive()) stopAndSave(discard = false)
                stopSelf()
            }
            else -> {
                refreshNotification()
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        if (engine.isActive()) {
            stopAndSave(discard = false)
        }
        unregisterScreenReceiverIfNeeded()
        RecorderStateHolder.update {
            it.copy(
                serviceRunning = false,
                status = RecorderStatus.IDLE
            )
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun handleScreenToggle(action: String) {
        val settings = prefs.getCurrent()
        if (!settings.triggerEnabled) return
        if (settings.triggerMode != TriggerMode.POWER_DOUBLE && settings.triggerMode != TriggerMode.BOTH) return

        // Never mistake proximity sensor screen toggles during a phone call for power button presses
        if (isCallActive()) return

        val now = SystemClock.elapsedRealtime()
        val prevAction = lastScreenAction
        val delta = now - lastScreenEventTimeMs

        lastScreenAction = action
        lastScreenEventTimeMs = now

        val isAlternating = prevAction != null && prevAction != action
        if (isAlternating && delta in 120L..settings.powerWindowMs) {
            // Reset so a third press doesn't immediately re-trigger
            lastScreenAction = null
            lastScreenEventTimeMs = 0L
            toggleRecording(fromHardwareShortcut = true)
        }
    }

    private fun toggleRecording(fromHardwareShortcut: Boolean) {
        val settings = prefs.getCurrent()
        if (engine.isActive()) {
            val runningFor = SystemClock.elapsedRealtime() - recordingStartedRealtimeMs
            if (fromHardwareShortcut && runningFor < settings.debounceMs) {
                return
            }
            stopAndSave(discard = false)
        } else {
            startRecording()
        }
    }

    private fun startRecording() {
        if (engine.isActive()) return

        val settings = prefs.getCurrent()
        if (!PermissionHelper.snapshot(this).hasMic) {
            signalError("يرجى منح إذن الميكروفون أولاً")
            return
        }

        if (!hasEnoughStorage(repository.getRecordingsDir())) {
            signalError("المساحة المتبقية غير كافية لبدء التسجيل")
            return
        }

        ensureForeground(buildRecordingNotification(paused = false, elapsedMs = 0L))

        val (title, file) = repository.createOutputFile(settings.audioFormat)
        currentTitle = title
        currentBookmarks.clear()
        liveAmplitudes.clear()
        pausedByCall = false

        val result = engine.start(file, settings)
        if (!result.success) {
            signalError(result.errorMessage ?: "تعذّر بدء التسجيل")
            refreshNotification()
            return
        }

        recordingStartedRealtimeMs = SystemClock.elapsedRealtime()
        if (settings.hapticsEnabled) {
            Haptics.vibrateStart(this)
        }

        RecorderStateHolder.update {
            it.copy(
                status = RecorderStatus.RECORDING,
                serviceRunning = true,
                elapsedMs = 0L,
                currentTitle = title,
                currentFormatLabel = "${settings.audioFormat.shortName} • ${if (settings.stereo) "Stereo" else "Mono"}",
                activeAudioSourceLabel = result.activeSourceLabel,
                liveAmplitudes = emptyList(),
                bookmarksMs = emptyList(),
                lastError = null,
                lastMessage = "بدأ التسجيل الصوتي"
            )
        }

        refreshNotification()
    }

    private fun togglePauseResume() {
        if (!engine.isActive()) return
        if (engine.isCurrentlyPaused()) {
            engine.resume()
            pausedByCall = false
            RecorderStateHolder.update {
                it.copy(status = RecorderStatus.RECORDING, lastMessage = "تم استئناف التسجيل")
            }
        } else {
            engine.pause()
            RecorderStateHolder.update {
                it.copy(status = RecorderStatus.PAUSED, currentAmplitude = 0f, lastMessage = "التسجيل متوقف مؤقتاً")
            }
        }
        refreshNotification()
    }

    private fun addBookmark() {
        if (!engine.isActive()) return
        val mark = engine.getCurrentElapsedMs()
        currentBookmarks.add(mark)
        if (prefs.getCurrent().hapticsEnabled) {
            Haptics.vibrateBookmark(this)
        }
        RecorderStateHolder.update {
            it.copy(
                bookmarksMs = currentBookmarks.toList(),
                lastMessage = "تمت إضافة علامة زمنية"
            )
        }
    }

    private fun stopAndSave(discard: Boolean) {
        if (!engine.isActive()) return
        val settings = prefs.getCurrent()
        val result = engine.stop(discard = discard)
        pausedByCall = false

        if (discard || result == null) {
            RecorderStateHolder.update {
                it.copy(
                    status = RecorderStatus.IDLE,
                    elapsedMs = 0L,
                    currentAmplitude = 0f,
                    liveAmplitudes = emptyList(),
                    bookmarksMs = emptyList(),
                    lastMessage = "تم إلغاء التسجيل"
                )
            }
            refreshNotification()
            return
        }

        val item = RecordingItem(
            id = UUID.randomUUID().toString(),
            title = currentTitle.ifBlank { result.file.nameWithoutExtension },
            filePath = result.file.absolutePath,
            format = settings.audioFormat.extension.uppercase(),
            sampleRate = result.sampleRate,
            channels = result.channels,
            sizeBytes = result.sizeBytes,
            durationMs = result.durationMs,
            createdAtMs = System.currentTimeMillis(),
            bookmarksMs = currentBookmarks.toList(),
            waveformPeaks = result.waveformPeaks
        )
        repository.addRecording(item)

        if (settings.hapticsEnabled) {
            Haptics.vibrateStop(this)
        }

        RecorderStateHolder.update {
            it.copy(
                status = RecorderStatus.IDLE,
                elapsedMs = 0L,
                currentAmplitude = 0f,
                liveAmplitudes = emptyList(),
                bookmarksMs = emptyList(),
                lastSavedId = item.id,
                lastError = null,
                lastMessage = "تم حفظ: ${item.title}"
            )
        }

        refreshNotification()
    }

    private fun startCallAndStorageMonitor() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (isActive) {
                if (engine.isActive()) {
                    val settings = prefs.getCurrent()
                    // Safe pause on incoming/active call
                    if (settings.pauseOnCall) {
                        val inCall = isCallActive()
                        if (inCall && !engine.isCurrentlyPaused()) {
                            engine.pause()
                            pausedByCall = true
                            RecorderStateHolder.update {
                                it.copy(
                                    status = RecorderStatus.PAUSED,
                                    lastMessage = "تم الإيقاف المؤقت تلقائياً بسبب مكالمة"
                                )
                            }
                            refreshNotification()
                        } else if (!inCall && pausedByCall && engine.isCurrentlyPaused()) {
                            engine.resume()
                            pausedByCall = false
                            RecorderStateHolder.update {
                                it.copy(
                                    status = RecorderStatus.RECORDING,
                                    lastMessage = "تم استئناف التسجيل بعد انتهاء المكالمة"
                                )
                            }
                            refreshNotification()
                        }
                    }

                    // Protect against running completely out of disk space
                    if (!hasEnoughStorage(repository.getRecordingsDir(), minBytes = 10L * 1024 * 1024)) {
                        stopAndSave(discard = false)
                        signalError("تم حفظ التسجيل وإيقافه لانخفاض مساحة التخزين")
                    }
                }
                delay(700L)
            }
        }
    }

    private fun isCallActive(): Boolean {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val audioMode = am?.mode ?: AudioManager.MODE_NORMAL
        if (audioMode == AudioManager.MODE_IN_CALL ||
            audioMode == AudioManager.MODE_IN_COMMUNICATION ||
            audioMode == AudioManager.MODE_RINGTONE
        ) {
            return true
        }
        return runCatching {
            val tm = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            @Suppress("DEPRECATION")
            val state = tm?.callState ?: TelephonyManager.CALL_STATE_IDLE
            state != TelephonyManager.CALL_STATE_IDLE
        }.getOrDefault(false)
    }

    private fun hasEnoughStorage(dir: File, minBytes: Long = 25L * 1024 * 1024): Boolean {
        return runCatching {
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes > minBytes
        }.getOrDefault(true)
    }

    private fun signalError(message: String) {
        if (prefs.getCurrent().hapticsEnabled) {
            Haptics.vibrateError(this)
        }
        RecorderStateHolder.update {
            it.copy(lastError = message, status = if (engine.isActive()) it.status else RecorderStatus.IDLE)
        }
    }

    private fun ensureForeground(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        }.onFailure {
            // Fallback notification update without crashing if restricted by OS
            runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
        }
    }

    private fun refreshNotification() {
        runCatching {
            notificationManager.notify(NOTIFICATION_ID, buildCurrentNotification())
        }
    }

    private fun buildCurrentNotification(): Notification {
        return if (engine.isActive()) {
            buildRecordingNotification(
                paused = engine.isCurrentlyPaused(),
                elapsedMs = engine.getCurrentElapsedMs()
            )
        } else {
            buildStandbyNotification()
        }
    }

    private fun buildStandbyNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val startIntent = servicePendingIntent(11, ACTION_START)
        val stopSvcIntent = servicePendingIntent(12, ACTION_STOP_SERVICE)

        val settings = prefs.getCurrent()
        val hint = when {
            !settings.triggerEnabled -> "الاختصار متوقف مؤقتاً — اضغط لفتح التطبيق"
            settings.triggerMode == TriggerMode.POWER_DOUBLE -> "اضغط زر التشغيل مرتين لبدء التسجيل"
            settings.triggerMode == TriggerMode.VOLUME_DOWN_DOUBLE -> "اضغط خفض الصوت مرتين لبدء التسجيل"
            else -> "زر التشغيل أو خفض الصوت مرتين للتسجيل"
        }

        return NotificationCompat.Builder(this, SadaApp.CHANNEL_STANDBY)
            .setSmallIcon(R.drawable.ic_mic_tile)
            .setContentTitle("صدى جاهز للتسجيل السريع")
            .setContentText(hint)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, "ابدأ الآن", startIntent)
            .addAction(0, "إيقاف المراقبة", stopSvcIntent)
            .build()
    }

    private fun buildRecordingNotification(paused: Boolean, elapsedMs: Long): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            20,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (paused) "التسجيل متوقف مؤقتاً" else "جاري التسجيل بجودة عالية…"
        val text = if (paused) "اضغط استئناف للمتابعة" else "اضغط زر التشغيل مرتين للحفظ"

        val builder = NotificationCompat.Builder(this, SadaApp.CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_mic_tile)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setColor(0xFFFF3B5C.toInt())
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, if (paused) "استئناف" else "إيقاف مؤقت", servicePendingIntent(21, ACTION_PAUSE_RESUME))
            .addAction(0, "علامة", servicePendingIntent(22, ACTION_BOOKMARK))
            .addAction(0, "حفظ", servicePendingIntent(23, ACTION_STOP_SAVE))

        if (!paused) {
            builder.setUsesChronometer(true)
            builder.setWhen(System.currentTimeMillis() - elapsedMs)
        }
        return builder.build()
    }

    private fun servicePendingIntent(requestCode: Int, action: String): PendingIntent {
        val intent = Intent(this, RecorderForegroundService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun registerScreenReceiverIfNeeded() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
        screenReceiverRegistered = true
    }

    private fun unregisterScreenReceiverIfNeeded() {
        if (!screenReceiverRegistered) return
        runCatching { unregisterReceiver(screenReceiver) }
        screenReceiverRegistered = false
    }

    companion object {
        const val NOTIFICATION_ID = 1001

        const val ACTION_ARM = "com.sada.recorder.ACTION_ARM"
        const val ACTION_TOGGLE = "com.sada.recorder.ACTION_TOGGLE"
        const val ACTION_START = "com.sada.recorder.ACTION_START"
        const val ACTION_PAUSE_RESUME = "com.sada.recorder.ACTION_PAUSE_RESUME"
        const val ACTION_BOOKMARK = "com.sada.recorder.ACTION_BOOKMARK"
        const val ACTION_STOP_SAVE = "com.sada.recorder.ACTION_STOP_SAVE"
        const val ACTION_CANCEL = "com.sada.recorder.ACTION_CANCEL"
        const val ACTION_STOP_SERVICE = "com.sada.recorder.ACTION_STOP_SERVICE"
        const val EXTRA_FROM_SHORTCUT = "extra_from_shortcut"

        fun sendCommand(context: Context, action: String, fromShortcut: Boolean = false) {
            val intent = Intent(context, RecorderForegroundService::class.java).apply {
                this.action = action
                putExtra(EXTRA_FROM_SHORTCUT, fromShortcut)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }
}
