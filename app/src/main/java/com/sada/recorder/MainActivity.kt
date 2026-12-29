package com.sada.recorder

import android.content.Intent
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.FileProvider
import com.sada.recorder.data.RecorderPrefs
import com.sada.recorder.data.RecordingItem
import com.sada.recorder.data.RecordingRepository
import com.sada.recorder.service.RecorderForegroundService
import com.sada.recorder.state.RecorderStateHolder
import com.sada.recorder.ui.screens.LibraryScreen
import com.sada.recorder.ui.screens.PlaybackState
import com.sada.recorder.ui.screens.RecorderScreen
import com.sada.recorder.ui.screens.SettingsScreen
import com.sada.recorder.ui.theme.SadaColors
import com.sada.recorder.ui.theme.SadaTheme
import com.sada.recorder.util.PermissionHelper
import com.sada.recorder.util.PermissionSnapshot
import kotlinx.coroutines.delay
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var prefs: RecorderPrefs
    private lateinit var repository: RecordingRepository
    private var permissionsState by mutableStateOf(
        PermissionSnapshot(
            hasMic = false,
            hasNotifications = false,
            hasPhoneState = false,
            ignoresBatteryOptimization = false,
            hasAccessibility = false
        )
    )

    private var mediaPlayer: MediaPlayer? = null
    private var playbackState by mutableStateOf(PlaybackState())
    private var promptedBatteryThisSession = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissions()
        if (permissionsState.allCoreGranted) {
            armServiceIfEnabled()
            if (!permissionsState.ignoresBatteryOptimization && !promptedBatteryThisSession) {
                promptedBatteryThisSession = true
                runCatching { startActivity(PermissionHelper.requestIgnoreBatteryIntent(this)) }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = RecorderPrefs.getInstance(this)
        repository = RecordingRepository.getInstance(this)
        refreshPermissions()

        // Automatically request required permissions on first launch, then arm shortcut service
        if (!permissionsState.allCoreGranted) {
            permissionLauncher.launch(PermissionHelper.requiredRuntimePermissions())
        } else {
            armServiceIfEnabled()
        }

        setContent {
            SadaTheme {
                val liveState by RecorderStateHolder.state.collectAsState()
                val settings by prefs.settings.collectAsState()
                val recordings by repository.recordings.collectAsState()
                var currentTab by remember { mutableIntStateOf(0) }

                // Poll playback position smoothly when playing audio
                LaunchedEffect(playbackState.activeId, playbackState.isPlaying) {
                    while (playbackState.isPlaying && mediaPlayer != null) {
                        val pos = runCatching { mediaPlayer?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
                        playbackState = playbackState.copy(positionMs = pos)
                        delay(120L)
                    }
                }

                Scaffold(
                    containerColor = SadaColors.Background,
                    bottomBar = {
                        NavigationBar(containerColor = SadaColors.Surface) {
                            val items = listOf(
                                Triple(0, "المسجّل", Icons.Rounded.Mic),
                                Triple(1, "التسجيلات", Icons.Rounded.LibraryMusic),
                                Triple(2, "الإعدادات", Icons.Rounded.Settings)
                            )
                            items.forEach { (idx, label, icon) ->
                                NavigationBarItem(
                                    selected = currentTab == idx,
                                    onClick = {
                                        currentTab = idx
                                        if (idx == 1) repository.refresh()
                                    },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = SadaColors.AccentRed,
                                        indicatorColor = SadaColors.AccentRed,
                                        unselectedIconColor = SadaColors.TextSecondary,
                                        unselectedTextColor = SadaColors.TextSecondary
                                    )
                                )
                            }
                        }
                    }
                ) { padding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                    ) {
                        when (currentTab) {
                            0 -> RecorderScreen(
                                liveState = liveState,
                                settings = settings,
                                permissions = permissionsState,
                                onRequestPermissions = {
                                    permissionLauncher.launch(PermissionHelper.requiredRuntimePermissions())
                                },
                                onStartRecord = {
                                    RecorderForegroundService.sendCommand(this@MainActivity, RecorderForegroundService.ACTION_START)
                                },
                                onPauseResume = {
                                    RecorderForegroundService.sendCommand(this@MainActivity, RecorderForegroundService.ACTION_PAUSE_RESUME)
                                },
                                onBookmark = {
                                    RecorderForegroundService.sendCommand(this@MainActivity, RecorderForegroundService.ACTION_BOOKMARK)
                                },
                                onStopSave = {
                                    RecorderForegroundService.sendCommand(this@MainActivity, RecorderForegroundService.ACTION_STOP_SAVE)
                                },
                                onCancel = {
                                    RecorderForegroundService.sendCommand(this@MainActivity, RecorderForegroundService.ACTION_CANCEL)
                                },
                                onDismissBanner = { RecorderStateHolder.clearBanner() }
                            )

                            1 -> LibraryScreen(
                                recordings = recordings,
                                playback = playbackState,
                                onPlayToggle = { togglePlay(it) },
                                onSeek = { item, ratio ->
                                    val dur = if (playbackState.activeId == item.id && playbackState.durationMs > 0) {
                                        playbackState.durationMs
                                    } else {
                                        item.durationMs
                                    }
                                    seekToMs(item, (dur * ratio).toLong())
                                },
                                onSeekToMs = { item, ms -> seekToMs(item, ms) },
                                onChangeSpeed = { speed -> updateSpeed(speed) },
                                onRename = { id, name -> repository.renameRecording(id, name) },
                                onDelete = { id ->
                                    if (playbackState.activeId == id) releasePlayer()
                                    repository.deleteRecording(id)
                                },
                                onShare = { shareRecording(it) }
                            )

                            2 -> SettingsScreen(
                                settings = settings,
                                permissions = permissionsState,
                                onUpdateSettings = { transform ->
                                    prefs.update(transform)
                                    armServiceIfEnabled()
                                },
                                onRequestRuntimePermissions = {
                                    permissionLauncher.launch(PermissionHelper.requiredRuntimePermissions())
                                },
                                onRequestBatteryExemption = {
                                    runCatching {
                                        startActivity(PermissionHelper.requestIgnoreBatteryIntent(this@MainActivity))
                                    }.onFailure {
                                        runCatching { startActivity(PermissionHelper.appDetailsIntent(this@MainActivity)) }
                                    }
                                },
                                onOpenAccessibility = {
                                    runCatching {
                                        startActivity(PermissionHelper.accessibilitySettingsIntent())
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        repository.refresh()
        if (permissionsState.allCoreGranted) {
            armServiceIfEnabled()
        }
    }

    override fun onDestroy() {
        releasePlayer()
        super.onDestroy()
    }

    private fun refreshPermissions() {
        permissionsState = PermissionHelper.snapshot(this)
    }

    private fun armServiceIfEnabled() {
        if (!permissionsState.allCoreGranted) return
        if (prefs.getCurrent().triggerEnabled) {
            RecorderForegroundService.sendCommand(this, RecorderForegroundService.ACTION_ARM)
        } else {
            RecorderForegroundService.sendCommand(this, RecorderForegroundService.ACTION_STOP_SERVICE)
        }
    }

    private fun togglePlay(item: RecordingItem) {
        if (playbackState.activeId == item.id && mediaPlayer != null) {
            val mp = mediaPlayer ?: return
            if (mp.isPlaying) {
                mp.pause()
                playbackState = playbackState.copy(isPlaying = false, positionMs = mp.currentPosition.toLong())
            } else {
                mp.start()
                applySpeed(mp, playbackState.speed)
                playbackState = playbackState.copy(isPlaying = true)
            }
            return
        }

        releasePlayer()
        val file = File(item.filePath)
        if (!file.exists()) return

        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    playbackState = playbackState.copy(isPlaying = false, positionMs = 0L)
                    runCatching { seekTo(0) }
                }
                start()
            }
            applySpeed(mp, playbackState.speed)
            mediaPlayer = mp
            playbackState = PlaybackState(
                activeId = item.id,
                isPlaying = true,
                positionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(item.durationMs),
                speed = playbackState.speed
            )
        }
    }

    private fun seekToMs(item: RecordingItem, ms: Long) {
        if (playbackState.activeId != item.id || mediaPlayer == null) {
            togglePlay(item)
        }
        mediaPlayer?.let { mp ->
            val clamped = ms.coerceIn(0L, mp.duration.toLong().coerceAtLeast(1L))
            mp.seekTo(clamped.toInt())
            playbackState = playbackState.copy(positionMs = clamped)
        }
    }

    private fun updateSpeed(speed: Float) {
        playbackState = playbackState.copy(speed = speed)
        mediaPlayer?.let { if (it.isPlaying) applySpeed(it, speed) }
    }

    private fun applySpeed(mp: MediaPlayer, speed: Float) {
        runCatching {
            mp.playbackParams = PlaybackParams().setSpeed(speed)
        }
    }

    private fun releasePlayer() {
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        playbackState = PlaybackState(speed = playbackState.speed)
    }

    private fun shareRecording(item: RecordingItem) {
        val file = File(item.filePath)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        val mime = if (item.format.equals("WAV", ignoreCase = true)) "audio/wav" else "audio/mp4"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, item.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "مشاركة التسجيل"))
    }
}
