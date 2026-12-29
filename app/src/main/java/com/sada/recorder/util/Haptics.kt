package com.sada.recorder.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object Haptics {
    private fun getVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun vibrateStart(context: Context) {
        val v = getVibrator(context) ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun vibrateStop(context: Context) {
        val v = getVibrator(context) ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 100, 90, 110), intArrayOf(0, 220, 0, 255), -1))
    }

    fun vibrateBookmark(context: Context) {
        val v = getVibrator(context) ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createOneShot(50, 160))
    }

    fun vibrateError(context: Context) {
        val v = getVibrator(context) ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 65, 55, 65, 55, 65), intArrayOf(0, 255, 0, 255, 0, 255), -1))
    }
}
