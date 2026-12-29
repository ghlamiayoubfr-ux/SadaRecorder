package com.sada.recorder.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    fun duration(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun durationWithTenths(ms: Long): String {
        val totalTenths = (ms / 100L).coerceAtLeast(0L)
        val tenths = totalTenths % 10L
        val totalSeconds = totalTenths / 10L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }

    fun fileSize(bytes: Long): String {
        return when {
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
            bytes >= 1024L -> String.format(Locale.US, "%d KB", bytes / 1024L)
            else -> "$bytes B"
        }
    }

    fun dateTime(ms: Long): String {
        val fmt = SimpleDateFormat("yyyy/MM/dd • HH:mm", Locale.US)
        return fmt.format(Date(ms))
    }
}
