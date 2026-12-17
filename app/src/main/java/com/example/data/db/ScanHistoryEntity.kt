package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scan_history")
data class ScanHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val scanDateMillis: Long,
    val totalFilesFound: Int,
    val totalAccessibleVideos: Int,
    val totalPwRelatedFiles: Int,
    val totalScannedBytes: Long,
    val inaccessibleLocationsCount: Int,
    val pwInstalled: Boolean,
    val pwVersionName: String?,
    val diagnosticResultsSummary: String
)
