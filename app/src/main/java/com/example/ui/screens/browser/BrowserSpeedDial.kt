package com.example.ui.screens.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BookmarkEntity
import com.example.ui.components.BotanicalLeafGlyph
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalDownloadXColors

private data class SpeedDialPreset(
    val title: String,
    val subtitle: String,
    val url: String,
    val icon: ImageVector
)

private val SPEED_DIAL_PRESETS = listOf(
    SpeedDialPreset(
        title = "Internet Archive",
        subtitle = "Open Movies & HD Clips",
        url = "https://archive.org/details/movies",
        icon = Icons.Rounded.Movie
    ),
    SpeedDialPreset(
        title = "Wikimedia Commons",
        subtitle = "Open Media & Audio",
        url = "https://commons.wikimedia.org/wiki/Main_Page",
        icon = Icons.Rounded.Public
    ),
    SpeedDialPreset(
        title = "Blender Open Films",
        subtitle = "4K Showcase Streams",
        url = "https://studio.blender.org/films/",
        icon = Icons.Rounded.VideoLibrary
    ),
    SpeedDialPreset(
        title = "Free Music Archive",
        subtitle = "Open Audio Tracks",
        url = "https://freemusicarchive.org/",
        icon = Icons.Rounded.MusicNote
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowserSpeedDial(
    bookmarks: List<BookmarkEntity>,
    onNavigate: (String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDownloadXColors.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        colors.canvasBackground.copy(alpha = 0.92f),
                        colors.glassSurfaceStrong.copy(alpha = 0.85f)
                    )
                )
            )
            .testTag("browser_speed_dial"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item("speed_dial_banner") {
            GlassCard(botanicalAccent = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BotanicalLeafGlyph(size = 24.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cyber Speed Dial",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Launch open media hubs or saved bookmarks. Playable videos and streams are sniffed automatically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        item("preset_header") {
            Text(
                text = "QUICK MEDIA HUBS",
                style = MaterialTheme.typography.labelLarge,
                color = colors.cyanAccent
            )
        }

        item("preset_grid") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = 2
            ) {
                SPEED_DIAL_PRESETS.forEach { preset ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.glassSurface.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, colors.glassBorder),
                        onClick = { onNavigate(preset.url) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("speed_dial_${preset.title.lowercase().replace(' ', '_')}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.botanicalEmerald.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = preset.icon,
                                    contentDescription = preset.title,
                                    tint = colors.botanicalEmerald,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = preset.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item("bookmarks_header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = null,
                    tint = colors.cyanAccent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "PINNED BOOKMARKS (${bookmarks.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
            }
        }

        if (bookmarks.isEmpty()) {
            item("empty_speed_dial_bookmarks") {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Bookmark any page using the star icon in the address bar to pin it right here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(bookmarks, key = { it.id }) { bm ->
                GlassCard(
                    onClick = { onNavigate(bm.url) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = colors.cyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bm.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = bm.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onRemoveBookmark(bm.url) }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove bookmark",
                                tint = Color.White.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
        }
    }
}
