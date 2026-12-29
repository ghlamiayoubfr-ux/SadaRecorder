package com.sada.recorder

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager

class SadaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val standbyChannel = NotificationChannel(
            CHANNEL_STANDBY,
            "الاستعداد للتسجيل السريع",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "يُبقي خدمة كشف الضغط المزدوج على زر التشغيل نشطة في الخلفية."
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        val recordingChannel = NotificationChannel(
            CHANNEL_RECORDING,
            "التسجيل النشط",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "يعرض حالة التسجيل الجاري وأزرار التحكم السريع."
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "تنبيهات صدى",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "إشعارات إعادة التفعيل أو الأخطاء المهمة."
        }

        manager.createNotificationChannel(standbyChannel)
        manager.createNotificationChannel(recordingChannel)
        manager.createNotificationChannel(alertChannel)
    }

    companion object {
        const val CHANNEL_STANDBY = "sada_standby"
        const val CHANNEL_RECORDING = "sada_recording"
        const val CHANNEL_ALERTS = "sada_alerts"
    }
}
