package com.example.ui.screens.browser

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stream
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DownloadKind
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalDownloadXColors
import java.util.Locale

private val DOWNLOADABLE_EXTENSIONS = setOf(
    "mp4", "mkv", "webm", "mov", "avi", "m3u8", "mpd",
    "mp3", "m4a", "flac", "aac", "ogg", "wav",
    "zip", "rar", "7z", "tar", "gz", "pdf", "apk", "iso", "dmg"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    onRequestDownloadUrl: (url: String, suggestedName: String?) -> Unit,
    onOpenSettings: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDownloadXColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    val isSpeedDial = state.activeTab.url == BrowserTab.SPEED_DIAL_URL
    var addressText by remember(state.activeTabId) {
        mutableStateOf(if (state.activeTab.url == BrowserTab.SPEED_DIAL_URL) "" else state.activeTab.url)
    }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showMediaSheet by remember { mutableStateOf(false) }

    val webViews = remember { mutableStateMapOf<String, WebView>() }

    LaunchedEffect(state.activeTab.url) {
        addressText = if (state.activeTab.url == BrowserTab.SPEED_DIAL_URL) "" else state.activeTab.url
    }

    // Cleanup WebViews when tabs are closed
    val tabIds = remember(state.tabs) { state.tabs.map { it.id } }
    LaunchedEffect(tabIds) {
        val validIds = tabIds.toSet()
        val stale = webViews.keys.filter { it !in validIds }
        stale.forEach { id ->
            webViews.remove(id)?.destroy()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViews.values.forEach { it.destroy() }
            webViews.clear()
        }
    }

    val activeWebView = webViews[state.activeTab.id]

    fun navigateActiveTab(rawOrUrl: String) {
        focusManager.clearFocus()
        val target = viewModel.resolveInputUrl(rawOrUrl)
        viewModel.prepareNavigation(state.activeTab.id, target)
        if (target != BrowserTab.SPEED_DIAL_URL) {
            webViews[state.activeTab.id]?.loadUrl(target)
        }
    }

    BackHandler(enabled = !isSpeedDial && state.activeTab.canGoBack) {
        activeWebView?.goBack()
    }

    val pulseTransition = rememberInfiniteTransition(label = "media_badge_pulse")
    val mediaBadgeAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "media_alpha"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(bottom = bottomContentPadding.calculateBottomPadding())
    ) {
        // Minimal Premium Address & Navigation Bar
        GlassCard(
            cornerRadius = 20.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = colors.cyanAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (addressText.isEmpty()) {
                            Text(
                                text = "Search DuckDuckGo or paste URL...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = addressText,
                            onValueChange = { addressText = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                            cursorBrush = SolidColor(colors.cyanAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = { navigateActiveTab(addressText) }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("browser_address_input")
                        )
                    }

                    IconButton(
                        onClick = { viewModel.toggleCurrentBookmark() },
                        enabled = !isSpeedDial,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = if (state.isCurrentBookmarked && !isSpeedDial) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Toggle bookmark",
                            tint = when {
                                isSpeedDial -> colors.textMuted
                                state.isCurrentBookmarked -> colors.cyanAccent
                                else -> colors.textSecondary
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Tab Count Pill
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.blueAccent.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, colors.cyanAccent.copy(alpha = 0.45f)),
                        onClick = { showTabsSheet = true },
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("browser_tabs_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${state.tabs.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.cyanAccent
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(2.dp))
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Open Settings",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { activeWebView?.goBack() },
                            enabled = !isSpeedDial && state.activeTab.canGoBack
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = if (!isSpeedDial && state.activeTab.canGoBack) colors.textPrimary else colors.textMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { activeWebView?.goForward() },
                            enabled = !isSpeedDial && state.activeTab.canGoForward
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Forward",
                                tint = if (!isSpeedDial && state.activeTab.canGoForward) colors.textPrimary else colors.textMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                if (isSpeedDial) viewModel.openSpeedDial(state.activeTab.id)
                                else activeWebView?.reload()
                            }
                        ) {
                            Icon(
                                imageVector = if (isSpeedDial) Icons.Rounded.Home else Icons.Rounded.Refresh,
                                contentDescription = if (isSpeedDial) "Speed Dial Home" else "Refresh",
                                tint = if (isSpeedDial) colors.botanicalEmerald else colors.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        if (!isSpeedDial) {
                            IconButton(
                                onClick = { viewModel.openSpeedDial(state.activeTab.id) },
                                modifier = Modifier.testTag("browser_home_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Home,
                                    contentDescription = "Speed Dial Home",
                                    tint = colors.botanicalEmerald,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { showBookmarksSheet = true }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmarks,
                                contentDescription = "Bookmarks",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            enabled = !isSpeedDial,
                            onClick = {
                                runCatching {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, state.activeTab.url)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share link"))
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share URL",
                                tint = if (isSpeedDial) colors.textMuted else colors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    // Media Detection Indicator & Sleek Download Action Pill
                    val mediaCount = state.activeTab.detectedMedia.size
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (mediaCount > 0) {
                            colors.cyanAccent.copy(alpha = 0.2f * mediaBadgeAlpha)
                        } else {
                            Color.White.copy(alpha = 0.06f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (mediaCount > 0) colors.cyanAccent else colors.glassBorder
                        ),
                        onClick = { showMediaSheet = true },
                        modifier = Modifier.testTag("browser_media_detector_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Detected media",
                                tint = if (mediaCount > 0) colors.cyanAccent else colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (mediaCount > 0) "$mediaCount Media" else "Capture",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (mediaCount > 0) colors.cyanAccent else colors.textSecondary
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = state.activeTab.isLoading) {
                    LinearProgressIndicator(
                        progress = { (state.activeTab.progress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .height(2.dp),
                        color = colors.cyanAccent,
                        trackColor = Color.Transparent
                    )
                }
            }
        }

        // Speed Dial Start Page or Live WebView Surface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, colors.glassBorder, RoundedCornerShape(20.dp))
        ) {
            if (isSpeedDial) {
                BrowserSpeedDial(
                    bookmarks = state.bookmarks,
                    onNavigate = { targetUrl -> navigateActiveTab(targetUrl) },
                    onRemoveBookmark = { viewModel.removeBookmark(it) }
                )
            } else {
                val currentTabId = state.activeTab.id
                val currentTabUrl = state.activeTab.url
                AndroidView(
                    factory = { ctx ->
                        android.widget.FrameLayout(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { container ->
                        val targetWebView = webViews.getOrPut(currentTabId) {
                            createConfiguredWebView(
                                ctx = container.context,
                                tabId = currentTabId,
                                initialUrl = currentTabUrl,
                                viewModel = viewModel,
                                onDownloadIntercepted = { url, name ->
                                    onRequestDownloadUrl(url, name)
                                }
                            )
                        }
                        if (container.childCount != 1 || container.getChildAt(0) !== targetWebView) {
                            (targetWebView.parent as? ViewGroup)?.removeView(targetWebView)
                            container.removeAllViews()
                            container.addView(
                                targetWebView,
                                ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    // Tab Manager Bottom Sheet
    if (showTabsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTabsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.glassSurfaceStrong,
            contentColor = colors.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 26.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Browser Tabs", style = MaterialTheme.typography.titleLarge)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.blueAccent,
                        onClick = {
                            viewModel.createNewTab()
                            showTabsSheet = false
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New Tab", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.tabs, key = { it.id }) { tab ->
                        GlassCard(
                            highlighted = tab.id == state.activeTabId,
                            onClick = {
                                viewModel.selectTab(tab.id)
                                showTabsSheet = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tab.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tab.url,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { viewModel.closeTab(tab.id) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close tab", tint = colors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Bookmarks Sheet
    if (showBookmarksSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBookmarksSheet = false },
            containerColor = colors.glassSurfaceStrong,
            contentColor = colors.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 26.dp)
            ) {
                Text("Bookmarks", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(12.dp))
                if (state.bookmarks.isEmpty()) {
                    Text(
                        text = "Tap the star icon in the address bar to save favorite pages.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.bookmarks, key = { it.id }) { bm ->
                            GlassCard(
                                onClick = {
                                    showBookmarksSheet = false
                                    navigateActiveTab(bm.url)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bm.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(bm.url, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { viewModel.removeBookmark(bm.url) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove bookmark", tint = colors.textMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Sleek Download Action Panel for Sniffed Media & Page URL
    if (showMediaSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMediaSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.glassSurfaceStrong,
            contentColor = colors.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Detected Media & Streams", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Only unencrypted, publicly accessible media and direct links are captured.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))

                if (state.activeTab.detectedMedia.isEmpty()) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "No embedded video/audio streams detected on this page yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.blueAccent,
                                onClick = {
                                    showMediaSheet = false
                                    onRequestDownloadUrl(state.activeTab.url, null)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Inspect Current Page URL", color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.activeTab.detectedMedia, key = { it.url }) { media ->
                            GlassCard(
                                highlighted = media.kind != DownloadKind.HTTP_FILE,
                                onClick = {
                                    showMediaSheet = false
                                    onRequestDownloadUrl(media.url, media.title)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (media.kind == DownloadKind.HTTP_FILE) Icons.Rounded.Download else Icons.Rounded.Stream,
                                        contentDescription = null,
                                        tint = colors.cyanAccent
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = media.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${media.kind.name} • ${media.url}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "GET",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.cyanAccent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createConfiguredWebView(
    ctx: android.content.Context,
    tabId: String,
    initialUrl: String,
    viewModel: BrowserViewModel,
    onDownloadIntercepted: (url: String, suggestedName: String?) -> Unit
): WebView {
    return WebView(ctx).apply {
        tag = tabId
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true

        addJavascriptInterface(
            object {
                @JavascriptInterface
                fun onMediaFound(url: String, title: String, mime: String) {
                    viewModel.reportDetectedMedia(tabId, url, title, mime)
                }
            },
            "DownloadXBridge"
        )

        setDownloadListener(DownloadListener { url, _, contentDisposition, mimeType, _ ->
            val name = com.example.engine.Formatters.parseContentDispositionFileName(contentDisposition)
            onDownloadIntercepted(url, name)
            viewModel.reportDetectedMedia(tabId, url, name, mimeType)
        })

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                viewModel.updateTabNavigation(
                    tabId = tabId,
                    progress = newProgress,
                    isLoading = newProgress < 100
                )
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                viewModel.updateTabNavigation(tabId = tabId, title = title)
            }
        }

        webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (!url.isNullOrBlank()) {
                    viewModel.clearDetectedMedia(tabId)
                    viewModel.updateTabNavigation(
                        tabId = tabId,
                        url = url,
                        isLoading = true,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false
                    )
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                viewModel.updateTabNavigation(
                    tabId = tabId,
                    url = url,
                    title = view?.title,
                    isLoading = false,
                    canGoBack = view?.canGoBack() ?: false,
                    canGoForward = view?.canGoForward() ?: false
                )
                // Sniff <video>, <audio>, <source>, and direct downloadable links
                view?.evaluateJavascript(
                    """
                    (function() {
                        try {
                            document.querySelectorAll('video, audio, source').forEach(function(el) {
                                var src = el.currentSrc || el.src;
                                if (src && src.startsWith('http')) {
                                    DownloadXBridge.onMediaFound(src, document.title || 'Media Stream', el.type || 'video/mp4');
                                }
                            });
                            document.querySelectorAll('a[href]').forEach(function(a) {
                                var href = a.href;
                                if (href && /\.(mp4|mkv|webm|mp3|m4a|m3u8|mpd|zip|rar|7z|pdf|apk)(\?|$)/i.test(href)) {
                                    DownloadXBridge.onMediaFound(href, (a.textContent || '').trim(), '');
                                }
                            });
                        } catch(e) {}
                    })();
                    """.trimIndent(),
                    null
                )
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString().orEmpty()
                val clean = reqUrl.substringBefore('?').lowercase(Locale.US)
                val ext = clean.substringAfterLast('.', "")
                if (ext in DOWNLOADABLE_EXTENSIONS) {
                    viewModel.reportDetectedMedia(tabId, reqUrl, null, null)
                }
                return super.shouldInterceptRequest(view, request)
            }
        }

        loadUrl(initialUrl)
    }
}
