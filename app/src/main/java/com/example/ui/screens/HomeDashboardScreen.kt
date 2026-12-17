package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.StoragePermissionState
import com.example.ui.components.MetricCard
import com.example.ui.components.ScanProgressBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.viewmodel.MainUiState
import com.example.util.FormatUtils

@Composable
fun HomeDashboardScreen(
    uiState: MainUiState,
    onScanStorage: () -> Unit,
    onInvestigatePw: () -> Unit,
    onBrowseVideos: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onRequestMediaPermission: () -> Unit,
    onOpenSafPicker: () -> Unit,
    onOpenHistorySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalSemanticColors.current
    val scanResult = uiState.scanResult
    val pwStatus = scanResult.pwStatus

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .testTag("home_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                // Hero PW Status Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PW Storage Explorer",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = pwStatus.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                            StatusPill(
                                text = if (pwStatus.isInstalled) "PW Installed" else "PW Not Installed",
                                containerColor = if (pwStatus.isInstalled) {
                                    semantic.successContainer
                                } else {
                                    Color.White.copy(alpha = 0.18f)
                                },
                                contentColor = if (pwStatus.isInstalled) {
                                    semantic.success
                                } else {
                                    Color.White
                                },
                                icon = if (pwStatus.isInstalled) Icons.Default.CheckCircle else Icons.Default.WarningAmber
                            )
                        }

                        if (pwStatus.isInstalled) {
                            Text(
                                text = "Detected ${pwStatus.appLabel ?: "Physics Wallah"} v${pwStatus.versionName ?: "?"} (Target SDK ${pwStatus.targetSdkVersion ?: "?"})",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        } else {
                            Text(
                                text = "Physics Wallah package is not installed on this device. You can still scan accessible videos, manifests, and SAF folders.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.22f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Last Scan",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = if (scanResult.timestampMillis > 0L) {
                                        FormatUtils.formatDateTime(scanResult.timestampMillis)
                                    } else {
                                        "Not scanned yet"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            item {
                ScanProgressBanner(progress = uiState.scanProgress)
            }

            if (uiState.permissionState != StoragePermissionState.GRANTED_FULL) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = semantic.warningContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = uiState.permissionState.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = semantic.warning
                            )
                            Text(
                                text = uiState.permissionState.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onRequestMediaPermission,
                                    modifier = Modifier.testTag("home_grant_permission_button")
                                ) {
                                    Text(
                                        if (uiState.permissionState == StoragePermissionState.GRANTED_PARTIAL) {
                                            "Select More Media"
                                        } else {
                                            "Grant Video Access"
                                        }
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenSafPicker,
                                    modifier = Modifier.testTag("home_saf_picker_button")
                                ) {
                                    Text("Pick Folder (SAF)")
                                }
                            }
                        }
                    }
                }
            }

            // 4 Metric Cards (2x2 Grid)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCard(
                            title = "Accessible Videos",
                            value = scanResult.totalAccessibleVideos.toString(),
                            subtitle = "${scanResult.discoveredFiles.size} total items",
                            icon = Icons.Default.VideoLibrary,
                            iconTint = MaterialTheme.colorScheme.primary,
                            iconContainer = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = "Scanned Storage",
                            value = FormatUtils.formatBytes(scanResult.totalScannedBytes),
                            subtitle = if (scanResult.volumeStats.availableBytes > 0L) {
                                "${FormatUtils.formatBytes(scanResult.volumeStats.availableBytes)} free"
                            } else "Accessible volume",
                            icon = Icons.Default.SdStorage,
                            iconTint = MaterialTheme.colorScheme.tertiary,
                            iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCard(
                            title = "PW-Related Files",
                            value = scanResult.totalPwRelatedFiles.toString(),
                            subtitle = if (scanResult.totalPwRelatedFiles == 0) "None found in open storage" else "Discovered via scan",
                            icon = Icons.Default.Shield,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = "Restricted Paths",
                            value = scanResult.inaccessibleLocationsCount.toString(),
                            subtitle = "Sandbox / Scoped",
                            icon = Icons.Default.Lock,
                            iconTint = semantic.restricted,
                            iconContainer = semantic.restrictedContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4 Primary Dashboard Action Buttons
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Quick Actions",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DashboardActionButton(
                            label = "Scan Storage",
                            icon = Icons.Default.Radar,
                            isPrimary = true,
                            enabled = !uiState.scanProgress.isScanning,
                            onClick = onScanStorage,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_scan_storage")
                        )
                        DashboardActionButton(
                            label = "Investigate PW Downloads",
                            icon = Icons.AutoMirrored.Filled.ManageSearch,
                            isPrimary = false,
                            onClick = onInvestigatePw,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_investigate_pw")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DashboardActionButton(
                            label = "Browse Videos",
                            icon = Icons.Default.FolderOpen,
                            isPrimary = false,
                            onClick = onBrowseVideos,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_browse_videos")
                        )
                        DashboardActionButton(
                            label = "Storage Diagnostics",
                            icon = Icons.Default.Build,
                            isPrimary = false,
                            onClick = onOpenDiagnostics,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_storage_diagnostics")
                        )
                    }
                }
            }

            // Recent Scan History Preview
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = "Recent Scan History",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            TextButton(onClick = onOpenHistorySettings) {
                                Text("Manage (${uiState.scanHistory.size})")
                            }
                        }

                        if (uiState.scanHistory.isEmpty()) {
                            Text(
                                text = "Tap 'Scan Storage' to log a full scan snapshot into the local Room history database.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            uiState.scanHistory.take(3).forEach { entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = FormatUtils.formatDateTime(entry.scanDateMillis),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "${entry.totalFilesFound} files • ${entry.totalPwRelatedFiles} PW • ${FormatUtils.formatBytes(entry.totalScannedBytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(
                                        text = if (entry.pwInstalled) "PW Present" else "No PW",
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun DashboardActionButton(
    label: String,
    icon: ImageVector,
    isPrimary: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isPrimary) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(60.dp),
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary
            )
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(60.dp),
            shape = MaterialTheme.shapes.medium
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
