package com.sada.recorder.shortcut

import android.app.Activity
import android.os.Build
import android.os.Bundle
import com.sada.recorder.service.RecorderForegroundService

class ToggleShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(false)
        }

        RecorderForegroundService.sendCommand(
            context = this,
            action = RecorderForegroundService.ACTION_TOGGLE,
            fromShortcut = true
        )

        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
