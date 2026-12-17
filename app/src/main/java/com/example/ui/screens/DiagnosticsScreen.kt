package com.example.ui.screens

import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DiagnosticAccessibility
import com.example.data.model.PW_PACKAGE_NAME
import com.example.data.model.StorageDiagnosticCategory
import com.example.ui.components.StatusPill
import com.example.ui.components.copyTextToClipboard
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.viewmodel.MainUiState
import com.example.util.FormatUtils

@Composable
fun DiagnosticsScreen(
    uiState: MainUiState,
    onAddSafFolder: () -> Unit,
    onRemoveSafFolder: (Uri) -> Unit,
    onRefreshDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Storage Diagnostics, 1 = ADB Companion

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedSection == 0,
                        onClick = { selectedSection = 0 },
                        leadingIcon = {
                            Icon(Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Storage Diagnostics") },
                        modifier = Modifier.testTag("diag_tab_storage")
                    )
                    FilterChip(
                        selected = selectedSection == 1,
                        onClick = { selectedSection = 1 },
                        leadingIcon = {
                            Icon(Icons.Default.Computer, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("ADB Companion") },
                        modifier = Modifier.testTag("diag_tab_adb")
                    )
                }
            }

            if (selectedSection == 0) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onAddSafFolder,
                            modifier = Modifier.weight(1f).testTag("diag_add_saf_button")
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Select Folder (SAF)")
                        }
                        OutlinedButton(
                            onClick = onRefreshDiagnostics,
                            modifier = Modifier.testTag("diag_refresh_button")
                        ) {
                            Text("Refresh")
                        }
                    }
                }

                if (uiState.safFolders.isNotEmpty()) {
                    item {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Authorized SAF Folders (${uiState.safFolders.size})",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                uiState.safFolders.forEach { uri ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = uri.lastPathSegment ?: uri.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = MonoFontFamily,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = { onRemoveSafFolder(uri) }) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Remove SAF folder permission"
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                items(uiState.scanResult.diagnostics, key = { it.id }) { category ->
                    DiagnosticCategoryCard(category = category)
                }
            } else {
                item {
                    AdbCompanionSection(uiState = uiState)
                }
            }
        }
    }
}

@Composable
private fun DiagnosticCategoryCard(category: StorageDiagnosticCategory) {
    val semantic = LocalSemanticColors.current
    var expanded by remember { mutableStateOf(true) }

    val (pillBg, pillFg, pillText, pillIcon) = when (category.accessibility) {
        DiagnosticAccessibility.ACCESSIBLE -> Tuple4(
            semantic.successContainer,
            semantic.success,
            "Accessible",
            Icons.Default.CheckCircle
        )
        DiagnosticAccessibility.PARTIALLY_ACCESSIBLE -> Tuple4(
            semantic.warningContainer,
            semantic.warning,
            "Partial",
            Icons.Default.WarningAmber
        )
        DiagnosticAccessibility.RESTRICTED_BY_ANDROID -> Tuple4(
            semantic.restrictedContainer,
            semantic.restricted,
            "Restricted",
            Icons.Default.Lock
        )
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = category.title,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = category.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = pillText,
                    containerColor = pillBg,
                    contentColor = pillFg,
                    icon = pillIcon
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand"
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = category.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    category.checkedPaths.forEach { check ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = check.pathLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (check.isAccessible) "OK" else "BLOCKED",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (check.isAccessible) semantic.success else semantic.restricted
                                )
                            }
                            Text(
                                text = check.statusNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdbCompanionSection(uiState: MainUiState) {
    val context = LocalContext.current
    val pw = uiState.scanResult.pwStatus
    val vol = uiState.scanResult.volumeStats

    val adbCommands = listOf(
        "Check connected phone" to "adb devices",
        "Locate PW APK package path" to "adb shell pm path $PW_PACKAGE_NAME",
        "Inspect PW package & permissions info" to "adb shell dumpsys package $PW_PACKAGE_NAME",
        "View permitted device disk stats" to "adb shell dumpsys diskstats",
        "List public Android/media folder" to "adb shell ls -la /sdcard/Android/media/",
        "Query MediaStore video entries" to "adb shell content query --uri content://media/external/video/media --projection _display_name:_size:mime_type",
        "Check app-ops permission status" to "adb shell dumpsys appops $PW_PACKAGE_NAME"
    )

    val telemetrySummary = buildString {
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
        appendLine("Target Package: ${pw.packageName} (Installed: ${pw.isInstalled}, Version: ${pw.versionName ?: "N/A"})")
        appendLine("External Volume: ${FormatUtils.formatBytes(vol.usedBytes)} used / ${FormatUtils.formatBytes(vol.totalBytes)} total")
        appendLine("Media Permission: ${uiState.permissionState.label}")
        appendLine("Accessible Videos Found: ${uiState.scanResult.totalAccessibleVideos}")
        appendLine("PW-Related Files Found: ${uiState.scanResult.totalPwRelatedFiles}")
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Computer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Windows USB Debugging Guide",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Text(
                    text = "1. On your Android phone, open Settings > About Phone and tap Build Number 7 times to enable Developer Options.\n" +
                        "2. Open Settings > System > Developer Options and turn on USB Debugging.\n" +
                        "3. Download official Android SDK Platform-Tools on Windows and extract to C:\\platform-tools.\n" +
                        "4. Connect your phone via USB, select File Transfer, and accept the RSA debugging prompt on the phone.\n" +
                        "5. Open PowerShell or Command Prompt in C:\\platform-tools and run the permitted read-only commands below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "Non-root compliance: ADB shell runs under standard shell privileges and does not bypass Android sandbox restrictions or extract protected PW private data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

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
                    Text(
                        text = "On-Device Permitted Telemetry",
                        style = MaterialTheme.typography.titleMedium
                    )
                    IconButton(
                        onClick = {
                            copyTextToClipboard(context, "Device Telemetry", telemetrySummary)
                        }
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy telemetry summary")
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = telemetrySummary.trimEnd(),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }
        }

        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Permitted ADB Diagnostic Commands",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                adbCommands.forEach { (title, cmd) ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = cmd,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { copyTextToClipboard(context, title, cmd) }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy $title command"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Tuple4<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
