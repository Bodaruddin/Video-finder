package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.scanner.PermissionHelper
import com.example.ui.components.FileAnalyzerBottomSheet
import com.example.ui.components.ReportPreviewDialog
import com.example.ui.player.VideoPlayerScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.InvestigationScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VideosScreen
import com.example.ui.theme.PWStorageExplorerTheme
import com.example.ui.viewmodel.MainViewModel

enum class AppNavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    INVESTIGATION("investigation", "Investigate", Icons.AutoMirrored.Filled.ManageSearch, Icons.AutoMirrored.Outlined.ManageSearch),
    VIDEOS("videos", "Videos", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary),
    DIAGNOSTICS("diagnostics", "Diagnostics", Icons.Filled.Build, Icons.Outlined.Build),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            PWStorageExplorerTheme(
                themeMode = uiState.themeMode,
                dynamicColor = uiState.dynamicColor
            ) {
                PWStorageExplorerApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun PWStorageExplorerApp(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: AppNavDestination.HOME.route

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionsAndSaf()
        viewModel.startFullScan(saveToHistory = true)
    }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.onSafFolderPicked(uri)
        }
    }

    fun navigateToTab(destination: AppNavDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val activeVideo = uiState.activeVideo
    if (activeVideo != null) {
        VideoPlayerScreen(
            file = activeVideo,
            initialResumePositionMs = uiState.activeResumePositionMs,
            onSaveResumePosition = { posMs ->
                viewModel.saveResumePosition(activeVideo, posMs)
            },
            onBack = { viewModel.closeVideoPlayer() }
        )
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar {
                AppNavDestination.entries.forEach { dest ->
                    val selected = currentRoute == dest.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateToTab(dest) },
                        icon = {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = dest.label
                            )
                        },
                        label = { Text(dest.label) },
                        modifier = Modifier.testTag("nav_${dest.route}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
        ) {
            NavHost(
                navController = navController,
                startDestination = AppNavDestination.HOME.route
            ) {
                composable(AppNavDestination.HOME.route) {
                    HomeDashboardScreen(
                        uiState = uiState,
                        onScanStorage = { viewModel.startFullScan(saveToHistory = true) },
                        onInvestigatePw = {
                            navigateToTab(AppNavDestination.INVESTIGATION)
                            viewModel.startFullScan(saveToHistory = true)
                        },
                        onBrowseVideos = { navigateToTab(AppNavDestination.VIDEOS) },
                        onOpenDiagnostics = { navigateToTab(AppNavDestination.DIAGNOSTICS) },
                        onRequestMediaPermission = {
                            permissionLauncher.launch(PermissionHelper.requiredMediaPermissions())
                        },
                        onOpenSafPicker = { safLauncher.launch(null) },
                        onOpenHistorySettings = { navigateToTab(AppNavDestination.SETTINGS) }
                    )
                }

                composable(AppNavDestination.INVESTIGATION.route) {
                    InvestigationScreen(
                        uiState = uiState,
                        onRunScan = { viewModel.startFullScan(saveToHistory = true) },
                        onPickSafFolder = { safLauncher.launch(null) },
                        onGenerateReport = { viewModel.generateInvestigationReport() },
                        onInspectFile = { viewModel.openFileAnalyzer(it) },
                        onPlayFile = { viewModel.openVideoPlayer(it) }
                    )
                }

                composable(AppNavDestination.VIDEOS.route) {
                    VideosScreen(
                        uiState = uiState,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onExtensionFilterChange = viewModel::updateExtensionFilter,
                        onSizeFilterChange = viewModel::updateSizeFilter,
                        onPlayableFilterChange = viewModel::updatePlayableFilter,
                        onPwFilterChange = viewModel::updatePwFilter,
                        onSortOrderChange = viewModel::updateSortOrder,
                        onResetFilters = viewModel::resetFilters,
                        onInspectFile = { viewModel.openFileAnalyzer(it) },
                        onPlayFile = { viewModel.openVideoPlayer(it) },
                        onRequestMediaPermission = {
                            permissionLauncher.launch(PermissionHelper.requiredMediaPermissions())
                        },
                        onPickSafFolder = { safLauncher.launch(null) }
                    )
                }

                composable(AppNavDestination.DIAGNOSTICS.route) {
                    DiagnosticsScreen(
                        uiState = uiState,
                        onAddSafFolder = { safLauncher.launch(null) },
                        onRemoveSafFolder = { viewModel.removeSafFolder(it) },
                        onRefreshDiagnostics = { viewModel.startFullScan(saveToHistory = false) }
                    )
                }

                composable(AppNavDestination.SETTINGS.route) {
                    SettingsScreen(
                        uiState = uiState,
                        onThemeModeChange = viewModel::setThemeMode,
                        onDynamicColorChange = viewModel::setDynamicColor,
                        onRequestMediaPermission = {
                            permissionLauncher.launch(PermissionHelper.requiredMediaPermissions())
                        },
                        onPickSafFolder = { safLauncher.launch(null) },
                        onDeleteHistoryItem = viewModel::deleteScanHistoryItem,
                        onClearAllHistory = viewModel::clearAllScanHistory
                    )
                }
            }
        }
    }

    uiState.inspectedFile?.let { file ->
        FileAnalyzerBottomSheet(
            file = file,
            onDismiss = { viewModel.closeFileAnalyzer() },
            onPlay = { viewModel.openVideoPlayer(it) }
        )
    }

    uiState.reportPreviewText?.let { report ->
        ReportPreviewDialog(
            reportText = report,
            onDismiss = { viewModel.dismissReportPreview() }
        )
    }
}
