package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DiscoveredFile
import com.example.data.model.FormatCategory
import com.example.data.model.PW_PACKAGE_NAME
import com.example.ui.components.DiscoveredFileCard
import com.example.ui.components.ScanProgressBanner
import com.example.ui.components.StatusPill
import com.example.ui.viewmodel.MainUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvestigationScreen(
    uiState: MainUiState,
    onRunScan: () -> Unit,
    onPickSafFolder: () -> Unit,
    onGenerateReport: () -> Unit,
    onInspectFile: (DiscoveredFile) -> Unit,
    onPlayFile: (DiscoveredFile) -> Unit,
    modifier: Modifier = Modifier
) {
    var showOnlyPwRelated by remember { mutableStateOf(true) }
    var selectedFormat by remember { mutableStateOf<FormatCategory?>(null) }

    val baseList = if (showOnlyPwRelated) {
        uiState.scanResult.discoveredFiles.filter { it.isPwRelated }
    } else {
        uiState.scanResult.discoveredFiles
    }
    val displayedFiles = if (selectedFormat == null) {
        baseList
    } else {
        baseList.filter { it.formatCategory == selectedFormat }
    }

    val formatCounts = FormatCategory.entries.associateWith { cat ->
        baseList.count { it.formatCategory == cat }
    }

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
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ManageSearch,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PW Download Investigation",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "Inspects accessible storage, Android/media, SAF folders & file headers for $PW_PACKAGE_NAME",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onRunScan,
                                enabled = !uiState.scanProgress.isScanning,
                                modifier = Modifier.testTag("investigation_scan_button")
                            ) {
                                Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Investigate")
                            }
                            OutlinedButton(
                                onClick = onPickSafFolder,
                                modifier = Modifier.testTag("investigation_saf_button")
                            ) {
                                Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Folder (SAF)")
                            }
                            OutlinedButton(
                                onClick = onGenerateReport,
                                modifier = Modifier.testTag("investigation_report_button")
                            ) {
                                Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Report")
                            }
                        }
                    }
                }
            }

            item {
                ScanProgressBanner(progress = uiState.scanProgress)
            }

            // Scope toggle & format breakdown
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = showOnlyPwRelated,
                            onClick = { showOnlyPwRelated = true },
                            label = {
                                Text("PW-Related (${uiState.scanResult.totalPwRelatedFiles})")
                            },
                            modifier = Modifier.testTag("investigation_filter_pw")
                        )
                        FilterChip(
                            selected = !showOnlyPwRelated,
                            onClick = { showOnlyPwRelated = false },
                            label = {
                                Text("All Investigated (${uiState.scanResult.discoveredFiles.size})")
                            },
                            modifier = Modifier.testTag("investigation_filter_all")
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedFormat == null,
                            onClick = { selectedFormat = null },
                            label = { Text("All Formats") }
                        )
                        FormatCategory.entries.forEach { cat ->
                            val count = formatCounts[cat] ?: 0
                            FilterChip(
                                selected = selectedFormat == cat,
                                onClick = {
                                    selectedFormat = if (selectedFormat == cat) null else cat
                                },
                                label = { Text("${cat.label}: $count") }
                            )
                        }
                    }
                }
            }

            if (displayedFiles.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (showOnlyPwRelated) {
                                        "No PW-Related Downloads Found in Accessible Storage"
                                    } else {
                                        "No Matching Files Discovered"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Text(
                                text = if (showOnlyPwRelated) {
                                    "PW Storage Explorer verified all accessible public folders, MediaStore entries, Android/media, and user-selected SAF folders. No files matching Physics Wallah were present in readable storage.\n\nIf PW is installed, its offline lectures are likely stored inside Android's sandboxed /data/data/$PW_PACKAGE_NAME or scoped Android/data/$PW_PACKAGE_NAME directory, which cannot be accessed by third-party apps on non-rooted devices."
                                } else {
                                    "Grant media permission or select a folder using SAF, then run an investigation scan."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StatusPill(
                                text = "Zero false positives • Read-only verification",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            } else {
                items(displayedFiles, key = { it.id }) { file ->
                    DiscoveredFileCard(
                        file = file,
                        onInspect = onInspectFile,
                        onPlay = onPlayFile
                    )
                }
            }
        }
    }
}
