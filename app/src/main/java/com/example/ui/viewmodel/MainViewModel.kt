package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.analyzer.FileAnalyzer
import com.example.data.db.AppDatabase
import com.example.data.db.ScanHistoryEntity
import com.example.data.model.DiscoveredFile
import com.example.data.model.FormatCategory
import com.example.data.model.ScanProgress
import com.example.data.model.StoragePermissionState
import com.example.data.model.StorageScanResult
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ScanHistoryRepository
import com.example.data.scanner.PermissionHelper
import com.example.data.scanner.PwPackageInspector
import com.example.data.scanner.ReportGenerator
import com.example.data.scanner.StorageScanner
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SizeFilter(val label: String) {
    ALL("Any Size"),
    UNDER_50_MB("< 50 MB"),
    BETWEEN_50_AND_500_MB("50–500 MB"),
    OVER_500_MB("> 500 MB")
}

enum class PlayableFilter(val label: String) {
    ALL("All Files"),
    PLAYABLE("Playable"),
    UNPLAYABLE("Unplayable")
}

enum class PwFilter(val label: String) {
    ALL("All Sources"),
    PW_RELATED("PW-Related"),
    UNRELATED("Other Media")
}

enum class SortOrder(val label: String) {
    NEWEST("Newest"),
    LARGEST("Largest"),
    NAME("Name A–Z")
}

data class VideoFilterState(
    val searchQuery: String = "",
    val extensionFilter: String = "ALL",
    val sizeFilter: SizeFilter = SizeFilter.ALL,
    val playableFilter: PlayableFilter = PlayableFilter.ALL,
    val pwFilter: PwFilter = PwFilter.ALL,
    val sortOrder: SortOrder = SortOrder.NEWEST
)

data class MainUiState(
    val scanProgress: ScanProgress = ScanProgress(),
    val scanResult: StorageScanResult = StorageScanResult(),
    val permissionState: StoragePermissionState = StoragePermissionState.DENIED,
    val safFolders: List<Uri> = emptyList(),
    val scanHistory: List<ScanHistoryEntity> = emptyList(),
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val filterState: VideoFilterState = VideoFilterState(),
    val filteredVideos: List<DiscoveredFile> = emptyList(),
    val inspectedFile: DiscoveredFile? = null,
    val activeVideo: DiscoveredFile? = null,
    val activeResumePositionMs: Long = 0L,
    val reportPreviewText: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val packageInspector = PwPackageInspector(appContext)
    private val fileAnalyzer = FileAnalyzer(appContext)
    private val scanner = StorageScanner(appContext, fileAnalyzer, packageInspector)
    private val database = AppDatabase.getInstance(appContext)
    private val historyRepo = ScanHistoryRepository(database.scanHistoryDao())
    private val prefsRepo = UserPreferencesRepository(appContext)

    private val scanProgressFlow = MutableStateFlow(ScanProgress())
    private val scanResultFlow = MutableStateFlow(
        StorageScanResult(pwStatus = packageInspector.inspectPwPackage())
    )
    private val permissionStateFlow = MutableStateFlow(
        PermissionHelper.getStoragePermissionState(appContext)
    )
    private val safFoldersFlow = MutableStateFlow(
        PermissionHelper.getPersistedSafFolders(appContext)
    )
    private val filterStateFlow = MutableStateFlow(VideoFilterState())
    private val inspectedFileFlow = MutableStateFlow<DiscoveredFile?>(null)
    private val activeVideoFlow = MutableStateFlow<Pair<DiscoveredFile?, Long>>(null to 0L)
    private val reportTextFlow = MutableStateFlow<String?>(null)

    private var activeScanJob: Job? = null

    val uiState: StateFlow<MainUiState> = combine(
        scanProgressFlow,
        scanResultFlow,
        permissionStateFlow,
        safFoldersFlow,
        historyRepo.allScans,
        prefsRepo.themeMode,
        prefsRepo.dynamicColor,
        filterStateFlow,
        inspectedFileFlow,
        activeVideoFlow,
        reportTextFlow
    ) { values ->
        val progress = values[0] as ScanProgress
        val result = values[1] as StorageScanResult
        val perm = values[2] as StoragePermissionState
        @Suppress("UNCHECKED_CAST")
        val safs = values[3] as List<Uri>
        @Suppress("UNCHECKED_CAST")
        val history = values[4] as List<ScanHistoryEntity>
        val theme = values[5] as AppThemeMode
        val dynamic = values[6] as Boolean
        val filter = values[7] as VideoFilterState
        val inspected = values[8] as DiscoveredFile?
        @Suppress("UNCHECKED_CAST")
        val activePair = values[9] as Pair<DiscoveredFile?, Long>
        val report = values[10] as String?

        MainUiState(
            scanProgress = progress,
            scanResult = result,
            permissionState = perm,
            safFolders = safs,
            scanHistory = history,
            themeMode = theme,
            dynamicColor = dynamic,
            filterState = filter,
            filteredVideos = applyVideoFilters(result.discoveredFiles, filter),
            inspectedFile = inspected,
            activeVideo = activePair.first,
            activeResumePositionMs = activePair.second,
            reportPreviewText = report
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(
            scanResult = scanResultFlow.value,
            permissionState = permissionStateFlow.value,
            safFolders = safFoldersFlow.value
        )
    )

    init {
        refreshPermissionsAndSaf()
        startFullScan(saveToHistory = false)
    }

    fun refreshPermissionsAndSaf() {
        permissionStateFlow.value = PermissionHelper.getStoragePermissionState(appContext)
        safFoldersFlow.value = PermissionHelper.getPersistedSafFolders(appContext)
        val pwStatus = packageInspector.inspectPwPackage()
        scanResultFlow.update { it.copy(pwStatus = pwStatus) }
    }

    fun onSafFolderPicked(uri: Uri) {
        PermissionHelper.takePersistableTreePermission(appContext, uri)
        refreshPermissionsAndSaf()
        startFullScan(saveToHistory = true)
    }

    fun removeSafFolder(uri: Uri) {
        PermissionHelper.releasePersistableTreePermission(appContext, uri)
        refreshPermissionsAndSaf()
        startFullScan(saveToHistory = false)
    }

    fun startFullScan(saveToHistory: Boolean = true) {
        if (activeScanJob?.isActive == true) return
        refreshPermissionsAndSaf()
        activeScanJob = viewModelScope.launch {
            scanProgressFlow.value = ScanProgress(
                isScanning = true,
                currentStage = "Initializing storage scan",
                progressFraction = 0.02f
            )
            try {
                val result = scanner.runFullScan { progress ->
                    scanProgressFlow.value = progress
                }
                scanResultFlow.value = result
                if (saveToHistory) {
                    historyRepo.saveScanResult(result)
                }
            } catch (e: Exception) {
                scanResultFlow.update {
                    it.copy(
                        timestampMillis = System.currentTimeMillis(),
                        errorMessage = "Scan interrupted: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            } finally {
                scanProgressFlow.value = ScanProgress(isScanning = false, progressFraction = 1f)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        filterStateFlow.update { it.copy(searchQuery = query) }
    }

    fun updateExtensionFilter(ext: String) {
        filterStateFlow.update { it.copy(extensionFilter = ext) }
    }

    fun updateSizeFilter(sizeFilter: SizeFilter) {
        filterStateFlow.update { it.copy(sizeFilter = sizeFilter) }
    }

    fun updatePlayableFilter(playableFilter: PlayableFilter) {
        filterStateFlow.update { it.copy(playableFilter = playableFilter) }
    }

    fun updatePwFilter(pwFilter: PwFilter) {
        filterStateFlow.update { it.copy(pwFilter = pwFilter) }
    }

    fun updateSortOrder(sortOrder: SortOrder) {
        filterStateFlow.update { it.copy(sortOrder = sortOrder) }
    }

    fun resetFilters() {
        filterStateFlow.value = VideoFilterState()
    }

    fun openFileAnalyzer(file: DiscoveredFile) {
        inspectedFileFlow.value = file
    }

    fun closeFileAnalyzer() {
        inspectedFileFlow.value = null
    }

    fun openVideoPlayer(file: DiscoveredFile) {
        viewModelScope.launch {
            val savedPos = prefsRepo.getResumePosition(file.uri.toString())
            activeVideoFlow.value = file to savedPos
        }
    }

    fun closeVideoPlayer() {
        activeVideoFlow.value = null to 0L
    }

    fun saveResumePosition(file: DiscoveredFile, positionMs: Long) {
        viewModelScope.launch {
            prefsRepo.saveResumePosition(file.uri.toString(), positionMs)
        }
    }

    fun generateInvestigationReport() {
        reportTextFlow.value = ReportGenerator.buildInvestigationReport(
            scanResult = scanResultFlow.value,
            permissionState = permissionStateFlow.value
        )
    }

    fun dismissReportPreview() {
        reportTextFlow.value = null
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            prefsRepo.setThemeMode(mode)
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setDynamicColor(enabled)
        }
    }

    fun deleteScanHistoryItem(id: Long) {
        viewModelScope.launch {
            historyRepo.deleteScan(id)
        }
    }

    fun clearAllScanHistory() {
        viewModelScope.launch {
            historyRepo.clearAll()
        }
    }

    private fun applyVideoFilters(
        files: List<DiscoveredFile>,
        filter: VideoFilterState
    ): List<DiscoveredFile> {
        val query = filter.searchQuery.trim().lowercase()
        val filtered = files.filter { file ->
            val matchesQuery = query.isEmpty() ||
                file.name.lowercase().contains(query) ||
                file.location.lowercase().contains(query)

            val matchesExt = when (filter.extensionFilter) {
                "ALL" -> true
                "OTHER" -> file.formatCategory in setOf(
                    FormatCategory.OTHER_MEDIA,
                    FormatCategory.UNKNOWN_BINARY
                )
                else -> file.formatCategory.name.equals(filter.extensionFilter, ignoreCase = true) ||
                    file.extension.equals(filter.extensionFilter, ignoreCase = true)
            }

            val mb50 = 50L * 1024L * 1024L
            val mb500 = 500L * 1024L * 1024L
            val matchesSize = when (filter.sizeFilter) {
                SizeFilter.ALL -> true
                SizeFilter.UNDER_50_MB -> file.sizeBytes < mb50
                SizeFilter.BETWEEN_50_AND_500_MB -> file.sizeBytes in mb50..mb500
                SizeFilter.OVER_500_MB -> file.sizeBytes > mb500
            }

            val matchesPlayable = when (filter.playableFilter) {
                PlayableFilter.ALL -> true
                PlayableFilter.PLAYABLE -> file.isPlayable
                PlayableFilter.UNPLAYABLE -> !file.isPlayable
            }

            val matchesPw = when (filter.pwFilter) {
                PwFilter.ALL -> true
                PwFilter.PW_RELATED -> file.isPwRelated
                PwFilter.UNRELATED -> !file.isPwRelated
            }

            matchesQuery && matchesExt && matchesSize && matchesPlayable && matchesPw
        }

        return when (filter.sortOrder) {
            SortOrder.NEWEST -> filtered.sortedByDescending { it.lastModifiedMillis }
            SortOrder.LARGEST -> filtered.sortedByDescending { it.sizeBytes }
            SortOrder.NAME -> filtered.sortedBy { it.name.lowercase() }
        }
    }
}
