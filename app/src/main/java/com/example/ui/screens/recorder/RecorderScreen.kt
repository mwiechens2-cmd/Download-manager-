package com.example.ui.screens.recorder

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.RecorderAudioSource
import com.example.data.model.RecorderFps
import com.example.data.model.RecorderResolution
import com.example.engine.Formatters
import com.example.service.ScreenRecordService
import com.example.ui.components.FuturisticTopBar
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalDownloadXColors
import com.example.ui.theme.MonoTelemetryLarge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecorderScreen(
    viewModel: RecorderViewModel,
    onOpenLibraryTab: () -> Unit,
    onOpenSettings: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDownloadXColors.current
    val context = LocalContext.current
    var permissionNotice by remember { mutableStateOf<String?>(null) }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val startIntent = Intent(context, ScreenRecordService::class.java).apply {
                action = ScreenRecordService.ACTION_START
                putExtra(ScreenRecordService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenRecordService.EXTRA_RESULT_DATA, result.data)
                putExtra(ScreenRecordService.EXTRA_AUDIO_SOURCE, state.audioSource.name)
                putExtra(ScreenRecordService.EXTRA_RESOLUTION, state.resolution.name)
                putExtra(ScreenRecordService.EXTRA_FPS, state.fps.name)
            }
            ContextCompat.startForegroundService(context, startIntent)
        } else {
            permissionNotice = "MediaProjection capture consent was declined."
        }
    }

    fun launchProjectionPrompt() {
        permissionNotice = null
        val pm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(pm.createScreenCaptureIntent())
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchProjectionPrompt()
        } else {
            permissionNotice = "Microphone permission is required for mic audio recording."
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val needsMic = state.audioSource == RecorderAudioSource.MICROPHONE ||
            state.audioSource == RecorderAudioSource.MIC_AND_SYSTEM
        if (needsMic && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            launchProjectionPrompt()
        }
    }

    fun startRecordingFlow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        val needsMic = state.audioSource == RecorderAudioSource.MICROPHONE ||
            state.audioSource == RecorderAudioSource.MIC_AND_SYSTEM
        if (needsMic && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        launchProjectionPrompt()
    }

    fun stopRecordingFlow() {
        val stopIntent = Intent(context, ScreenRecordService::class.java).apply {
            action = ScreenRecordService.ACTION_STOP
        }
        context.startService(stopIntent)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "rec_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_scale"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        FuturisticTopBar(
            title = "Stream Recorder",
            subtitle = "MEDIAPROJECTION CAPTURE ENGINE",
            onSettingsClick = onOpenSettings
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 6.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Recording Control Deck
            item("recorder_hero") {
                val isRec = state.liveState.isRecording
                GlassCard(
                    highlighted = isRec,
                    botanicalAccent = !isRec,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.foundation.Image(
                                    painter = androidx.compose.ui.res.painterResource(
                                        id = com.example.R.drawable.img_anime_recorder_pilot_1796087097590
                                    ),
                                    contentDescription = "Recorder pilot avatar",
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, colors.botanicalEmerald.copy(alpha = 0.6f), CircleShape)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = if (isRec) "CAPTURE LIVE" else "PILOT STANDBY",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isRec) colors.crimsonStatus else colors.botanicalEmerald
                                )
                            }
                            com.example.ui.components.BotanicalLeafGlyph(size = 18.dp)
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = Formatters.formatDuration(state.liveState.elapsedMillis),
                            style = MonoTelemetryLarge.copy(fontSize = MaterialTheme.typography.displayLarge.fontSize),
                            color = colors.textPrimary
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        Box(
                            modifier = Modifier.size(144.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.size(144.dp)) {
                                val outerRadius = (size.minDimension / 2f) * (if (isRec) pulseScale * 0.9f else 0.92f)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        listOf(
                                            (if (isRec) colors.crimsonStatus else colors.cyanAccent).copy(alpha = 0.28f),
                                            Color.Transparent
                                        )
                                    ),
                                    radius = outerRadius
                                )
                                drawCircle(
                                    color = (if (isRec) colors.crimsonStatus else colors.blueAccent).copy(alpha = 0.5f),
                                    radius = size.minDimension / 2f - 8.dp.toPx(),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }

                            Surface(
                                shape = CircleShape,
                                color = if (isRec) colors.crimsonStatus else colors.blueAccent,
                                shadowElevation = 14.dp,
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                    .clickable {
                                        if (isRec) stopRecordingFlow() else startRecordingFlow()
                                    }
                                    .testTag("recorder_primary_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isRec) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                                        contentDescription = if (isRec) "Stop recording" else "Start recording",
                                        tint = Color.White,
                                        modifier = Modifier.size(42.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = if (isRec) {
                                state.liveState.activeFileName ?: "Recording screen..."
                            } else {
                                "${state.resolution.label} • ${state.fps.label} • ${state.audioSource.label}"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )

                        AnimatedVisibility(visible = permissionNotice != null || state.liveState.errorMessage != null || state.liveState.infoMessage != null) {
                            val msg = permissionNotice ?: state.liveState.errorMessage ?: state.liveState.infoMessage.orEmpty()
                            val isErr = permissionNotice != null || state.liveState.errorMessage != null
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isErr) colors.crimsonStatus else colors.emeraldStatus,
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        }
                    }
                }
            }

            // Audio Source Controls
            item("audio_source_panel") {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = colors.cyanAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("AUDIO SOURCE", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RecorderAudioSource.entries.forEach { src ->
                                val icon = when (src) {
                                    RecorderAudioSource.MUTE -> Icons.Rounded.MicOff
                                    RecorderAudioSource.MICROPHONE -> Icons.Rounded.Mic
                                    RecorderAudioSource.SYSTEM_AUDIO -> Icons.Rounded.VolumeUp
                                    RecorderAudioSource.MIC_AND_SYSTEM -> Icons.Rounded.GraphicEq
                                }
                                FilterChip(
                                    selected = state.audioSource == src,
                                    enabled = !state.liveState.isRecording,
                                    onClick = { viewModel.selectAudioSource(src) },
                                    leadingIcon = {
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    label = { Text(src.label) },
                                    modifier = Modifier.testTag("audio_src_${src.name.lowercase()}"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.blueAccent.copy(alpha = 0.25f),
                                        selectedLabelColor = colors.cyanAccent,
                                        selectedLeadingIconColor = colors.cyanAccent
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Resolution & Frame Rate Controls
            item("video_quality_panel") {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.HighQuality, contentDescription = null, tint = colors.cyanAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("RESOLUTION", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RecorderResolution.entries.forEach { res ->
                                FilterChip(
                                    selected = state.resolution == res,
                                    enabled = !state.liveState.isRecording,
                                    onClick = { viewModel.selectResolution(res) },
                                    label = { Text(res.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.blueAccent.copy(alpha = 0.25f),
                                        selectedLabelColor = colors.cyanAccent
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = colors.cyanAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("FRAME RATE", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RecorderFps.entries.forEach { fps ->
                                FilterChip(
                                    selected = state.fps == fps,
                                    enabled = !state.liveState.isRecording,
                                    onClick = { viewModel.selectFps(fps) },
                                    label = { Text(fps.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.blueAccent.copy(alpha = 0.25f),
                                        selectedLabelColor = colors.cyanAccent
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Recent Recordings
            if (state.recentRecordings.isNotEmpty()) {
                item("recent_recordings_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("RECENT RECORDINGS", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                        Text(
                            text = "Open Library →",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.cyanAccent,
                            modifier = Modifier.clickable(onClick = onOpenLibraryTab)
                        )
                    }
                }
                items(state.recentRecordings, key = { it.id }) { rec ->
                    GlassCard(onClick = onOpenLibraryTab, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play recording", tint = colors.cyanAccent)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${Formatters.formatDuration(rec.durationMillis)} • ${Formatters.formatBytes(rec.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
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
