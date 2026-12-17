package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.ui.components.DiscoveredFileCard
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.PlayableFilter
import com.example.ui.viewmodel.PwFilter
import com.example.ui.viewmodel.SizeFilter
import com.example.ui.viewmodel.SortOrder

@Composable
fun VideosScreen(
    uiState: MainUiState,
    onSearchQueryChange: (String) -> Unit,
    onExtensionFilterChange: (String) -> Unit,
    onSizeFilterChange: (SizeFilter) -> Unit,
    onPlayableFilterChange: (PlayableFilter) -> Unit,
    onPwFilterChange: (PwFilter) -> Unit,
    onSortOrderChange: (SortOrder) -> Unit,
    onResetFilters: () -> Unit,
    onInspectFile: (DiscoveredFile) -> Unit,
    onPlayFile: (DiscoveredFile) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onPickSafFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filter = uiState.filterState
    var showSortMenu by remember { mutableStateOf(false) }
    var showSizeMenu by remember { mutableStateOf(false) }
    var showMoreFilters by remember { mutableStateOf(false) }

    val extensions = listOf("ALL", "MP4", "MKV", "M4V", "WEBM", "TS", "M3U8", "MPD", "OTHER")

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = filter.searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("videos_search_input"),
                    placeholder = { Text("Search filename or storage path...") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    },
                    trailingIcon = {
                        if (filter.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )
            }

            // Extension Filter Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    extensions.forEach { ext ->
                        FilterChip(
                            selected = filter.extensionFilter == ext,
                            onClick = { onExtensionFilterChange(ext) },
                            label = { Text(if (ext == "ALL") "All Ext" else ext) },
                            modifier = Modifier.testTag("filter_ext_$ext")
                        )
                    }
                }
            }

            // Sort, Size, & Toggle Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        OutlinedButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.testTag("videos_sort_button")
                        ) {
                            Icon(Icons.Default.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(filter.sortOrder.label)
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            SortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    onClick = {
                                        onSortOrderChange(order)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        OutlinedButton(
                            onClick = { showSizeMenu = true },
                            modifier = Modifier.testTag("videos_size_button")
                        ) {
                            Text(filter.sizeFilter.label)
                        }
                        DropdownMenu(
                            expanded = showSizeMenu,
                            onDismissRequest = { showSizeMenu = false }
                        ) {
                            SizeFilter.entries.forEach { sizeOption ->
                                DropdownMenuItem(
                                    text = { Text(sizeOption.label) },
                                    onClick = {
                                        onSizeFilterChange(sizeOption)
                                        showSizeMenu = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showMoreFilters = !showMoreFilters },
                        modifier = Modifier.testTag("videos_more_filters_button")
                    ) {
                        Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Filters")
                    }
                }
            }

            if (showMoreFilters) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PlayableFilter.entries.forEach { pf ->
                                FilterChip(
                                    selected = filter.playableFilter == pf,
                                    onClick = { onPlayableFilterChange(pf) },
                                    label = { Text(pf.label) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PwFilter.entries.forEach { pwf ->
                                FilterChip(
                                    selected = filter.pwFilter == pwf,
                                    onClick = { onPwFilterChange(pwf) },
                                    label = { Text(pwf.label) }
                                )
                            }
                            TextButton(onClick = onResetFilters) {
                                Text("Reset All")
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${uiState.filteredVideos.size} matching files",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onPickSafFolder) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Folder")
                    }
                }
            }

            if (uiState.filteredVideos.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "No Videos Match Current Criteria",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Grant video permission, select a folder via SAF, or reset your active search and filter chips.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = onRequestMediaPermission) {
                                    Text("Grant Access")
                                }
                                OutlinedButton(onClick = onResetFilters) {
                                    Text("Reset Filters")
                                }
                            }
                        }
                    }
                }
            } else {
                items(uiState.filteredVideos, key = { it.id }) { file ->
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
