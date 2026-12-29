package com.sada.recorder.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sada.recorder.data.AppSettings
import com.sada.recorder.data.LiveRecorderState
import com.sada.recorder.data.RecorderStatus
import com.sada.recorder.data.TriggerMode
import com.sada.recorder.ui.components.LiveWaveform
import com.sada.recorder.ui.theme.SadaColors
import com.sada.recorder.util.Formatters
import com.sada.recorder.util.PermissionSnapshot

@Composable
fun RecorderScreen(
    liveState: LiveRecorderState,
    settings: AppSettings,
    permissions: PermissionSnapshot,
    onRequestPermissions: () -> Unit,
    onStartRecord: () -> Unit,
    onPauseResume: () -> Unit,
    onBookmark: () -> Unit,
    onStopSave: () -> Unit,
    onCancel: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val isRecording = liveState.status == RecorderStatus.RECORDING
    val isPaused = liveState.status == RecorderStatus.PAUSED
    val isActive = isRecording || isPaused

    val pulseTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording) 1.18f else 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SadaColors.Background)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header + status chip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "صدى",
                    color = SadaColors.TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${settings.audioFormat.shortName} • ${if (settings.stereo) "Stereo" else "Mono"}",
                    color = SadaColors.TextSecondary,
                    fontSize = 12.sp
                )
            }

            val chipActive = permissions.allCoreGranted && liveState.serviceRunning && settings.triggerEnabled
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (chipActive) SadaColors.ReadyGreenSoft else SadaColors.WarningAmberSoft)
                    .border(
                        1.dp,
                        if (chipActive) SadaColors.ReadyGreen.copy(alpha = 0.4f) else SadaColors.WarningAmber.copy(alpha = 0.4f),
                        RoundedCornerShape(50)
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (chipActive) Icons.Rounded.PowerSettingsNew else Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = if (chipActive) SadaColors.ReadyGreen else SadaColors.WarningAmber,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        !permissions.allCoreGranted -> "يلزم إذن"
                        chipActive -> "الاختصار نشط"
                        else -> "الاختصار متوقف"
                    },
                    color = if (chipActive) SadaColors.ReadyGreen else SadaColors.WarningAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Permission banner if missing
        if (!permissions.allCoreGranted) {
            Spacer(Modifier.height(14.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SadaColors.WarningAmberSoft,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SadaColors.WarningAmber.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "فعّل الأذونات لتعمل الميزة تلقائياً",
                            color = SadaColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "الميكروفون والإشعارات فقط، ثم يبدأ الاستماع لزر التشغيل فوراً.",
                            color = SadaColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = onRequestPermissions,
                        colors = ButtonDefaults.buttonColors(containerColor = SadaColors.WarningAmber),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("تفعيل", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Feedback banner
        val bannerText = liveState.lastError ?: liveState.lastMessage
        if (bannerText != null) {
            Spacer(Modifier.height(12.dp))
            val isErr = liveState.lastError != null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isErr) SadaColors.AccentRedSoft else SadaColors.SurfaceElevated)
                    .border(
                        1.dp,
                        if (isErr) SadaColors.AccentRed.copy(alpha = 0.4f) else SadaColors.Border,
                        RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isErr) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = if (isErr) SadaColors.AccentRed else SadaColors.ReadyGreen,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = bannerText,
                    color = SadaColors.TextPrimary,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismissBanner, modifier = Modifier.size(24.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "إغلاق",
                        tint = SadaColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))

        // Status subtitle
        Text(
            text = when (liveState.status) {
                RecorderStatus.RECORDING -> "● جاري التسجيل بجودة عالية"
                RecorderStatus.PAUSED -> "متوقف مؤقتاً"
                RecorderStatus.IDLE -> "جاهز للتسجيل الفوري"
            },
            color = when (liveState.status) {
                RecorderStatus.RECORDING -> SadaColors.AccentRed
                RecorderStatus.PAUSED -> SadaColors.WarningAmber
                RecorderStatus.IDLE -> SadaColors.TextSecondary
            },
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(Modifier.height(10.dp))

        // Digital timer
        Text(
            text = Formatters.durationWithTenths(liveState.elapsedMs),
            color = SadaColors.TextPrimary,
            fontSize = 48.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )

        if (liveState.activeAudioSourceLabel.isNotEmpty() && isActive) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "مصدر الصوت: ${liveState.activeAudioSourceLabel}",
                color = SadaColors.TextSecondary,
                fontSize = 12.sp
            )
        }

        Spacer(Modifier.height(22.dp))

        // Live waveform card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(SadaColors.Surface)
                .border(1.dp, SadaColors.Border, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            LiveWaveform(
                amplitudes = liveState.liveAmplitudes,
                isRecording = isRecording,
                isPaused = isPaused
            )
        }

        if (liveState.bookmarksMs.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "العلامات الزمنية: ${liveState.bookmarksMs.size} (${liveState.bookmarksMs.takeLast(3).joinToString(" • ") { Formatters.duration(it) }})",
                color = SadaColors.BookmarkBlue,
                fontSize = 12.sp
            )
        }

        Spacer(Modifier.weight(1f))

        // Controls row
        if (isActive) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleActionButton(
                    icon = Icons.Rounded.Close,
                    label = "إلغاء",
                    tint = SadaColors.TextSecondary,
                    bg = SadaColors.SurfaceElevated,
                    onClick = onCancel
                )
                CircleActionButton(
                    icon = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    label = if (isPaused) "استئناف" else "مؤقت",
                    tint = SadaColors.WarningAmber,
                    bg = SadaColors.WarningAmberSoft,
                    onClick = onPauseResume
                )
                // Primary Stop & Save button
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(SadaColors.AccentRedSoft)
                    )
                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .background(SadaColors.AccentRed)
                            .clickable(onClick = onStopSave),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "حفظ التسجيل",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                CircleActionButton(
                    icon = Icons.Rounded.BookmarkAdd,
                    label = "علامة",
                    tint = SadaColors.BookmarkBlue,
                    bg = SadaColors.BookmarkBlueSoft,
                    onClick = onBookmark
                )
            }
        } else {
            // Big Idle Record Button
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .clip(CircleShape)
                        .background(SadaColors.AccentRedSoft)
                        .border(1.dp, SadaColors.AccentRed.copy(alpha = 0.25f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(SadaColors.AccentRed)
                        .clickable {
                            if (permissions.hasMic) onStartRecord() else onRequestPermissions()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "بدء التسجيل",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Shortcut guide card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SadaColors.Surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, SadaColors.Border, RoundedCornerShape(16.dp))
        ) {
            Text(
                text = when (settings.triggerMode) {
                    TriggerMode.POWER_DOUBLE -> "الاختصار السريع: اضغط زر التشغيل مرتين متتاليتين (خلال ${String.format(java.util.Locale.US, "%.1f", settings.powerWindowMs / 1000f)} ث) لبدء التسجيل أو حفظه — حتى والشاشة مغلقة."
                    TriggerMode.VOLUME_DOWN_DOUBLE -> "الاختصار السريع: اضغط زر خفض الصوت مرتين متتاليتين لبدء أو إيقاف التسجيل دون لمس الشاشة."
                    TriggerMode.BOTH -> "الاختصار السريع: اضغط زر التشغيل مرتين (أو خفض الصوت مرتين) لبدء التسجيل أو حفظه."
                },
                color = SadaColors.TextSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun CircleActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(bg)
                .border(1.dp, tint.copy(alpha = 0.25f), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(text = label, color = SadaColors.TextSecondary, fontSize = 11.sp)
    }
}
