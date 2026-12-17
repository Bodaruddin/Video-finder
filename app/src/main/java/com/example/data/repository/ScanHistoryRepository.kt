package com.example.data.repository

import com.example.data.db.ScanHistoryDao
import com.example.data.db.ScanHistoryEntity
import com.example.data.model.StorageScanResult
import kotlinx.coroutines.flow.Flow

class ScanHistoryRepository(private val dao: ScanHistoryDao) {

    val allScans: Flow<List<ScanHistoryEntity>> = dao.getAllScans()

    suspend fun saveScanResult(result: StorageScanResult) {
        val diagSummary = result.diagnostics.joinToString(" | ") { cat ->
            "${cat.title}: ${cat.accessibility.name.lowercase()} (${cat.accessibleCount} ok, ${cat.inaccessibleCount} restricted)"
        }
        val entity = ScanHistoryEntity(
            scanDateMillis = result.timestampMillis,
            totalFilesFound = result.discoveredFiles.size,
            totalAccessibleVideos = result.totalAccessibleVideos,
            totalPwRelatedFiles = result.totalPwRelatedFiles,
            totalScannedBytes = result.totalScannedBytes,
            inaccessibleLocationsCount = result.inaccessibleLocationsCount,
            pwInstalled = result.pwStatus.isInstalled,
            pwVersionName = result.pwStatus.versionName,
            diagnosticResultsSummary = diagSummary
        )
        dao.insertScan(entity)
    }

    suspend fun deleteScan(id: Long) {
        dao.deleteScanById(id)
    }

    suspend fun clearAll() {
        dao.clearAllScans()
    }
}
