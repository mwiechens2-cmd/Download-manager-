package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVerticalCircle
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.SwapVerticalCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.DownloadStatus
import com.example.engine.Formatters
import com.example.ui.theme.LocalDownloadXColors

enum class PrimaryNavDestination(
    val routeTag: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    DOWNLOADS("downloads", "Downloads", Icons.Rounded.SwapVerticalCircle, Icons.Outlined.SwapVerticalCircle),
    BROWSER("browser", "Browser", Icons.Rounded.Explore, Icons.Outlined.Explore),
    RECORDER("recorder", "Recorder", Icons.Rounded.FiberManualRecord, Icons.Outlined.FiberManualRecord),
    LIBRARY("library", "Library", Icons.Rounded.FolderCopy, Icons.Outlined.FolderCopy)
}

@Composable
fun DownloadXBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalDownloadXColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvasBackground)
            .drawWithCache {
                val topGlow = Brush.radialGradient(
                    colors = listOf(
                        colors.blueAccent.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.86f, size.height * 0.08f),
                    radius = size.maxDimension * 0.55f
                )
                val midBotanicalGlow = Brush.radialGradient(
                    colors = listOf(
                        colors.botanicalEmerald.copy(alpha = 0.11f),
                        colors.cyanAccent.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.12f, size.height * 0.62f),
                    radius = size.maxDimension * 0.48f
                )
                onDrawBehind {
                    drawCircle(
                        brush = topGlow,
                        radius = size.maxDimension * 0.55f,
                        center = Offset(size.width * 0.86f, size.height * 0.08f)
                    )
                    drawCircle(
                        brush = midBotanicalGlow,
                        radius = size.maxDimension * 0.48f,
                        center = Offset(size.width * 0.12f, size.height * 0.62f)
                    )
                }
            }
    ) {
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    botanicalAccent: Boolean = false,
    cornerRadius: Dp = 22.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalDownloadXColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = when {
        botanicalAccent -> Brush.linearGradient(
            listOf(
                colors.botanicalEmerald.copy(alpha = 0.65f),
                colors.cyanAccent.copy(alpha = 0.45f)
            )
        )
        highlighted -> Brush.linearGradient(
            listOf(
                colors.cyanAccent.copy(alpha = 0.65f),
                colors.blueAccent.copy(alpha = 0.45f)
            )
        )
        else -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.12f),
                colors.botanicalEmerald.copy(alpha = 0.08f)
            )
        )
    }

    Surface(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = colors.glassSurface,
        tonalElevation = 4.dp,
        shadowElevation = if (highlighted || botanicalAccent) 12.dp else 4.dp,
        border = BorderStroke(1.dp, borderBrush)
    ) {
        Box(content = content)
    }
}

@Composable
fun FuturisticTopBar(
    title: String,
    subtitle: String? = null,
    activeSpeedBytesPerSec: Long = 0L,
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {},
    onSettingsClick: (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null
) {
    val colors = LocalDownloadXColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showBackButton) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(colors.glassSurface)
                    .border(1.dp, colors.glassBorder, CircleShape)
                    .testTag("top_bar_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Navigate back",
                    tint = colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.botanicalEmerald.copy(alpha = 0.14f))
                    .border(1.dp, colors.botanicalEmerald.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                BotanicalLeafGlyph(size = 20.dp)
            }
            Spacer(modifier = Modifier.width(10.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.botanicalEmerald,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (activeSpeedBytesPerSec > 0L) {
            Surface(
                shape = RoundedCornerShape(50),
                color = colors.botanicalEmerald.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, colors.botanicalEmerald.copy(alpha = 0.45f)),
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.botanicalEmerald)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Formatters.formatSpeed(activeSpeedBytesPerSec),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.botanicalEmerald
                    )
                }
            }
        }

        trailingContent?.invoke()

        if (onSettingsClick != null) {
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(colors.glassSurface)
                    .border(1.dp, colors.glassBorder, CircleShape)
                    .testTag("open_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Open Settings",
                    tint = colors.textPrimary
                )
            }
        }
    }
}

@Composable
fun FloatingBottomNavBar(
    selected: PrimaryNavDestination,
    activeDownloadCount: Int,
    isRecording: Boolean,
    onSelect: (PrimaryNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDownloadXColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("floating_bottom_nav"),
            shape = RoundedCornerShape(28.dp),
            color = colors.glassSurfaceStrong,
            shadowElevation = 18.dp,
            tonalElevation = 8.dp,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    listOf(
                        colors.botanicalEmerald.copy(alpha = 0.40f),
                        colors.cyanAccent.copy(alpha = 0.50f),
                        colors.blueAccent.copy(alpha = 0.40f)
                    )
                )
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PrimaryNavDestination.entries.forEach { dest ->
                    val isSelected = dest == selected
                    val pillColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            colors.botanicalEmerald.copy(alpha = 0.16f)
                        } else {
                            Color.Transparent
                        },
                        label = "nav_pill_color"
                    )
                    val iconTint by animateColorAsState(
                        targetValue = when {
                            dest == PrimaryNavDestination.RECORDER && isRecording -> colors.crimsonStatus
                            isSelected -> colors.botanicalEmerald
                            else -> colors.textSecondary
                        },
                        label = "nav_icon_tint"
                    )
                    val indicatorWidth by animateDpAsState(
                        targetValue = if (isSelected) 24.dp else 0.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "nav_indicator_width"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .sizeIn(minHeight = 52.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(pillColor)
                            .clickable { onSelect(dest) }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                            .testTag("nav_${dest.routeTag}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = if (isSelected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label,
                                    tint = iconTint,
                                    modifier = Modifier.size(22.dp)
                                )
                                if (dest == PrimaryNavDestination.DOWNLOADS && activeDownloadCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(colors.botanicalEmerald)
                                    )
                                } else if (dest == PrimaryNavDestination.RECORDER && isRecording) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(colors.crimsonStatus)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = dest.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected) colors.textPrimary else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .width(indicatorWidth)
                                    .height(2.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(colors.botanicalEmerald, colors.cyanAccent)
                                        )
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatusPill(status: DownloadStatus, modifier: Modifier = Modifier) {
    val colors = LocalDownloadXColors.current
    val (label, accent) = when (status) {
        DownloadStatus.DOWNLOADING -> "ACTIVE" to colors.botanicalEmerald
        DownloadStatus.PROBING -> "PROBING" to colors.cyanAccent
        DownloadStatus.MERGING -> "MERGING" to colors.violetStream
        DownloadStatus.QUEUED -> "QUEUED" to colors.blueAccent
        DownloadStatus.PAUSED -> "PAUSED" to colors.amberStatus
        DownloadStatus.SCHEDULED -> "SCHEDULED" to colors.violetStream
        DownloadStatus.COMPLETED -> "DONE" to colors.emeraldStatus
        DownloadStatus.FAILED -> "FAILED" to colors.crimsonStatus
        DownloadStatus.CANCELLED -> "CANCELLED" to colors.textMuted
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
