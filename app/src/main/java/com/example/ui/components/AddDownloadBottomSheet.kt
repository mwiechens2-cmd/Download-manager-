package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DownloadKind
import com.example.data.model.UrlProbeResult
import com.example.engine.Formatters
import com.example.ui.theme.LocalDownloadXColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddDownloadBottomSheet(
    initialUrl: String,
    defaultConnections: Int,
    onProbeUrl: suspend (String) -> Result<UrlProbeResult>,
    onConfirmDownload: (probe: UrlProbeResult, fileName: String, connections: Int, delayMinutes: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDownloadXColors.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var urlText by remember { mutableStateOf(initialUrl) }
    var fileNameText by remember { mutableStateOf("") }
    var isProbing by remember { mutableStateOf(false) }
    var probeResult by remember { mutableStateOf<UrlProbeResult?>(null) }
    var probeError by remember { mutableStateOf<String?>(null) }
    var connections by remember { mutableFloatStateOf(defaultConnections.toFloat()) }
    var delayMinutes by remember { mutableLongStateOf(0L) }

    fun runProbe(targetUrl: String) {
        if (targetUrl.isBlank()) return
        scope.launch {
            isProbing = true
            probeError = null
            onProbeUrl(targetUrl)
                .onSuccess { result ->
                    probeResult = result
                    fileNameText = result.fileName
                    if (!result.supportsRanges) {
                        connections = 1f
                    }
                }
                .onFailure { err ->
                    probeError = err.message ?: "Unable to inspect URL"
                }
            isProbing = false
        }
    }

    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank()) {
            runProbe(initialUrl)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.glassSurfaceStrong,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "New Download Task",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close sheet",
                        tint = colors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = urlText,
                onValueChange = { urlText = it },
                label = { Text("HTTP / HTTPS / M3U8 / MPD URL") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sheet_url_input"),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isNotBlank()) {
                                urlText = clip
                                runProbe(clip)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = "Paste URL from clipboard",
                            tint = colors.cyanAccent
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.cyanAccent,
                    unfocusedBorderColor = colors.glassBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                shape = RoundedCornerShape(16.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { runProbe(urlText) },
                    enabled = !isProbing && urlText.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("probe_url_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.cyanAccent.copy(alpha = 0.5f))
                ) {
                    if (isProbing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.cyanAccent
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = colors.cyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(if (isProbing) "Inspecting..." else "Inspect URL", color = colors.cyanAccent)
                }
            }

            probeError?.let { err ->
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.crimsonStatus.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colors.crimsonStatus.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.crimsonStatus,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            probeResult?.let { probe ->
                Spacer(modifier = Modifier.height(14.dp))
                GlassCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when (probe.kind) {
                                    DownloadKind.HLS_STREAM -> "HLS STREAM"
                                    DownloadKind.DASH_STREAM -> "DASH STREAM"
                                    DownloadKind.HTTP_FILE -> if (probe.supportsRanges) "MULTI-RANGE READY" else "SINGLE STREAM"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.cyanAccent
                            )
                            Text(
                                text = Formatters.formatBytes(probe.totalBytes),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = fileNameText,
                            onValueChange = { fileNameText = it },
                            label = { Text("Filename") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.blueAccent,
                                unfocusedBorderColor = colors.glassBorder,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                        probe.warningMessage?.let { warn ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = warn,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.amberStatus
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val maxConnsAllowed = if (probeResult?.supportsRanges == false) 1 else 8
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Parallel Connections",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Text(
                    text = "${connections.toInt().coerceAtMost(maxConnsAllowed)}x",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.cyanAccent
                )
            }
            Slider(
                value = connections.coerceAtMost(maxConnsAllowed.toFloat()),
                onValueChange = { connections = it },
                valueRange = 1f..maxConnsAllowed.toFloat().coerceAtLeast(1f),
                steps = (maxConnsAllowed - 2).coerceAtLeast(0),
                enabled = maxConnsAllowed > 1,
                colors = SliderDefaults.colors(
                    thumbColor = colors.cyanAccent,
                    activeTrackColor = colors.blueAccent
                )
            )

            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Schedule",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0L to "Now", 15L to "+15m", 60L to "+1h", 180L to "+3h").forEach { (mins, label) ->
                    FilterChip(
                        selected = delayMinutes == mins,
                        onClick = { delayMinutes = mins },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.blueAccent.copy(alpha = 0.25f),
                            selectedLabelColor = colors.cyanAccent
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    val effectiveProbe = probeResult ?: run {
                        val norm = Formatters.normalizeUrl(urlText)
                        val name = Formatters.sanitizeFileName(fileNameText.ifBlank { norm })
                        val mime = Formatters.resolveMimeType(name, null)
                        UrlProbeResult(
                            url = norm,
                            fileName = name,
                            mimeType = mime,
                            totalBytes = -1L,
                            supportsRanges = false,
                            eTag = null,
                            kind = Formatters.detectKind(norm, mime)
                        )
                    }
                    onConfirmDownload(
                        effectiveProbe,
                        fileNameText.ifBlank { effectiveProbe.fileName },
                        connections.toInt().coerceIn(1, 8),
                        delayMinutes
                    )
                },
                enabled = Formatters.isValidHttpUrl(Formatters.normalizeUrl(urlText)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_add_download_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.blueAccent,
                    contentColor = colors.textPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (delayMinutes == 0L) "Start Accelerated Download" else "Schedule Download (+${delayMinutes}m)",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}
