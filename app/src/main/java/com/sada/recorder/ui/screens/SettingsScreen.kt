package com.sada.recorder.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sada.recorder.data.AppSettings
import com.sada.recorder.data.AudioFormatOption
import com.sada.recorder.data.AudioSourceOption
import com.sada.recorder.data.TriggerMode
import com.sada.recorder.ui.theme.SadaColors
import com.sada.recorder.util.PermissionSnapshot
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: AppSettings,
    permissions: PermissionSnapshot,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onOpenAccessibility: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SadaColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "الإعدادات والاختصار",
            color = SadaColors.TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )

        // Section 1: Shortcut trigger
        SectionCard(title = "اختصار التسجيل السريع") {
            SwitchRow(
                title = "تفعيل الاختصار في الخلفية",
                subtitle = "يُبقي خدمة المراقبة نشطة فور منح الأذونات",
                checked = settings.triggerEnabled,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(triggerEnabled = enabled) } }
            )

            Spacer(Modifier.height(10.dp))

            TriggerMode.entries.forEach { mode ->
                val selected = settings.triggerMode == mode
                OptionRow(
                    title = mode.displayName,
                    subtitle = mode.description,
                    selected = selected,
                    onClick = { onUpdateSettings { it.copy(triggerMode = mode) } }
                )
            }

            if (settings.triggerMode == TriggerMode.POWER_DOUBLE || settings.triggerMode == TriggerMode.BOTH) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "مهلة الضغط المزدوج لزر التشغيل: ${String.format(Locale.US, "%.1f", settings.powerWindowMs / 1000f)} ثانية",
                    color = SadaColors.TextPrimary,
                    fontSize = 13.sp
                )
                Slider(
                    value = settings.powerWindowMs.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(powerWindowMs = v.toLong()) } },
                    valueRange = 600f..2200f,
                    colors = SliderDefaults.colors(
                        thumbColor = SadaColors.AccentRed,
                        activeTrackColor = SadaColors.AccentRed
                    )
                )
            }

            if (settings.triggerMode == TriggerMode.VOLUME_DOWN_DOUBLE || settings.triggerMode == TriggerMode.BOTH) {
                SwitchRow(
                    title = "حماية الصوت أثناء الوسائط",
                    subtitle = "يتجاهل خفض الصوت مرتين عند تشغيل فيديو أو موسيقى",
                    checked = settings.ignoreVolumeWhenMediaPlaying,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(ignoreVolumeWhenMediaPlaying = v) } }
                )
            }

            SwitchRow(
                title = "الاهتزاز للتأكيد",
                subtitle = "اهتزة = بدء • اهتزتان = حفظ • 3 اهتزازات = خطأ",
                checked = settings.hapticsEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(hapticsEnabled = v) } }
            )

            SwitchRow(
                title = "إيقاف مؤقت تلقائي أثناء المكالمات",
                subtitle = "يحمي التسجيل ويمنع التفعيل بالخطأ من مستشعر القرب",
                checked = settings.pauseOnCall,
                onCheckedChange = { v -> onUpdateSettings { it.copy(pauseOnCall = v) } }
            )
        }

        // Section 2: Audio quality
        SectionCard(title = "جودة الصوت والصيغة") {
            AudioFormatOption.entries.forEach { fmt ->
                OptionRow(
                    title = fmt.displayName,
                    subtitle = fmt.description,
                    selected = settings.audioFormat == fmt,
                    onClick = { onUpdateSettings { it.copy(audioFormat = fmt) } }
                )
            }

            Spacer(Modifier.height(10.dp))
            Text("مصدر الصوت", color = SadaColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))

            AudioSourceOption.entries.forEach { src ->
                OptionRow(
                    title = src.displayName,
                    subtitle = src.description,
                    selected = settings.audioSource == src,
                    onClick = { onUpdateSettings { it.copy(audioSource = src) } }
                )
            }

            Spacer(Modifier.height(6.dp))
            SwitchRow(
                title = "تسجيل ستيريو (Stereo)",
                subtitle = "يستخدم ميكروفونَي الهاتف (أفضل للموسيقى والأجواء)",
                checked = settings.stereo,
                onCheckedChange = { v -> onUpdateSettings { it.copy(stereo = v) } }
            )
        }

        // Section 3: Permissions dashboard
        SectionCard(title = "حالة الأذونات والنظام") {
            PermissionRow(
                title = "الميكروفون والإشعارات والمكالمات",
                granted = permissions.allCoreGranted && permissions.hasPhoneState,
                actionLabel = "منح الآن",
                onClick = onRequestRuntimePermissions
            )
            PermissionRow(
                title = "استثناء البطارية (ضروري لسامسونج)",
                granted = permissions.ignoresBatteryOptimization,
                actionLabel = "استثناء بضغطة",
                onClick = onRequestBatteryExemption
            )
            PermissionRow(
                title = "إمكانية الوصول (اختياري لزر خفض الصوت)",
                granted = permissions.hasAccessibility,
                actionLabel = "فتح التفعيل",
                onClick = onOpenAccessibility
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SadaColors.Surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SadaColors.Border, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                color = SadaColors.AccentRed,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = SadaColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = SadaColors.TextSecondary, fontSize = 11.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SadaColors.AccentRed,
                uncheckedTrackColor = SadaColors.SurfaceElevated
            )
        )
    }
}

@Composable
private fun OptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) SadaColors.AccentRedSoft else SadaColors.SurfaceElevated)
            .border(
                1.dp,
                if (selected) SadaColors.AccentRed.copy(alpha = 0.6f) else SadaColors.Border,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) SadaColors.AccentRed else SadaColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = SadaColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = SadaColors.TextSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (granted) SadaColors.ReadyGreen else SadaColors.WarningAmber,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(title, color = SadaColors.TextPrimary, fontSize = 13.sp)
        }
        if (!granted) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(SadaColors.WarningAmberSoft)
                    .clickable(onClick = onClick)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(actionLabel, color = SadaColors.WarningAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            Text("مفعّل", color = SadaColors.ReadyGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
