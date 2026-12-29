package com.sada.recorder.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.sada.recorder.MainActivity
import com.sada.recorder.R
import com.sada.recorder.SadaApp
import com.sada.recorder.data.RecorderPrefs
import com.sada.recorder.util.PermissionHelper

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!RecorderPrefs.getInstance(context).getCurrent().triggerEnabled) return
        if (!PermissionHelper.snapshot(context).allCoreGranted) return

        // On Android 14+, microphone foreground services cannot be launched directly from BOOT_COMPLETED,
        // so show a single tap notification that re-arms the service cleanly.
        val openIntent = PendingIntent.getActivity(
            context,
            90,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val notification = NotificationCompat.Builder(context, SadaApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_mic_tile)
            .setContentTitle("أعد تفعيل اختصار التسجيل السريع")
            .setContentText("اضغط مرة واحدة لإعادة تشغيل صدى بعد إعادة تشغيل الهاتف.")
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        nm.notify(1002, notification)
    }
}
