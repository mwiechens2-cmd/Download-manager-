package com.example.ui.screens.downloads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadWithSegments
import com.example.engine.Formatters
import com.example.ui.components.AnimatedDownloadRing
import com.example.ui.components.AnimatedLinearTelemetryBar
import com.example.ui.components.FuturisticTopBar
import com.example.ui.components.GlassCard
import com.example.ui.components.SegmentProgressGrid
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalDownloadXColors
import com.example.ui.theme.MonoTelemetryMedium

@Composable
fun DownloadsScreen(
    viewModel: DownloadsViewModel,
    initialFocusTaskId: Long?,
    onOpenAddSheet: () -> Unit,
    onOpenSettings: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDownloadXColors.current

    LaunchedEffect(initialFocusTaskId) {
        if (initialFocusTaskId != null && initialFocusTaskId > 0L) {
            viewModel.focusTask(initialFocusTaskId)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FuturisticTopBar(
            title = "Downloads",
            subtitle = "QUEUE & SEGMENT TELEMETRY",
            activeSpeedBytesPerSec = state.totalSpeed,
            onSettingsClick = onOpenSettings,
            trailingContent = {
                IconButton(
                    onClick = onOpenAddSheet,
                    modifier = Modifier.testTag("downloads_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "New download",
                        tint = colors.cyanAccent
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Large Animated Progress Ring & Focused Task Inspector
            state.focusedItem?.let { focused ->
                item("focused_inspector") {
                    FocusedDownloadInspectorCard(
                        item = focused,
                        onPause = { viewModel.pause(focused.task.id) },
                        onResume = { viewModel.resume(focused.task.id) },
                        onRetry = { viewModel.retry(focused.task.id) },
                        onCancel = { viewModel.cancel(focused.task.id, deleteRecord = false) },
                        onSchedule15m = { viewModel.schedule(focused.task.id, 15L) }
                    )
                }
            }

            // Tab Filter & Global Queue Actions
            item("queue_tabs") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DownloadsFilterTab.entries.forEach { tab ->
                            val count = when (tab) {
                                DownloadsFilterTab.ACTIVE -> state.activeItems.size
                                DownloadsFilterTab.SCHEDULED -> state.scheduledItems.size
                                DownloadsFilterTab.HISTORY -> state.historyItems.size
                            }
                            FilterChip(
                                selected = state.selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                label = { Text("${tab.label} ($count)") },
                                modifier = Modifier.testTag("downloads_tab_${tab.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.blueAccent.copy(alpha = 0.25f),
                                    selectedLabelColor = colors.cyanAccent
                                )
                            )
                        }
                    }

                    if (state.selectedTab == DownloadsFilterTab.HISTORY && state.historyItems.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.clearHistory() },
                            modifier = Modifier.testTag("clear_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear history",
                                tint = colors.crimsonStatus
                            )
                        }
                    }
                }
            }

            if (state.selectedTab == DownloadsFilterTab.ACTIVE && state.activeItems.size > 1) {
                item("batch_controls") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.pauseAll() },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.amberStatus.copy(alpha = 0.45f))
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null, tint = colors.amberStatus)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pause All", color = colors.amberStatus)
                        }
                        OutlinedButton(
                            onClick = { viewModel.resumeAll() },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.cyanAccent.copy(alpha = 0.45f))
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colors.cyanAccent)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Resume All", color = colors.cyanAccent)
                        }
                    }
                }
            }

            val displayedList = when (state.selectedTab) {
                DownloadsFilterTab.ACTIVE -> state.activeItems
                DownloadsFilterTab.SCHEDULED -> state.scheduledItems
                DownloadsFilterTab.HISTORY -> state.historyItems
            }

            if (displayedList.isEmpty()) {
                item("empty_queue_tab") {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No ${state.selectedTab.label.lowercase()} transfers",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Tap + above to probe a URL or schedule a multi-connection download.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(displayedList, key = { it.task.id }) { item ->
                    DownloadQueueRowCard(
                        item = item,
                        isFocused = item.task.id == state.selectedTaskId,
                        onSelect = { viewModel.focusTask(item.task.id) },
                        onPause = { viewModel.pause(item.task.id) },
                        onResume = { viewModel.resume(item.task.id) },
                        onRetry = { viewModel.retry(item.task.id) },
                        onDelete = { viewModel.cancel(item.task.id, deleteRecord = true) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusedDownloadInspectorCard(
    item: DownloadWithSegments,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onSchedule15m: () -> Unit
) {
    val colors = LocalDownloadXColors.current
    val task = item.task
    val progress = if (task.totalBytes > 0L) {
        (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else if (task.status == DownloadStatus.COMPLETED) 1f else 0f

    GlassCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.fileName,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(status = task.status)
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.blueAccent.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "${task.connectionCount}x ${if (task.supportsRanges) "RANGE" else "SINGLE"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.cyanAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            AnimatedDownloadRing(
                progress = progress,
                status = task.status,
                speedBytesPerSec = task.speedBytesPerSec,
                ringSize = 178.dp
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MetricCol(
                    label = "TRANSFERRED",
                    value = "${Formatters.formatBytes(task.downloadedBytes)} / ${Formatters.formatBytes(task.totalBytes)}"
                )
                MetricCol(
                    label = "ETA REMAINING",
                    value = Formatters.formatEta(task.etaSeconds)
                )
            }

            if (item.segments.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                SegmentProgressGrid(segments = item.segments)
            }

            task.errorMessage?.let { err ->
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (task.status == DownloadStatus.FAILED) colors.crimsonStatus else colors.amberStatus
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val isRunning = task.status == DownloadStatus.DOWNLOADING ||
                    task.status == DownloadStatus.PROBING ||
                    task.status == DownloadStatus.QUEUED

                when {
                    isRunning -> {
                        Button(
                            onClick = onPause,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("focused_pause_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.amberStatus,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pause")
                        }
                    }
                    task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.SCHEDULED -> {
                        Button(
                            onClick = onResume,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("focused_resume_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.blueAccent,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Resume")
                        }
                    }
                    task.status == DownloadStatus.FAILED || task.status == DownloadStatus.CANCELLED -> {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("focused_retry_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.cyanAccent,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                }

                if (task.status != DownloadStatus.COMPLETED && task.status != DownloadStatus.CANCELLED) {
                    OutlinedButton(
                        onClick = onSchedule15m,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("focused_schedule_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.violetStream.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            Icons.Rounded.Schedule,
                            contentDescription = "Schedule +15m",
                            tint = colors.violetStream
                        )
                    }

                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("focused_cancel_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.crimsonStatus.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            Icons.Rounded.Cancel,
                            contentDescription = "Cancel download",
                            tint = colors.crimsonStatus
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCol(label: String, value: String) {
    val colors = LocalDownloadXColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MonoTelemetryMedium,
            color = colors.textPrimary
        )
    }
}

@Composable
private fun DownloadQueueRowCard(
    item: DownloadWithSegments,
    isFocused: Boolean,
    onSelect: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalDownloadXColors.current
    val task = item.task
    val progress = if (task.totalBytes > 0L) {
        (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else if (task.status == DownloadStatus.COMPLETED) 1f else 0f

    GlassCard(
        highlighted = isFocused,
        onClick = onSelect,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("queue_row_${task.id}")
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
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(status = task.status)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${task.connectionCount}x • ${Formatters.formatBytes(task.downloadedBytes)} / ${Formatters.formatBytes(task.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }

                when (task.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.PROBING, DownloadStatus.QUEUED -> {
                        IconButton(onClick = onPause) {
                            Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = colors.amberStatus)
                        }
                    }
                    DownloadStatus.PAUSED, DownloadStatus.SCHEDULED -> {
                        IconButton(onClick = onResume) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = colors.cyanAccent)
                        }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        IconButton(onClick = onRetry) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = colors.cyanAccent)
                        }
                    }
                    else -> {}
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Cancel,
                        contentDescription = "Remove task",
                        tint = colors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            AnimatedLinearTelemetryBar(
                progress = progress,
                indeterminate = task.status == DownloadStatus.PROBING,
                accentColor = when (task.status) {
                    DownloadStatus.COMPLETED -> colors.emeraldStatus
                    DownloadStatus.PAUSED -> colors.amberStatus
                    DownloadStatus.FAILED -> colors.crimsonStatus
                    else -> colors.cyanAccent
                }
            )
        }
    }
}
