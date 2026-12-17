package com.example.data.scanner

import android.os.Build
import com.example.data.model.PW_PACKAGE_NAME
import com.example.data.model.StoragePermissionState
import com.example.data.model.StorageScanResult
import com.example.util.FormatUtils

object ReportGenerator {

    fun buildInvestigationReport(
        scanResult: StorageScanResult,
        permissionState: StoragePermissionState
    ): String {
        val sb = StringBuilder()
        sb.appendLine("========================================")
        sb.appendLine("PW STORAGE EXPLORER — INVESTIGATION REPORT")
        sb.appendLine("========================================")
        sb.appendLine("Generated: ${FormatUtils.formatDateTime(System.currentTimeMillis())}")
        sb.appendLine("Last Scan: ${FormatUtils.formatDateTime(scanResult.timestampMillis)}")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
        sb.appendLine("Storage Permission: ${permissionState.label}")
        sb.appendLine()

        sb.appendLine("1. PHYSICS WALLAH PACKAGE STATUS")
        sb.appendLine("----------------------------------------")
        sb.appendLine("Target Package: $PW_PACKAGE_NAME")
        sb.appendLine("Installed: ${if (scanResult.pwStatus.isInstalled) "YES" else "NO"}")
        if (scanResult.pwStatus.isInstalled) {
            sb.appendLine("App Label: ${scanResult.pwStatus.appLabel ?: "Unknown"}")
            sb.appendLine("Version: ${scanResult.pwStatus.versionName ?: "Unknown"} (${scanResult.pwStatus.versionCode ?: 0})")
            sb.appendLine("Target SDK: ${scanResult.pwStatus.targetSdkVersion ?: "Unknown"}")
        }
        sb.appendLine()

        sb.appendLine("2. SCAN SUMMARY")
        sb.appendLine("----------------------------------------")
        sb.appendLine("Total Discovered Files: ${scanResult.discoveredFiles.size}")
        sb.appendLine("Total Accessible Videos: ${scanResult.totalAccessibleVideos}")
        sb.appendLine("Total PW-Related Files Detected: ${scanResult.totalPwRelatedFiles}")
        sb.appendLine("Total Scanned File Volume: ${FormatUtils.formatBytes(scanResult.totalScannedBytes)}")
        sb.appendLine("Inaccessible / Restricted Locations: ${scanResult.inaccessibleLocationsCount}")
        sb.appendLine()

        sb.appendLine("3. STORAGE DIAGNOSTICS BY CATEGORY")
        sb.appendLine("----------------------------------------")
        for (cat in scanResult.diagnostics) {
            sb.appendLine("[${cat.title}] -> ${cat.accessibility.name} (Accessible: ${cat.accessibleCount}, Restricted/Inaccessible: ${cat.inaccessibleCount})")
            for (check in cat.checkedPaths) {
                val state = if (check.isAccessible) "ACCESSIBLE" else "RESTRICTED/UNAVAILABLE"
                sb.appendLine("  - $state | ${check.pathLabel} | ${check.statusNote}")
            }
            sb.appendLine()
        }

        val pwFiles = scanResult.discoveredFiles.filter { it.isPwRelated }
        sb.appendLine("4. PW-RELATED DISCOVERED FILES (${pwFiles.size})")
        sb.appendLine("----------------------------------------")
        if (pwFiles.isEmpty()) {
            sb.appendLine("No PW-related offline files were discovered in accessible storage locations.")
            sb.appendLine("Note: PW offline lectures stored inside /data/data/$PW_PACKAGE_NAME or scoped Android/data are protected by Android sandbox isolation on non-rooted devices.")
        } else {
            for (file in pwFiles.take(50)) {
                sb.appendLine("- ${file.name} (${file.formatCategory.label}, ${FormatUtils.formatBytes(file.sizeBytes)})")
                sb.appendLine("  Location: ${file.location}")
                sb.appendLine("  Classification: ${file.analysis.classification.label} | Playable: ${file.isPlayable}")
                sb.appendLine("  Signature: ${file.analysis.detectedSignatureName}")
            }
        }
        sb.appendLine()
        sb.appendLine("========================================")
        sb.appendLine("Disclaimer: Read-only storage diagnostics. No PW data modified, no DRM bypassed.")
        return sb.toString()
    }
}
