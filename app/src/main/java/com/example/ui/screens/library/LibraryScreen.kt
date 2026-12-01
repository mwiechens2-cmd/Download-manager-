package com.example.ui.screens.library

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.DownloadCategory
import com.example.data.model.MediaItemEntity
import com.example.engine.Formatters
import com.example.ui.components.BotanicalGlowButton
import com.example.ui.components.FuturisticTopBar
import com.example.ui.components.GlassCard
import com.example.ui.components.UltraHdMediaSource
import com.example.ui.components.UltraHdPlayerDialog
import com.example.ui.theme.LocalDownloadXColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenSettings: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDownloadXColors.current
    val context = LocalContext.current

    var sortMenuExpanded by remember { mutableStateOf(false) }
    var activePlayerSource by remember { mutableStateOf<UltraHdMediaSource?>(null) }
    var showStreamUrlDialog by remember { mutableStateOf(false) }
    var streamUrlInput by remember { mutableStateOf("") }
    var renamingItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var pendingMoveItem by remember { mutableStateOf<MediaItemEntity?>(null) }

    val safMoveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val item = pendingMoveItem
        pendingMoveItem = null
        if (treeUri != null && item != null) {
            viewModel.moveItemToSafTree(item, treeUri)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FuturisticTopBar(
            title = "Media Library",
            subtitle = "4K ULTRA-HD PLAYER • ${state.totalItemsCount} FILES",
            onSettingsClick = onOpenSettings,
            trailingContent = {
                Box {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier.testTag("library_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sort,
                            contentDescription = "Sort files",
                            tint = colors.botanicalEmerald
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        MediaSortOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.label) },
                                onClick = {
                                    viewModel.updateSort(opt)
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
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
            // 4K Media Player Hero Curator Card
            item("library_4k_player_card") {
                GlassCard(botanicalAccent = true, modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_anime_media_curator_1796087084900),
                            contentDescription = "Anime 4K media curator",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .clip(RoundedCornerShape(22.dp)),
                            alpha = 0.36f
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            colors.canvasBackground.copy(alpha = 0.94f),
                                            colors.canvasBackground.copy(alpha = 0.72f),
                                            colors.canvasBackground.copy(alpha = 0.40f)
                                        )
                                    )
                                )
                        )

                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.HighQuality,
                                        contentDescription = null,
                                        tint = colors.botanicalEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "4K ULTRA-HD MEDIA3 ENGINE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.botanicalEmerald
                                    )
                                }
                                Text(
                                    text = Formatters.formatBytes(state.totalStorageBytes),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.cyanAccent
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Hardware HEVC / AV1 / VP9 up to 2160p60",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            BotanicalGlowButton(
                                text = "Stream 4K Video URL",
                                onClick = { showStreamUrlDialog = true },
                                modifier = Modifier.testTag("stream_4k_url_button"),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // Search Bar
            item("library_search") {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = { viewModel.updateSearch(it) },
                    placeholder = { Text("Search videos, music, docs, APKs...", color = colors.textMuted) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.botanicalEmerald)
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.updateSearch("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = colors.textSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.botanicalEmerald,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_search_input")
                )
            }

            // Modern Category Cards
            item("category_cards") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.categoryStats, key = { it.category.name }) { stat ->
                        val selected = state.selectedCategory == stat.category
                        CategoryCard(
                            stat = stat,
                            selected = selected,
                            onClick = { viewModel.selectCategory(stat.category) }
                        )
                    }
                }
            }

            state.statusMessage?.let { msg ->
                item("library_notice") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.botanicalEmerald.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colors.botanicalEmerald.copy(alpha = 0.45f)),
                        onClick = { viewModel.clearMessage() }
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.botanicalEmerald,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            if (state.filteredItems.isEmpty()) {
                item("empty_library") {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No Media Files Yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Downloaded files and screen recordings appear here for 4K playback, sharing, and organization.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(state.filteredItems, key = { it.id }) { item ->
                    MediaFileRowCard(
                        item = item,
                        onPlay = {
                            if (item.category == DownloadCategory.VIDEO || item.category == DownloadCategory.MUSIC) {
                                val file = File(item.localPath)
                                val fallbackUri = item.contentUri?.takeIf { it.isNotBlank() }?.toUri()
                                val uri = if (file.exists()) Uri.fromFile(file) else fallbackUri
                                if (uri != null) {
                                    activePlayerSource = UltraHdMediaSource(
                                        title = item.title,
                                        uri = uri,
                                        isVideo = item.category == DownloadCategory.VIDEO
                                    )
                                }
                            } else {
                                runCatching { context.startActivity(viewModel.buildShareIntent(item)) }
                            }
                        },
                        onRename = {
                            renamingItem = item
                            renameDraft = item.title
                        },
                        onShare = { runCatching { context.startActivity(viewModel.buildShareIntent(item)) } },
                        onMove = {
                            pendingMoveItem = item
                            safMoveLauncher.launch(null)
                        },
                        onDelete = { viewModel.deleteItem(item) }
                    )
                }
            }
        }
    }

    // Stream 4K URL Dialog
    if (showStreamUrlDialog) {
        AlertDialog(
            onDismissRequest = { showStreamUrlDialog = false },
            containerColor = colors.glassSurfaceStrong,
            title = { Text("Stream 4K Video URL", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = streamUrlInput,
                    onValueChange = { streamUrlInput = it },
                    placeholder = { Text("https://.../video_4k.mp4 or .m3u8", color = colors.textMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.botanicalEmerald,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val norm = Formatters.normalizeUrl(streamUrlInput)
                        if (Formatters.isValidHttpUrl(norm)) {
                            activePlayerSource = UltraHdMediaSource(
                                title = Formatters.sanitizeFileName(norm),
                                uri = norm.toUri(),
                                isVideo = true
                            )
                            showStreamUrlDialog = false
                            streamUrlInput = ""
                        }
                    }
                ) {
                    Text("Play 4K", color = colors.botanicalEmerald)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStreamUrlDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Rename Dialog
    renamingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { renamingItem = null },
            containerColor = colors.glassSurfaceStrong,
            title = { Text("Rename File", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.botanicalEmerald,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameItem(item, renameDraft)
                        renamingItem = null
                    }
                ) {
                    Text("Save", color = colors.botanicalEmerald)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingItem = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Hardware-accelerated 4K Media3 Player
    activePlayerSource?.let { src ->
        UltraHdPlayerDialog(
            source = src,
            onDismiss = { activePlayerSource = null }
        )
    }
}

@Composable
private fun CategoryCard(
    stat: CategoryStats,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalDownloadXColors.current
    val icon = categoryIcon(stat.category)

    GlassCard(
        botanicalAccent = selected,
        onClick = onClick,
        cornerRadius = 18.dp,
        modifier = Modifier
            .width(126.dp)
            .testTag("category_card_${stat.category.name.lowercase()}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) colors.botanicalEmerald.copy(alpha = 0.22f)
                            else colors.blueAccent.copy(alpha = 0.16f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = stat.category.label,
                        tint = if (selected) colors.botanicalEmerald else colors.cyanAccent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Text(
                    text = "${stat.count}",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) colors.botanicalEmerald else colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stat.category.label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
                maxLines = 1
            )
            Text(
                text = Formatters.formatBytes(stat.totalBytes),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun MediaFileRowCard(
    item: MediaItemEntity,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalDownloadXColors.current
    var menuOpen by remember { mutableStateOf(false) }

    GlassCard(
        onClick = onPlay,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("media_item_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MediaThumbnailBox(item = item)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                val durText = if (item.durationMillis > 0L) " • ${Formatters.formatDuration(item.durationMillis)}" else ""
                Text(
                    text = "${item.category.label} • ${Formatters.formatBytes(item.sizeBytes)}$durText",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }

            if (item.category == DownloadCategory.VIDEO || item.category == DownloadCategory.MUSIC) {
                IconButton(onClick = onPlay) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play media", tint = colors.botanicalEmerald)
                }
            }

            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "File options", tint = colors.textSecondary)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = { menuOpen = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text("Share") },
                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                        onClick = { menuOpen = false; onShare() }
                    )
                    DropdownMenuItem(
                        text = { Text("Move / Export") },
                        leadingIcon = { Icon(Icons.Rounded.DriveFileMove, contentDescription = null) },
                        onClick = { menuOpen = false; onMove() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaThumbnailBox(item: MediaItemEntity) {
    val colors = LocalDownloadXColors.current
    val boxMod = Modifier
        .size(56.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(colors.botanicalEmerald.copy(alpha = 0.12f))

    when (item.category) {
        DownloadCategory.IMAGE -> {
            AsyncImage(
                model = File(item.localPath),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = boxMod
            )
        }
        DownloadCategory.VIDEO -> {
            val frame by produceState<Bitmap?>(initialValue = null, item.localPath) {
                value = withContext(Dispatchers.IO) {
                    val retriever = MediaMetadataRetriever()
                    runCatching {
                        retriever.setDataSource(item.localPath)
                        retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }.getOrNull().also {
                        runCatching { retriever.release() }
                    }
                }
            }
            Box(modifier = boxMod, contentAlignment = Alignment.Center) {
                if (frame != null) {
                    Image(
                        bitmap = frame!!.asImageBitmap(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Rounded.Movie, contentDescription = item.title, tint = colors.botanicalEmerald)
                }
            }
        }
        else -> {
            Box(modifier = boxMod, contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = categoryIcon(item.category),
                    contentDescription = item.category.label,
                    tint = colors.botanicalEmerald
                )
            }
        }
    }
}

private fun categoryIcon(category: DownloadCategory): ImageVector = when (category) {
    DownloadCategory.VIDEO -> Icons.Rounded.Movie
    DownloadCategory.MUSIC -> Icons.Rounded.MusicNote
    DownloadCategory.IMAGE -> Icons.Rounded.Image
    DownloadCategory.DOCUMENT -> Icons.Rounded.Description
    DownloadCategory.APK -> Icons.Rounded.Android
    DownloadCategory.ARCHIVE -> Icons.Rounded.FolderZip
    DownloadCategory.OTHER -> Icons.Rounded.Description
}
