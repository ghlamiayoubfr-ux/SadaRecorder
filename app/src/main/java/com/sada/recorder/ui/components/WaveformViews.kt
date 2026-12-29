package com.sada.recorder.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sada.recorder.ui.theme.SadaColors

@Composable
fun LiveWaveform(
    amplitudes: List<Float>,
    isRecording: Boolean,
    isPaused: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 88.dp
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val barCount = 44
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        val centerY = size.height / 2f
        val maxBarHeight = size.height * 0.88f
        val activeColor = when {
            isRecording -> SadaColors.AccentRed
            isPaused -> SadaColors.WarningAmber
            else -> SadaColors.Border
        }

        val padded = if (amplitudes.size >= barCount) {
            amplitudes.takeLast(barCount)
        } else {
            List(barCount - amplitudes.size) { 0.05f } + amplitudes
        }

        padded.forEachIndexed { index, raw ->
            val value = if (isRecording || isPaused) raw.coerceIn(0.05f, 1f) else 0.06f
            val h = (value * maxBarHeight).coerceAtLeast(5.dp.toPx())
            val x = index * (barWidth + gap)
            val alpha = if (isRecording) (0.35f + (index.toFloat() / barCount) * 0.65f) else 0.45f
            drawRoundRect(
                color = activeColor.copy(alpha = alpha),
                topLeft = Offset(x, centerY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun PlaybackWaveform(
    peaks: List<Float>,
    progress: Float,
    bookmarksRatio: List<Float>,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 54.dp
) {
    val safePeaks = if (peaks.isEmpty()) List(48) { 0.16f } else peaks
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(safePeaks) {
                detectTapGestures { offset ->
                    val ratio = (offset.x / size.width).coerceIn(0f, 1f)
                    onSeek(ratio)
                }
            }
    ) {
        val count = safePeaks.size
        val gap = 3.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val centerY = size.height / 2f
        val maxH = size.height * 0.85f

        safePeaks.forEachIndexed { idx, value ->
            val h = (value.coerceIn(0.08f, 1f) * maxH).coerceAtLeast(4.dp.toPx())
            val x = idx * (barWidth + gap)
            val barRatio = idx.toFloat() / count.coerceAtLeast(1)
            val color: Color = if (barRatio <= progress) SadaColors.AccentRed else SadaColors.Border
            drawRoundRect(
                color = color,
                topLeft = Offset(x, centerY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }

        // Bookmark markers
        bookmarksRatio.forEach { ratio ->
            val bx = (ratio.coerceIn(0f, 1f) * size.width)
            drawLine(
                color = SadaColors.BookmarkBlue,
                start = Offset(bx, 0f),
                end = Offset(bx, size.height),
                strokeWidth = 2.dp.toPx()
            )
            drawCircle(
                color = SadaColors.BookmarkBlue,
                radius = 4.dp.toPx(),
                center = Offset(bx, 4.dp.toPx())
            )
        }
    }
}
