package com.example.ui.components

import android.app.Activity
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.engine.Formatters
import com.example.ui.theme.LocalDownloadXColors
import kotlinx.coroutines.delay

data class UltraHdMediaSource(
    val title: String,
    val uri: Uri,
    val isVideo: Boolean
)

@OptIn(UnstableApi::class)
@Composable
fun UltraHdPlayerDialog(
    source: UltraHdMediaSource,
    onDismiss: () -> Unit
) {
    val colors = LocalDownloadXColors.current
    val context = LocalContext.current

    val (player, trackSelector) = remember(source.uri) {
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)

        val selector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setMaxVideoSize(3840, 2160)
                .setMaxVideoFrameRate(60)
                .setExceedVideoConstraintsIfNecessary(true)
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .build()
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(12_000, 45_000, 1_500, 3_000)
            .build()

        val exo = ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(selector)
            .setLoadControl(loadControl)
            .build()
            .apply {
                setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
                setMediaItem(MediaItem.fromUri(source.uri))
                prepare()
                playWhenReady = true
            }
        exo to selector
    }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(1L) }
    var bufferedPct by remember { mutableIntStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isMuted by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showOverlay by remember { mutableStateOf(true) }
    var showTracksSheet by remember { mutableStateOf(false) }
    var tracksSnapshot by remember { mutableStateOf(PlayerTracksSnapshot()) }
    var doubleTapFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var doubleTapNonce by remember { mutableIntStateOf(0) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var codecLabel by remember { mutableStateOf("HW") }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(doubleTapNonce) {
        if (doubleTapNonce > 0) {
            delay(650L)
            doubleTapFeedback = null
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
            }

            override fun onTracksChanged(tracks: Tracks) {
                tracksSnapshot = extractPlayerTracks(tracks, trackSelector.parameters)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoWidth = videoSize.width
                videoHeight = videoSize.height
                val fmt = player.videoFormat
                codecLabel = when {
                    fmt?.sampleMimeType?.contains("hevc", true) == true ||
                        fmt?.codecs?.contains("hev", true) == true ||
                        fmt?.codecs?.contains("hvc", true) == true -> "HEVC"
                    fmt?.sampleMimeType?.contains("av01", true) == true ||
                        fmt?.codecs?.contains("av01", true) == true -> "AV1"
                    fmt?.sampleMimeType?.contains("vp9", true) == true -> "VP9"
                    fmt?.sampleMimeType?.contains("avc", true) == true -> "H.264"
                    else -> "HW"
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                errorText = error.localizedMessage ?: "Unable to decode media stream"
                isBuffering = false
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player) {
        while (true) {
            if (!isScrubbing) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
            }
            val d = player.duration
            if (d > 0L) durationMs = d
            bufferedPct = player.bufferedPercentage
            delay(250L)
        }
    }

    val qualityBadge = remember(videoWidth, videoHeight, codecLabel) {
        val resTag = when {
            videoHeight >= 2100 || videoWidth >= 3800 -> "4K UHD"
            videoHeight >= 1400 || videoWidth >= 2500 -> "2K QHD"
            videoHeight >= 1000 -> "1080p FHD"
            videoHeight >= 700 -> "720p HD"
            videoHeight > 0 -> "${videoHeight}p"
            else -> if (source.isVideo) "4K READY" else "HI-RES AUDIO"
        }
        if (videoHeight > 0) "$resTag • ${videoWidth}×${videoHeight} • $codecLabel" else resTag
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogView = LocalView.current
        DisposableEffect(isFullscreen, dialogView) {
            val targetWindow = (dialogView.parent as? DialogWindowProvider)?.window
                ?: (context as? Activity)?.window
            targetWindow?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = targetWindow?.let { WindowCompat.getInsetsController(it, dialogView) }
            if (isFullscreen) {
                controller?.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller?.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                controller?.show(WindowInsetsCompat.Type.systemBars())
                targetWindow?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(player) {
                    detectTapGestures(
                        onTap = { showOverlay = !showOverlay },
                        onDoubleTap = { offset ->
                            val isLeft = offset.x < size.width / 2f
                            if (isLeft) {
                                player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L))
                                doubleTapFeedback = "-10s" to true
                            } else {
                                val next = (player.currentPosition + 10_000L).let { target ->
                                    if (durationMs > 1L) target.coerceAtMost(durationMs) else target
                                }
                                player.seekTo(next)
                                doubleTapFeedback = "+10s" to false
                            }
                            doubleTapNonce++
                        }
                    )
                }
        ) {
            if (source.isVideo) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            this.player = player
                            this.resizeMode = resizeMode
                            keepScreenOn = true
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { pv ->
                        if (pv.resizeMode != resizeMode) {
                            pv.resizeMode = resizeMode
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Sleek Anime Botanical Audio Visualizer Backdrop
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_anime_media_curator_1796087084900),
                        contentDescription = "Anime media visualizer",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 140.dp),
                        alpha = 0.72f
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.55f),
                                        Color.Transparent,
                                        colors.canvasBackground.copy(alpha = 0.94f)
                                    )
                                )
                            )
                    )
                }
            }

            if (isBuffering && errorText == null) {
                CircularProgressIndicator(
                    color = colors.botanicalEmerald,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            doubleTapFeedback?.let { (label, isLeft) ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, colors.botanicalEmerald.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 36.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isLeft) Icons.Rounded.Replay10 else Icons.Rounded.Forward10,
                            contentDescription = null,
                            tint = colors.botanicalEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(label, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    }
                }
            }

            errorText?.let { err ->
                GlassCard(
                    botanicalAccent = true,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Playback Error", style = MaterialTheme.typography.titleMedium, color = colors.crimsonStatus)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(err, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                    }
                }
            }

            AnimatedVisibility(
                visible = showOverlay || !source.isVideo,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.75f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.88f)
                                )
                            )
                        )
                ) {
                    // Top HUD bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .align(Alignment.TopCenter),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BotanicalLeafGlyph(size = 20.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = source.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.botanicalEmerald.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, colors.botanicalEmerald.copy(alpha = 0.5f)),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Text(
                                    text = qualityBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.botanicalEmerald,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        if (source.isVideo) {
                            IconButton(
                                onClick = {
                                    tracksSnapshot = extractPlayerTracks(player.currentTracks, trackSelector.parameters)
                                    showTracksSheet = true
                                },
                                modifier = Modifier.testTag("player_tracks_button")
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = "Quality and tracks", tint = colors.botanicalEmerald)
                            }
                            IconButton(
                                onClick = {
                                    resizeMode = when (resizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                },
                                modifier = Modifier.testTag("player_resize_button")
                            ) {
                                Icon(Icons.Rounded.AspectRatio, contentDescription = "Toggle aspect ratio", tint = colors.cyanAccent)
                            }
                            IconButton(
                                onClick = { isFullscreen = !isFullscreen },
                                modifier = Modifier.testTag("player_fullscreen_button")
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    contentDescription = "Toggle fullscreen",
                                    tint = colors.textPrimary
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("player_close_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close player", tint = colors.textPrimary)
                        }
                    }

                    // Bottom Transport Controls
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        val displayFrac = if (isScrubbing) {
                            scrubFraction
                        } else {
                            (positionMs.toFloat() / durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        }
                        val displayPosMs = if (isScrubbing) {
                            (scrubFraction * durationMs).toLong()
                        } else {
                            positionMs
                        }

                        Slider(
                            value = displayFrac,
                            onValueChange = { frac ->
                                isScrubbing = true
                                scrubFraction = frac.coerceIn(0f, 1f)
                            },
                            onValueChangeFinished = {
                                val targetPos = (scrubFraction * durationMs).toLong().coerceAtLeast(0L)
                                positionMs = targetPos
                                player.seekTo(targetPos)
                                isScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = colors.botanicalEmerald,
                                activeTrackColor = colors.cyanAccent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = Formatters.formatDuration(displayPosMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "BUF $bufferedPct% • ${Formatters.formatDuration(durationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = playbackSpeed != 1.0f,
                                onClick = {
                                    playbackSpeed = when (playbackSpeed) {
                                        1.0f -> 1.25f
                                        1.25f -> 1.5f
                                        1.5f -> 2.0f
                                        2.0f -> 0.5f
                                        else -> 1.0f
                                    }
                                    player.setPlaybackSpeed(playbackSpeed)
                                },
                                label = { Text("${playbackSpeed}x") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.botanicalEmerald.copy(alpha = 0.22f),
                                    selectedLabelColor = colors.botanicalEmerald
                                )
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                IconButton(
                                    onClick = { player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L)) }
                                ) {
                                    Icon(Icons.Rounded.Replay10, contentDescription = "Rewind 10 seconds", tint = colors.textPrimary)
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = colors.botanicalEmerald,
                                    onClick = { if (player.isPlaying) player.pause() else player.play() },
                                    modifier = Modifier
                                        .size(58.dp)
                                        .testTag("player_play_pause_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause" else "Play",
                                            tint = Color.Black,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { player.seekTo(player.currentPosition + 10_000L) }
                                ) {
                                    Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10 seconds", tint = colors.textPrimary)
                                }
                            }

                            IconButton(
                                onClick = {
                                    isMuted = !isMuted
                                    player.volume = if (isMuted) 0f else 1f
                                }
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                    contentDescription = if (isMuted) "Unmute" else "Mute",
                                    tint = if (isMuted) colors.amberStatus else colors.cyanAccent
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showTracksSheet) {
            PlayerTrackPickerSheet(
                snapshot = tracksSnapshot,
                trackSelector = trackSelector,
                onDismiss = {
                    tracksSnapshot = extractPlayerTracks(player.currentTracks, trackSelector.parameters)
                    showTracksSheet = false
                }
            )
        }
    }
}
