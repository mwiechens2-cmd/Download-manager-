package com.example.ui.screens.settings

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.MobileDataPreference
import com.example.ui.components.FuturisticTopBar
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalDownloadXColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val colors = LocalDownloadXColors.current
    val context = LocalContext.current

    BackHandler(onBack = onBack)

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val label = DocumentFile.fromTreeUri(context, treeUri)?.name ?: "Custom SAF Folder"
            viewModel.setDefaultDirectory(treeUri.toString(), label)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        FuturisticTopBar(
            title = "Settings",
            subtitle = "ENGINE & SYSTEM CONFIGURATION",
            showBackButton = true,
            onBackClick = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Engine Parameters
            item("engine_panel") {
                SettingsSectionCard(icon = Icons.Rounded.Bolt, title = "DOWNLOAD ENGINE") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Max Simultaneous Downloads", style = MaterialTheme.typography.bodyLarge)
                        Text("${settings.maxSimultaneousDownloads}", style = MaterialTheme.typography.labelMedium, color = colors.cyanAccent)
                    }
                    Slider(
                        value = settings.maxSimultaneousDownloads.toFloat(),
                        onValueChange = { viewModel.setMaxSimultaneous(it.toInt()) },
                        valueRange = 1f..5f,
                        steps = 3,
                        colors = SliderDefaults.colors(thumbColor = colors.cyanAccent, activeTrackColor = colors.blueAccent),
                        modifier = Modifier.testTag("settings_max_simultaneous_slider")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Max Connections Per File", style = MaterialTheme.typography.bodyLarge)
                        Text("${settings.maxConnectionsPerDownload}x", style = MaterialTheme.typography.labelMedium, color = colors.cyanAccent)
                    }
                    Slider(
                        value = settings.maxConnectionsPerDownload.toFloat(),
                        onValueChange = { viewModel.setMaxConnections(it.toInt()) },
                        valueRange = 1f..8f,
                        steps = 6,
                        colors = SliderDefaults.colors(thumbColor = colors.cyanAccent, activeTrackColor = colors.blueAccent),
                        modifier = Modifier.testTag("settings_max_connections_slider")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Speed Limit", style = MaterialTheme.typography.bodyLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            0 to "Unlimited",
                            512 to "512 KB/s",
                            1024 to "1 MB/s",
                            5120 to "5 MB/s",
                            10240 to "10 MB/s"
                        ).forEach { (kbps, label) ->
                            FilterChip(
                                selected = settings.speedLimitKbps == kbps,
                                onClick = { viewModel.setSpeedLimitKbps(kbps) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.blueAccent.copy(alpha = 0.25f),
                                    selectedLabelColor = colors.cyanAccent
                                )
                            )
                        }
                    }
                }
            }

            // Network Constraints
            item("network_panel") {
                SettingsSectionCard(icon = Icons.Rounded.Wifi, title = "NETWORK PREFERENCES") {
                    SettingsSwitchRow(
                        title = "Wi-Fi Only Mode",
                        subtitle = "Automatically pause active queues on cellular connections",
                        checked = settings.wifiOnlyMode,
                        onCheckedChange = { viewModel.setWifiOnly(it) },
                        tag = "settings_wifi_only_switch"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Mobile Data Behavior", style = MaterialTheme.typography.bodyLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MobileDataPreference.entries.forEach { pref ->
                            FilterChip(
                                selected = settings.mobileDataPreference == pref,
                                onClick = { viewModel.setMobileDataPreference(pref) },
                                label = { Text(pref.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.blueAccent.copy(alpha = 0.25f),
                                    selectedLabelColor = colors.cyanAccent
                                )
                            )
                        }
                    }
                }
            }

            // Storage & SAF Directory
            item("storage_panel") {
                SettingsSectionCard(icon = Icons.Rounded.FolderOpen, title = "STORAGE & DIRECTORY") {
                    Text(
                        text = "Active Destination",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = settings.defaultDirectoryLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.cyanAccent
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { safFolderLauncher.launch(null) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.cyanAccent.copy(alpha = 0.5f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Pick SAF Folder", color = colors.cyanAccent)
                        }
                        if (settings.defaultDirectoryUri != null) {
                            OutlinedButton(
                                onClick = { viewModel.setDefaultDirectory(null, "App Downloads + MediaStore") },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.glassBorder)
                            ) {
                                Text("Reset", color = colors.textSecondary)
                            }
                        }
                    }
                }
            }

            // Notifications & Retry
            item("automation_panel") {
                SettingsSectionCard(icon = Icons.Rounded.Notifications, title = "ALERTS & RELIABILITY") {
                    SettingsSwitchRow(
                        title = "Foreground Notifications",
                        subtitle = "Show live throughput and progress in system status shade",
                        checked = settings.notificationsEnabled,
                        onCheckedChange = { viewModel.setNotificationsEnabled(it) },
                        tag = "settings_notifications_switch"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingsSwitchRow(
                        title = "Automatic Retry",
                        subtitle = "Retry dropped transfers up to ${settings.maxRetryAttempts} times",
                        checked = settings.autoRetryEnabled,
                        onCheckedChange = { viewModel.setAutoRetry(it) },
                        tag = "settings_auto_retry_switch"
                    )
                }
            }

            // Appearance
            item("appearance_panel") {
                SettingsSectionCard(icon = Icons.Rounded.DarkMode, title = "VISUAL THEME") {
                    SettingsSwitchRow(
                        title = "Pure Midnight OLED Canvas",
                        subtitle = "Switch from Deep Charcoal Slate to True Black OLED surface",
                        checked = settings.oledBlackTheme,
                        onCheckedChange = { viewModel.setOledBlack(it) },
                        tag = "settings_oled_switch"
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    val colors = LocalDownloadXColors.current
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = colors.cyanAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    val colors = LocalDownloadXColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.canvasBackground,
                checkedTrackColor = colors.cyanAccent,
                uncheckedTrackColor = colors.glassSurfaceStrong
            )
        )
    }
}
