package com.sada.recorder.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sada.recorder.data.RecordingItem
import com.sada.recorder.ui.components.PlaybackWaveform
import com.sada.recorder.ui.theme.SadaColors
import com.sada.recorder.util.Formatters

data class PlaybackState(
    val activeId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f
)

@Composable
fun LibraryScreen(
    recordings: List<RecordingItem>,
    playback: PlaybackState,
    onPlayToggle: (RecordingItem) -> Unit,
    onSeek: (RecordingItem, Float) -> Unit,
    onSeekToMs: (RecordingItem, Long) -> Unit,
    onChangeSpeed: (Float) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onShare: (RecordingItem) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<RecordingItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<RecordingItem?>(null) }

    val filtered = remember(recordings, query) {
        if (query.isBlank()) recordings
        else recordings.filter { it.title.contains(query, ignoreCase = true) || it.format.contains(query, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SadaColors.Background)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "التسجيلات",
                color = SadaColors.TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${recordings.size} ملف",
                color = SadaColors.TextSecondary,
                fontSize = 13.sp
            )
        }

        Spacer(Modifier.height(14.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("ابحث في تسجيلاتك…", color = SadaColors.TextSecondary) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = SadaColors.TextSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SadaColors.Surface,
                unfocusedContainerColor = SadaColors.Surface,
                focusedBorderColor = SadaColors.AccentRed,
                unfocusedBorderColor = SadaColors.Border,
                focusedTextColor = SadaColors.TextPrimary,
                unfocusedTextColor = SadaColors.TextPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(14.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = SadaColors.Border,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (recordings.isEmpty()) "لا توجد تسجيلات بعد" else "لا توجد نتائج مطابقة",
                        color = SadaColors.TextSecondary,
                        fontSize = 15.sp
                    )
                    if (recordings.isEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "اضغط زر التشغيل مرتين لبدء أول تسجيل",
                            color = SadaColors.TextSecondary.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 18.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    val isSelected = playback.activeId == item.id
                    val isPlaying = isSelected && playback.isPlaying
                    val dur = if (isSelected && playback.durationMs > 0) playback.durationMs else item.durationMs.coerceAtLeast(1L)
                    val progress = if (isSelected) (playback.positionMs.toFloat() / dur).coerceIn(0f, 1f) else 0f

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SadaColors.Surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (isSelected) SadaColors.AccentRed.copy(alpha = 0.5f) else SadaColors.Border,
                                RoundedCornerShape(18.dp)
                            )
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(if (isPlaying) SadaColors.AccentRed else SadaColors.SurfaceElevated)
                                        .border(1.dp, if (isPlaying) SadaColors.AccentRed else SadaColors.Border, CircleShape)
                                        .clickable { onPlayToggle(item) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "تشغيل",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                Spacer(Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = SadaColors.TextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "${Formatters.dateTime(item.createdAtMs)} • ${item.format} • ${Formatters.fileSize(item.sizeBytes)}",
                                        color = SadaColors.TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }

                                Text(
                                    text = Formatters.duration(dur),
                                    color = if (isSelected) SadaColors.AccentRed else SadaColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            if (isSelected) {
                                Spacer(Modifier.height(12.dp))
                                PlaybackWaveform(
                                    peaks = item.waveformPeaks,
                                    progress = progress,
                                    bookmarksRatio = item.bookmarksMs.map { (it.toFloat() / dur).coerceIn(0f, 1f) },
                                    onSeek = { ratio -> onSeek(item, ratio) }
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = Formatters.duration(playback.positionMs),
                                        color = SadaColors.TextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                            val activeSpd = kotlin.math.abs(playback.speed - spd) < 0.05f
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (activeSpd) SadaColors.AccentRedSoft else SadaColors.SurfaceElevated)
                                                    .border(
                                                        1.dp,
                                                        if (activeSpd) SadaColors.AccentRed else SadaColors.Border,
                                                        RoundedCornerShape(8.dp)
                                                    )
                                                    .clickable { onChangeSpeed(spd) }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = "${spd}x",
                                                    color = if (activeSpd) SadaColors.AccentRed else SadaColors.TextSecondary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }

                                if (item.bookmarksMs.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        item.bookmarksMs.forEachIndexed { idx, markMs ->
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(SadaColors.BookmarkBlueSoft)
                                                    .clickable { onSeekToMs(item, markMs) }
                                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Rounded.Bookmark, null, tint = SadaColors.BookmarkBlue, modifier = Modifier.size(13.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = "علامة ${idx + 1} • ${Formatters.duration(markMs)}",
                                                    color = SadaColors.BookmarkBlue,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(
                                    onClick = {
                                        renameTarget = item
                                        renameText = item.title
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, "إعادة تسمية", tint = SadaColors.TextSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onShare(item) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.Share, "مشاركة", tint = SadaColors.BookmarkBlue, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deleteTarget = item }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.Delete, "حذف", tint = SadaColors.AccentRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = SadaColors.SurfaceElevated,
            title = { Text("إعادة تسمية التسجيل", color = SadaColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SadaColors.AccentRed,
                        unfocusedBorderColor = SadaColors.Border,
                        focusedTextColor = SadaColors.TextPrimary,
                        unfocusedTextColor = SadaColors.TextPrimary
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(target.id, renameText)
                    renameTarget = null
                }) {
                    Text("حفظ", color = SadaColors.AccentRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("إلغاء", color = SadaColors.TextSecondary)
                }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = SadaColors.SurfaceElevated,
            title = { Text("حذف التسجيل؟", color = SadaColors.TextPrimary) },
            text = { Text("سيتم حذف «${target.title}» نهائياً من الهاتف.", color = SadaColors.TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(target.id)
                    deleteTarget = null
                }) {
                    Text("حذف", color = SadaColors.AccentRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("إلغاء", color = SadaColors.TextSecondary)
                }
            }
        )
    }
}
