package com.example.ui.components

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.example.ui.theme.LocalDownloadXColors
import java.util.Locale

data class PlayerTrackOption(
    val id: String,
    val label: String,
    val group: TrackGroup,
    val trackIndex: Int,
    val isSelected: Boolean
)

data class PlayerTracksSnapshot(
    val videoTracks: List<PlayerTrackOption> = emptyList(),
    val audioTracks: List<PlayerTrackOption> = emptyList(),
    val textTracks: List<PlayerTrackOption> = emptyList(),
    val hasManualVideoOverride: Boolean = false,
    val isSubtitlesDisabled: Boolean = false
)

@OptIn(UnstableApi::class)
fun extractPlayerTracks(
    tracks: Tracks,
    parameters: TrackSelectionParameters
): PlayerTracksSnapshot {
    val videoList = mutableListOf<PlayerTrackOption>()
    val audioList = mutableListOf<PlayerTrackOption>()
    val textList = mutableListOf<PlayerTrackOption>()

    val videoOverride = parameters.overrides.values.any { it.type == C.TRACK_TYPE_VIDEO }
    val subsDisabled = parameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

    tracks.groups.forEachIndexed { gIdx, group ->
        when (group.type) {
            C.TRACK_TYPE_VIDEO -> {
                for (i in 0 until group.length) {
                    if (!group.isTrackSupported(i)) continue
                    val fmt = group.getTrackFormat(i)
                    val h = fmt.height
                    val w = fmt.width
                    val res = when {
                        h >= 2100 || w >= 3800 -> "4K (${w}×${h})"
                        h > 0 -> "${h}p"
                        else -> "Video ${i + 1}"
                    }
                    val kbps = if (fmt.bitrate > 0) " • ${fmt.bitrate / 1000}k" else ""
                    videoList += PlayerTrackOption(
                        id = "v_${gIdx}_$i",
                        label = "$res$kbps",
                        group = group.mediaTrackGroup,
                        trackIndex = i,
                        isSelected = group.isTrackSelected(i)
                    )
                }
            }
            C.TRACK_TYPE_AUDIO -> {
                for (i in 0 until group.length) {
                    if (!group.isTrackSupported(i)) continue
                    val fmt = group.getTrackFormat(i)
                    val lang = fmt.language?.let { Locale(it).displayLanguage }?.takeIf { it.isNotBlank() }
                    val label = fmt.label?.takeIf { it.isNotBlank() } ?: lang ?: "Audio ${audioList.size + 1}"
                    val ch = if (fmt.channelCount > 0) " (${fmt.channelCount}ch)" else ""
                    audioList += PlayerTrackOption(
                        id = "a_${gIdx}_$i",
                        label = "$label$ch",
                        group = group.mediaTrackGroup,
                        trackIndex = i,
                        isSelected = group.isTrackSelected(i)
                    )
                }
            }
            C.TRACK_TYPE_TEXT -> {
                for (i in 0 until group.length) {
                    if (!group.isTrackSupported(i)) continue
                    val fmt = group.getTrackFormat(i)
                    val lang = fmt.language?.let { Locale(it).displayLanguage }?.takeIf { it.isNotBlank() }
                    val label = fmt.label?.takeIf { it.isNotBlank() } ?: lang ?: "Subtitle ${textList.size + 1}"
                    textList += PlayerTrackOption(
                        id = "t_${gIdx}_$i",
                        label = label,
                        group = group.mediaTrackGroup,
                        trackIndex = i,
                        isSelected = group.isTrackSelected(i)
                    )
                }
            }
        }
    }

    return PlayerTracksSnapshot(
        videoTracks = videoList.sortedByDescending { opt ->
            opt.group.getFormat(opt.trackIndex).height
        },
        audioTracks = audioList,
        textTracks = textList,
        hasManualVideoOverride = videoOverride,
        isSubtitlesDisabled = subsDisabled || textList.none { it.isSelected }
    )
}

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@OptIn(UnstableApi::class)
@Composable
fun PlayerTrackPickerSheet(
    snapshot: PlayerTracksSnapshot,
    trackSelector: DefaultTrackSelector,
    onDismiss: () -> Unit
) {
    val colors = LocalDownloadXColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.glassSurfaceStrong,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BotanicalLeafGlyph(size = 18.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text("4K Streams, Audio & Subtitles", style = MaterialTheme.typography.titleLarge)
            }

            if (snapshot.videoTracks.isNotEmpty()) {
                TrackSectionHeader(icon = Icons.Rounded.HighQuality, title = "VIDEO QUALITY")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = !snapshot.hasManualVideoOverride,
                        onClick = {
                            trackSelector.parameters = trackSelector.buildUponParameters()
                                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                .build()
                            onDismiss()
                        },
                        label = { Text("Auto (Up to 4K)") },
                        modifier = Modifier.testTag("track_video_auto"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.botanicalEmerald.copy(alpha = 0.24f),
                            selectedLabelColor = colors.botanicalEmerald
                        )
                    )
                    snapshot.videoTracks.forEach { opt ->
                        FilterChip(
                            selected = snapshot.hasManualVideoOverride && opt.isSelected,
                            onClick = {
                                trackSelector.parameters = trackSelector.buildUponParameters()
                                    .setOverrideForType(TrackSelectionOverride(opt.group, opt.trackIndex))
                                    .build()
                                onDismiss()
                            },
                            label = { Text(opt.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.blueAccent.copy(alpha = 0.26f),
                                selectedLabelColor = colors.cyanAccent
                            )
                        )
                    }
                }
            }

            if (snapshot.audioTracks.isNotEmpty()) {
                TrackSectionHeader(icon = Icons.Rounded.Audiotrack, title = "AUDIO TRACK")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    snapshot.audioTracks.forEach { opt ->
                        FilterChip(
                            selected = opt.isSelected,
                            onClick = {
                                trackSelector.parameters = trackSelector.buildUponParameters()
                                    .setOverrideForType(TrackSelectionOverride(opt.group, opt.trackIndex))
                                    .build()
                                onDismiss()
                            },
                            label = { Text(opt.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.blueAccent.copy(alpha = 0.26f),
                                selectedLabelColor = colors.cyanAccent
                            )
                        )
                    }
                }
            }

            TrackSectionHeader(icon = Icons.Rounded.Subtitles, title = "SUBTITLES")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = snapshot.isSubtitlesDisabled,
                    onClick = {
                        trackSelector.parameters = trackSelector.buildUponParameters()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .build()
                        onDismiss()
                    },
                    label = { Text("Off") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.botanicalEmerald.copy(alpha = 0.22f),
                        selectedLabelColor = colors.botanicalEmerald
                    )
                )
                snapshot.textTracks.forEach { opt ->
                    FilterChip(
                        selected = !snapshot.isSubtitlesDisabled && opt.isSelected,
                        onClick = {
                            trackSelector.parameters = trackSelector.buildUponParameters()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .setOverrideForType(TrackSelectionOverride(opt.group, opt.trackIndex))
                                .build()
                            onDismiss()
                        },
                        label = { Text(opt.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.blueAccent.copy(alpha = 0.26f),
                            selectedLabelColor = colors.cyanAccent
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun TrackSectionHeader(icon: ImageVector, title: String) {
    val colors = LocalDownloadXColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = colors.cyanAccent, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
    }
}
