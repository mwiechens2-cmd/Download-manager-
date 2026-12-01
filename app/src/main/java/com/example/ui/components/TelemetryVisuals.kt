package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.DownloadSegmentEntity
import com.example.data.model.DownloadStatus
import com.example.engine.Formatters
import com.example.ui.theme.LocalDownloadXColors
import com.example.ui.theme.MonoTelemetryLarge
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AnimatedDownloadRing(
    progress: Float,
    status: DownloadStatus,
    speedBytesPerSec: Long,
    modifier: Modifier = Modifier,
    ringSize: Dp = 186.dp
) {
    val colors = LocalDownloadXColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "ring_progress"
    )
    val infiniteTransition = rememberInfiniteTransition(label = "ring_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    val sweepRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200)
        ),
        label = "indeterminate_sweep"
    )

    val ringAccent = when (status) {
        DownloadStatus.COMPLETED -> colors.emeraldStatus
        DownloadStatus.PAUSED -> colors.amberStatus
        DownloadStatus.FAILED -> colors.crimsonStatus
        DownloadStatus.MERGING -> colors.violetStream
        else -> colors.botanicalEmerald
    }

    Box(
        modifier = modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(ringSize)) {
            val strokePx = 12.dp.toPx()
            val inset = strokePx + 6.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Outer subtle telemetry ring
            drawCircle(
                color = colors.glassBorder,
                radius = size.minDimension / 2f - 2.dp.toPx(),
                style = Stroke(width = 1.dp.toPx())
            )

            // Track
            drawArc(
                color = Color.White.copy(alpha = 0.08f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            val activeSweep = if (status == DownloadStatus.PROBING ||
                (status == DownloadStatus.DOWNLOADING && animatedProgress <= 0.001f)
            ) {
                75f
            } else {
                animatedProgress * 360f
            }
            val startAngle = if (status == DownloadStatus.PROBING ||
                (status == DownloadStatus.DOWNLOADING && animatedProgress <= 0.001f)
            ) {
                sweepRotation - 90f
            } else {
                -90f
            }

            if (activeSweep > 0.5f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(
                            colors.blueAccent,
                            colors.botanicalEmerald,
                            colors.cyanAccent,
                            colors.blueAccent
                        )
                    ),
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                if (status == DownloadStatus.DOWNLOADING) {
                    val angleRad = Math.toRadians((startAngle + activeSweep).toDouble())
                    val radius = arcSize.width / 2f
                    val cx = size.width / 2f + (radius * cos(angleRad)).toFloat()
                    val cy = size.height / 2f + (radius * sin(angleRad)).toFloat()
                    drawCircle(
                        color = ringAccent.copy(alpha = pulseAlpha),
                        radius = 7.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val pct = (animatedProgress * 100f).toInt()
            Text(
                text = if (status == DownloadStatus.PROBING) "..." else "$pct%",
                style = MonoTelemetryLarge,
                color = colors.textPrimary
            )
            Text(
                text = if (status == DownloadStatus.DOWNLOADING) {
                    Formatters.formatSpeed(speedBytesPerSec)
                } else {
                    status.name
                },
                style = MaterialTheme.typography.labelMedium,
                color = ringAccent
            )
        }
    }
}

@Composable
fun SegmentProgressGrid(
    segments: List<DownloadSegmentEntity>,
    modifier: Modifier = Modifier
) {
    val colors = LocalDownloadXColors.current
    if (segments.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SEGMENT PIPELINE (${segments.size})",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            val completedCount = segments.count { it.completed }
            Text(
                text = "$completedCount / ${segments.size} COMPLETE",
                style = MaterialTheme.typography.labelSmall,
                color = colors.cyanAccent
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        // Unified segmented ribbon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, colors.glassBorder, RoundedCornerShape(8.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            segments.sortedBy { it.segmentIndex }.forEach { seg ->
                val segFraction = when {
                    seg.completed -> 1f
                    seg.endByte > seg.startByte -> {
                        val len = (seg.endByte - seg.startByte + 1).toFloat()
                        val done = (seg.currentByte - seg.startByte).coerceAtLeast(0L).toFloat()
                        (done / len).coerceIn(0f, 1f)
                    }
                    else -> 0.15f
                }
                val animSeg by animateFloatAsState(
                    targetValue = segFraction,
                    animationSpec = tween(250),
                    label = "seg_${seg.segmentIndex}"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animSeg)
                            .height(10.dp)
                            .background(
                                brush = Brush.horizontalGradient(
                                    if (seg.completed) {
                                        listOf(colors.emeraldStatus, colors.cyanAccent)
                                    } else {
                                        listOf(colors.blueAccent, colors.cyanAccent)
                                    }
                                )
                            )
                    )
                }
            }
        }
    }
}

@Composable
fun AnimatedLinearTelemetryBar(
    progress: Float,
    indeterminate: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalDownloadXColors.current
    val animProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(300),
        label = "linear_bar"
    )
    val infiniteTransition = rememberInfiniteTransition(label = "indet_bar")
    val shimmerX by infiniteTransition.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(tween(1300)),
        label = "shimmer_x"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.08f))
    ) {
        if (indeterminate) {
            val segW = size.width * 0.35f
            val left = size.width * shimmerX
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, accentColor, colors.cyanAccent, Color.Transparent),
                    startX = left,
                    endX = left + segW
                ),
                topLeft = Offset(left, 0f),
                size = Size(segW, size.height)
            )
        } else {
            val fillW = size.width * animProgress
            if (fillW > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(listOf(colors.blueAccent, accentColor)),
                    topLeft = Offset.Zero,
                    size = Size(fillW, size.height)
                )
            }
        }
    }
}
