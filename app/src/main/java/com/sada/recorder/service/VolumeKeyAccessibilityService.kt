package com.sada.recorder.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.sada.recorder.data.RecorderPrefs
import com.sada.recorder.data.TriggerMode

class VolumeKeyAccessibilityService : AccessibilityService() {

    private var lastDownTimeMs = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Deliberately unused: this service only listens for Volume Down double-presses.
    }

    override fun onInterrupt() {}

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return false

        val prefs = RecorderPrefs.getInstance(this).getCurrent()
        if (!prefs.triggerEnabled) return false
        if (prefs.triggerMode != TriggerMode.VOLUME_DOWN_DOUBLE && prefs.triggerMode != TriggerMode.BOTH) {
            return false
        }

        if (prefs.ignoreVolumeWhenMediaPlaying) {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am?.isMusicActive == true) {
                lastDownTimeMs = 0L
                return false
            }
        }

        val now = SystemClock.elapsedRealtime()
        val delta = now - lastDownTimeMs
        lastDownTimeMs = now

        if (delta in 60L..prefs.volumeWindowMs) {
            lastDownTimeMs = 0L
            RecorderForegroundService.sendCommand(
                context = this,
                action = RecorderForegroundService.ACTION_TOGGLE,
                fromShortcut = true
            )
            return true
        }

        return false
    }
}
