package com.example.ui.screens.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadWithSegments
import com.example.engine.Formatters
import com.example.ui.components.AnimatedLinearTelemetryBar
import com.example.ui.components.BotanicalGlowButton
import com.example.ui.components.BotanicalLeafGlyph
import com.example.ui.components.FuturisticTopBar
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.components.fluidPressScale
import com.example.ui.theme.LocalDownloadXColors
import com.example.ui.theme.MonoTelemetryLarge
import com.example.ui.theme.MonoTelemetryMedium
import kotlin.math.sin

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenAddSheet: (String) -> Unit,
    onOpenDownloadsTab: (Long?) -> Unit,
    onOpenSettings: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDownloadXColors.current
    val clipboard = LocalClipboardManager.current
    var quickUrl by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            FuturisticTopBar(
                title = "DownloadX",
                subtitle = "ENGINE ONLINE • ${state.settings.maxConnectionsPerDownload}X SEGMENTATION",
                activeSpeedBytesPerSec = state.totalSpeedBytesPerSec,
                onSettingsClick = onOpenSettings
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = bottomContentPadding.calculateBottomPadding() + 84.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                state.networkWarning?.let { warning ->
                    item("network_warning") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.amberStatus.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, colors.amberStatus.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Network constraint",
                                    tint = colors.amberStatus
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = warning,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.amberStatus
                                )
                            }
                        }
                    }
                }

                // Hero Live Speed & Telemetry Card
                item("hero_speed_card") {
                    HeroSpeedTelemetryCard(
                        speedBytesPerSec = state.totalSpeedBytesPerSec,
                        totalLifetimeBytes = state.totalLifetimeBytes,
                        activeCount = state.activeTasks.size,
                        completedCount = state.completedCount,
                        queuedCount = state.queuedCount
                    )
                }

                // Quick-Access Download URL Bar
                item("quick_url_field") {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "QUICK URL INGESTION",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.cyanAccent
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = quickUrl,
                                    onValueChange = { quickUrl = it },
                                    placeholder = {
                                        Text(
                                            "Paste file or stream URL...",
                                            color = colors.textMuted
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            if (quickUrl.isNotBlank()) {
                                                onOpenAddSheet(quickUrl)
                                                quickUrl = ""
                                            }
                                        }
                                    ),
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                val clip = clipboard.getText()?.text.orEmpty()
                                                if (clip.isNotBlank()) {
                                                    quickUrl = clip
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentPaste,
                                                contentDescription = "Paste clipboard URL",
                                                tint = colors.cyanAccent
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_quick_url_input"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colors.cyanAccent,
                                        unfocusedBorderColor = colors.glassBorder,
                                        focusedTextColor = colors.textPrimary,
                                        unfocusedTextColor = colors.textPrimary
                                    )
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                BotanicalGlowButton(
                                    text = "Fetch",
                                    onClick = {
                                        onOpenAddSheet(quickUrl)
                                        quickUrl = ""
                                    },
                                    showLeafGlyph = true,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                    modifier = Modifier.testTag("home_quick_download_button")
                                )
                            }
                        }
                    }
                }

                // Active Downloads Section
                item("active_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ACTIVE TRANSFERS",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "${state.activeTasks.size} RUNNING / QUEUED",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.cyanAccent
                        )
                    }
                }

                if (state.activeTasks.isEmpty()) {
                    item("empty_active") {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(colors.blueAccent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bolt,
                                        contentDescription = null,
                                        tint = colors.cyanAccent
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Engine Idle",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Paste an HTTP/HTTPS URL or capture media from the built-in Browser.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(state.activeTasks, key = { it.task.id }) { item ->
                        ActiveDownloadCompactCard(
                            item = item,
                            onClick = { onOpenDownloadsTab(item.task.id) },
                            onPause = { viewModel.pauseTask(item.task.id) },
                            onResume = { viewModel.resumeTask(item.task.id) }
                        )
                    }
                }

                // Compact Recent Activity Overview
                item("activity_header") {
                    Text(
                        text = "RECENT ACTIVITY OVERVIEW",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary
                    )
                }

                if (state.recentCompleted.isEmpty()) {
                    item("empty_recent") {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Completed downloads will appear here with verified file sizes.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    item("recent_list_card") {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                state.recentCompleted.forEach { task ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Completed",
                                            tint = colors.emeraldStatus,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = task.fileName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = Formatters.formatBytes(task.totalBytes),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Add-Download Button positioned above floating bottom navigation bar
        FloatingActionButton(
            onClick = { onOpenAddSheet("") },
            containerColor = colors.botanicalEmerald,
            contentColor = Color.Black,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 20.dp,
                    bottom = bottomContentPadding.calculateBottomPadding() + 18.dp
                )
                .fluidPressScale()
                .testTag("home_add_download_fab")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add new download",
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun HeroSpeedTelemetryCard(
    speedBytesPerSec: Long,
    totalLifetimeBytes: Long,
    activeCount: Int,
    completedCount: Int,
    queuedCount: Int
) {
    val colors = LocalDownloadXColors.current
    val (speedNum, speedUnit) = Formatters.formatSpeedSplit(speedBytesPerSec)

    val infiniteTransition = rememberInfiniteTransition(label = "wave_anim")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    GlassCard(
        highlighted = speedBytesPerSec > 0L,
        botanicalAccent = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Blended Anime & Botanical HUD Artwork Backdrop
            Image(
                painter = painterResource(id = R.drawable.img_anime_botanical_banner_1796087084431),
                contentDescription = "DownloadX cyber-botanical anime companion",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(22.dp)),
                alpha = 0.42f
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                colors.canvasBackground.copy(alpha = 0.94f),
                                colors.canvasBackground.copy(alpha = 0.72f),
                                colors.canvasBackground.copy(alpha = 0.35f)
                            )
                        )
                    )
            )

            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BotanicalLeafGlyph(size = 18.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "LIVE THROUGHPUT",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.botanicalEmerald
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.botanicalEmerald.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, colors.botanicalEmerald.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = if (speedBytesPerSec > 0L) "HYPERDRIVE" else "STANDBY",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (speedBytesPerSec > 0L) colors.botanicalEmerald else colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = speedNum,
                        style = MonoTelemetryLarge.copy(fontSize = MaterialTheme.typography.displayLarge.fontSize),
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = speedUnit,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.botanicalEmerald,
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Animated telemetry waveform
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                ) {
                    val amp = if (speedBytesPerSec > 0L) size.height * 0.34f else size.height * 0.10f
                    val midY = size.height / 2f
                    val path = Path()
                    val steps = 48
                    for (i in 0..steps) {
                        val x = (i.toFloat() / steps) * size.width
                        val y = midY + sin((i * 0.35f) + phase) * amp
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        brush = Brush.horizontalGradient(
                            listOf(colors.botanicalEmerald, colors.cyanAccent, colors.blueAccent)
                        ),
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        icon = Icons.Rounded.Storage,
                        label = "TOTAL DATA",
                        value = Formatters.formatBytes(totalLifetimeBytes),
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        icon = Icons.Rounded.ArrowDownward,
                        label = "ACTIVE",
                        value = "$activeCount",
                        modifier = Modifier.weight(0.7f)
                    )
                    StatTile(
                        icon = Icons.Rounded.CheckCircle,
                        label = "COMPLETED",
                        value = "$completedCount${if (queuedCount > 0) " (+$queuedCount)" else ""}",
                        modifier = Modifier.weight(0.9f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalDownloadXColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.04f),
        border = BorderStroke(1.dp, colors.glassBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.cyanAccent,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MonoTelemetryMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ActiveDownloadCompactCard(
    item: DownloadWithSegments,
    onClick: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit
) {
    val colors = LocalDownloadXColors.current
    val task = item.task
    val progress = if (task.totalBytes > 0L) {
        (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    GlassCard(
        highlighted = task.status == DownloadStatus.DOWNLOADING,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_active_card_${task.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(status = task.status)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${task.connectionCount}x • ${Formatters.formatBytes(task.downloadedBytes)} / ${Formatters.formatBytes(task.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                val isRunning = task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PROBING
                IconButton(
                    onClick = { if (isRunning) onPause() else onResume() },
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .background(colors.blueAccent.copy(alpha = 0.18f))
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isRunning) "Pause download" else "Resume download",
                        tint = colors.cyanAccent
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            AnimatedLinearTelemetryBar(
                progress = progress,
                indeterminate = task.status == DownloadStatus.PROBING || task.totalBytes <= 0L && task.status == DownloadStatus.DOWNLOADING,
                accentColor = if (task.status == DownloadStatus.PAUSED) colors.amberStatus else colors.cyanAccent
            )

            AnimatedVisibility(visible = task.status == DownloadStatus.DOWNLOADING) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Formatters.formatSpeed(task.speedBytesPerSec),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.cyanAccent
                    )
                    Text(
                        text = "ETA ${Formatters.formatEta(task.etaSeconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}
