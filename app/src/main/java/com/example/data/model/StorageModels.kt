package com.example.data.model

import android.net.Uri

const val PW_PACKAGE_NAME = "xyz.penpencil.physicswala"

enum class FileClassification(val label: String, val description: String) {
    RECOGNIZED_VIDEO(
        label = "Recognized video",
        description = "Verified video file header and/or playable video track metadata."
    ),
    RECOGNIZED_MEDIA_CONTAINER(
        label = "Recognized media container",
        description = "Valid media container or streaming manifest (e.g. MP4/EBML/M3U8/MPD) detected by signature."
    ),
    UNKNOWN_FILE(
        label = "Unknown file",
        description = "Accessible file whose binary signature does not match known media formats."
    ),
    POSSIBLY_PROTECTED_CONTENT(
        label = "Possibly protected content",
        description = "Contains explicit DRM/protection markers (e.g. PSSH, encv, EXT-X-KEY, ContentProtection) or guarded segment headers."
    ),
    NOT_ENOUGH_EVIDENCE(
        label = "Not enough evidence",
        description = "File header could not be inspected or lacks sufficient bytes to classify reliably."
    )
}

enum class StorageSourceType(val label: String) {
    MEDIA_STORE("MediaStore Index"),
    PUBLIC_STORAGE("Public Storage"),
    ANDROID_MEDIA("Android/media"),
    ANDROID_DATA("Android/data"),
    SAF_USER_FOLDER("User-Selected (SAF)"),
    APP_EXTERNAL("App External Storage")
}

enum class FormatCategory(val label: String) {
    MP4("MP4"),
    MKV("MKV"),
    M4V("M4V"),
    WEBM("WEBM"),
    TS("TS"),
    M3U8("M3U8"),
    DASH("DASH"),
    UNKNOWN_BINARY("Unknown Binary"),
    OTHER_MEDIA("Other Media")
}

enum class StoragePermissionState(val label: String, val detail: String) {
    GRANTED_FULL(
        label = "Full Video Media Access",
        detail = "App can query MediaStore videos and inspect accessible shared media folders."
    ),
    GRANTED_PARTIAL(
        label = "Android 14+ Selected Media",
        detail = "Only user-selected videos are visible via MediaStore. Use SAF or select more media to expand scope."
    ),
    DENIED(
        label = "Media Permission Not Granted",
        detail = "Grant video permission or add folders via Storage Access Framework (SAF) to scan."
    )
}

data class PwPackageStatus(
    val packageName: String = PW_PACKAGE_NAME,
    val isInstalled: Boolean = false,
    val appLabel: String? = null,
    val versionName: String? = null,
    val versionCode: Long? = null,
    val firstInstallTime: Long? = null,
    val lastUpdateTime: Long? = null,
    val targetSdkVersion: Int? = null,
    val apkPath: String? = null,
    val checkError: String? = null
)

data class FileAnalysisDetails(
    val signatureHex: String = "",
    val asciiHeaderPreview: String = "",
    val detectedSignatureName: String = "Uninspected",
    val shannonEntropy: Double? = null,
    val protectionIndicators: List<String> = emptyList(),
    val hasPlayableVideoTrack: Boolean = false,
    val durationMs: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val bitrateBps: Long? = null,
    val codecOrMimeFromMedia: String? = null,
    val classification: FileClassification = FileClassification.NOT_ENOUGH_EVIDENCE,
    val classificationReason: String = "Header inspection pending."
)

data class DiscoveredFile(
    val id: String,
    val uri: Uri,
    val name: String,
    val extension: String,
    val mimeType: String,
    val sizeBytes: Long,
    val location: String,
    val lastModifiedMillis: Long,
    val sourceType: StorageSourceType,
    val formatCategory: FormatCategory,
    val isPlayable: Boolean,
    val isFormatIdentified: Boolean,
    val isPwRelated: Boolean,
    val pwMatchReason: String? = null,
    val analysis: FileAnalysisDetails
)

enum class DiagnosticAccessibility {
    ACCESSIBLE,
    PARTIALLY_ACCESSIBLE,
    RESTRICTED_BY_ANDROID
}

data class StorageDiagnosticCategory(
    val id: String,
    val title: String,
    val subtitle: String,
    val accessibility: DiagnosticAccessibility,
    val accessibleCount: Int,
    val inaccessibleCount: Int,
    val checkedPaths: List<DiagnosticPathCheck>,
    val explanation: String
)

data class DiagnosticPathCheck(
    val pathLabel: String,
    val isAccessible: Boolean,
    val itemCount: Int? = null,
    val statusNote: String
)

data class ScanProgress(
    val isScanning: Boolean = false,
    val currentStage: String = "",
    val currentPath: String = "",
    val filesExamined: Int = 0,
    val filesDiscovered: Int = 0,
    val progressFraction: Float = 0f
)

data class StorageVolumeStats(
    val totalBytes: Long = 0L,
    val availableBytes: Long = 0L,
    val usedBytes: Long = 0L
)

data class StorageScanResult(
    val timestampMillis: Long = 0L,
    val pwStatus: PwPackageStatus = PwPackageStatus(),
    val discoveredFiles: List<DiscoveredFile> = emptyList(),
    val diagnostics: List<StorageDiagnosticCategory> = emptyList(),
    val totalScannedBytes: Long = 0L,
    val inaccessibleLocationsCount: Int = 0,
    val volumeStats: StorageVolumeStats = StorageVolumeStats(),
    val errorMessage: String? = null
) {
    val totalAccessibleVideos: Int
        get() = discoveredFiles.count { it.isPlayable || it.formatCategory != FormatCategory.UNKNOWN_BINARY }

    val totalPwRelatedFiles: Int
        get() = discoveredFiles.count { it.isPwRelated }
}
