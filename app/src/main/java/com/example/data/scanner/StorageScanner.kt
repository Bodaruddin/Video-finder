package com.example.data.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.data.analyzer.FileAnalyzer
import com.example.data.model.DiagnosticAccessibility
import com.example.data.model.DiagnosticPathCheck
import com.example.data.model.DiscoveredFile
import com.example.data.model.FileClassification
import com.example.data.model.FormatCategory
import com.example.data.model.PW_PACKAGE_NAME
import com.example.data.model.ScanProgress
import com.example.data.model.StorageDiagnosticCategory
import com.example.data.model.StorageScanResult
import com.example.data.model.StorageSourceType
import com.example.data.model.StorageVolumeStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class StorageScanner(
    private val context: Context,
    private val fileAnalyzer: FileAnalyzer,
    private val packageInspector: PwPackageInspector
) {

    private val videoAndManifestExtensions = setOf(
        "mp4", "mkv", "m4v", "webm", "ts", "m3u8", "mpd", "3gp", "mov", "avi", "flv"
    )

    private val pwKeywords = listOf(
        "xyz.penpencil.physicswala",
        "physicswala",
        "physics_wallah",
        "physics wallah",
        "penpencil"
    )

    suspend fun runFullScan(
        onProgress: (ScanProgress) -> Unit
    ): StorageScanResult = withContext(Dispatchers.IO) {
        val timestamp = System.currentTimeMillis()
        val discoveredByKey = LinkedHashMap<String, DiscoveredFile>()
        var filesExamined = 0
        var totalScannedBytes = 0L

        fun report(stage: String, path: String, fraction: Float) {
            onProgress(
                ScanProgress(
                    isScanning = true,
                    currentStage = stage,
                    currentPath = path,
                    filesExamined = filesExamined,
                    filesDiscovered = discoveredByKey.size,
                    progressFraction = fraction.coerceIn(0f, 1f)
                )
            )
        }

        report("Checking Physics Wallah package", PW_PACKAGE_NAME, 0.05f)
        val pwStatus = packageInspector.inspectPwPackage()
        val volumeStats = readExternalVolumeStats()

        // 1. MediaStore Video Query
        report("Querying MediaStore video index", "MediaStore.Video.Media", 0.15f)
        val mediaStoreChecks = mutableListOf<DiagnosticPathCheck>()
        var mediaStoreCount = 0
        try {
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            val projection = buildList {
                add(MediaStore.Video.Media._ID)
                add(MediaStore.Video.Media.DISPLAY_NAME)
                add(MediaStore.Video.Media.SIZE)
                add(MediaStore.Video.Media.DATE_MODIFIED)
                add(MediaStore.Video.Media.MIME_TYPE)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Video.Media.RELATIVE_PATH)
                }
                @Suppress("DEPRECATION")
                add(MediaStore.Video.Media.DATA)
            }.toTypedArray()

            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else -1
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)

                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    filesExamined++
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "video_$id"
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val modifiedSec = cursor.getLong(dateCol)
                    val reportedMime = cursor.getString(mimeCol)
                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol) else null
                    val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val displayLocation = rawPath ?: relPath ?: "MediaStore Video #$id"

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                    val analysis = fileAnalyzer.analyzeUri(
                        uri = contentUri,
                        fileName = name,
                        extension = ext,
                        reportedMime = reportedMime,
                        sizeBytes = size,
                        filePathIfLocal = rawPath
                    )
                    val formatCategory = resolveFormatCategory(ext, analysis.detectedSignatureName)
                    val pwReason = detectPwMatchReason(displayLocation, name)
                    val dedupKey = rawPath?.lowercase(Locale.US) ?: contentUri.toString()

                    val item = DiscoveredFile(
                        id = dedupKey,
                        uri = contentUri,
                        name = name,
                        extension = ext.ifEmpty { "none" },
                        mimeType = FileAnalyzer.inferMimeType(ext, analysis.codecOrMimeFromMedia ?: reportedMime),
                        sizeBytes = size,
                        location = displayLocation,
                        lastModifiedMillis = modifiedSec * 1000L,
                        sourceType = StorageSourceType.MEDIA_STORE,
                        formatCategory = formatCategory,
                        isPlayable = analysis.hasPlayableVideoTrack || formatCategory in playableFormats(),
                        isFormatIdentified = analysis.classification == FileClassification.RECOGNIZED_VIDEO ||
                            analysis.classification == FileClassification.RECOGNIZED_MEDIA_CONTAINER,
                        isPwRelated = pwReason != null,
                        pwMatchReason = pwReason,
                        analysis = analysis
                    )
                    discoveredByKey[dedupKey] = item
                    totalScannedBytes += size
                    mediaStoreCount++
                    if (filesExamined % 10 == 0) {
                        report("Indexing MediaStore videos", displayLocation, 0.25f)
                    }
                }
            }
            mediaStoreChecks.add(
                DiagnosticPathCheck(
                    pathLabel = "MediaStore.Video.Media (External)",
                    isAccessible = true,
                    itemCount = mediaStoreCount,
                    statusNote = "Queried $mediaStoreCount indexed video entries permitted by current OS media grant."
                )
            )
        } catch (e: SecurityException) {
            mediaStoreChecks.add(
                DiagnosticPathCheck(
                    pathLabel = "MediaStore.Video.Media (External)",
                    isAccessible = false,
                    statusNote = "Permission denied: ${e.localizedMessage}"
                )
            )
        } catch (e: Exception) {
            mediaStoreChecks.add(
                DiagnosticPathCheck(
                    pathLabel = "MediaStore.Video.Media (External)",
                    isAccessible = false,
                    statusNote = "Query failed: ${e.localizedMessage}"
                )
            )
        }

        // 2. Public Storage Folders + PW Public Candidate Folders
        report("Scanning accessible public storage", "/sdcard/", 0.42f)
        @Suppress("DEPRECATION")
        val extRoot = Environment.getExternalStorageDirectory()
        val publicPathChecks = mutableListOf<DiagnosticPathCheck>()
        publicPathChecks.addAll(mediaStoreChecks)
        var publicAccessibleCount = mediaStoreCount
        var publicInaccessibleCount = if (mediaStoreChecks.any { !it.isAccessible }) 1 else 0

        val publicDirs = listOf(
            "Movies",
            "Download",
            "Downloads",
            "Documents",
            "DCIM",
            "PhysicsWallah",
            "Physics Wallah",
            "PW"
        )
        for (dirName in publicDirs) {
            currentCoroutineContext().ensureActive()
            val dir = File(extRoot, dirName)
            if (!dir.exists()) continue
            val isPwFolder = detectPwMatchReason(dir.absolutePath, dir.name) != null
            val children = dir.listFiles()
            if (dir.canRead() && children != null) {
                var dirFound = 0
                scanDirectoryTree(
                    dir = dir,
                    sourceType = StorageSourceType.PUBLIC_STORAGE,
                    includeUnknownBinaries = isPwFolder,
                    maxDepth = 4,
                    onFile = { discovered ->
                        filesExamined++
                        if (!discoveredByKey.containsKey(discovered.id)) {
                            discoveredByKey[discovered.id] = discovered
                            totalScannedBytes += discovered.sizeBytes
                        }
                        dirFound++
                        publicAccessibleCount++
                    },
                    onStep = { p -> report("Scanning public storage", p, 0.50f) }
                )
                publicPathChecks.add(
                    DiagnosticPathCheck(
                        pathLabel = dir.absolutePath,
                        isAccessible = true,
                        itemCount = dirFound,
                        statusNote = "Readable directory ($dirFound matching items found)."
                    )
                )
            } else {
                publicInaccessibleCount++
                publicPathChecks.add(
                    DiagnosticPathCheck(
                        pathLabel = dir.absolutePath,
                        isAccessible = false,
                        statusNote = "Directory exists but read access is restricted by scoped storage."
                    )
                )
            }
        }

        // 3. Android/media and Android/data checks
        report("Checking Android/media & Android/data", "Android/media/$PW_PACKAGE_NAME", 0.62f)
        val androidMediaRoot = File(extRoot, "Android/media")
        val androidMediaPw = File(androidMediaRoot, PW_PACKAGE_NAME)
        val androidDataPw = File(extRoot, "Android/data/$PW_PACKAGE_NAME")
        val androidObbPw = File(extRoot, "Android/obb/$PW_PACKAGE_NAME")

        val appExtChecks = mutableListOf<DiagnosticPathCheck>()
        var appExtAccessibleCount = 0
        var appExtInaccessibleCount = 0

        // Check Android/media/xyz.penpencil.physicswala
        if (androidMediaPw.exists()) {
            val mediaFiles = androidMediaPw.listFiles()
            if (androidMediaPw.canRead() && mediaFiles != null) {
                var count = 0
                scanDirectoryTree(
                    dir = androidMediaPw,
                    sourceType = StorageSourceType.ANDROID_MEDIA,
                    includeUnknownBinaries = true,
                    maxDepth = 5,
                    onFile = { discovered ->
                        filesExamined++
                        if (!discoveredByKey.containsKey(discovered.id)) {
                            discoveredByKey[discovered.id] = discovered
                            totalScannedBytes += discovered.sizeBytes
                        }
                        count++
                        appExtAccessibleCount++
                    },
                    onStep = { p -> report("Investigating Android/media PW folder", p, 0.68f) }
                )
                publicPathChecks.add(
                    DiagnosticPathCheck(
                        pathLabel = androidMediaPw.absolutePath,
                        isAccessible = true,
                        itemCount = count,
                        statusNote = "PW Android/media directory is accessible ($count files discovered)."
                    )
                )
            } else {
                publicInaccessibleCount++
                publicPathChecks.add(
                    DiagnosticPathCheck(
                        pathLabel = androidMediaPw.absolutePath,
                        isAccessible = false,
                        statusNote = "PW Android/media directory exists but cannot be listed without permission/SAF."
                    )
                )
            }
        } else {
            publicPathChecks.add(
                DiagnosticPathCheck(
                    pathLabel = androidMediaPw.absolutePath,
                    isAccessible = true,
                    itemCount = 0,
                    statusNote = "PW Android/media directory not present on shared storage."
                )
            )
        }

        // Check this app's own external storage
        val ownExternalDir = context.getExternalFilesDir(null)
        val ownExternalCache = context.externalCacheDir
        listOfNotNull(ownExternalDir, ownExternalCache).forEach { dir ->
            val files = dir.listFiles()
            if (dir.canRead() && files != null) {
                var ownCount = 0
                scanDirectoryTree(
                    dir = dir,
                    sourceType = StorageSourceType.APP_EXTERNAL,
                    includeUnknownBinaries = false,
                    maxDepth = 3,
                    onFile = { discovered ->
                        filesExamined++
                        if (!discoveredByKey.containsKey(discovered.id)) {
                            discoveredByKey[discovered.id] = discovered
                            totalScannedBytes += discovered.sizeBytes
                        }
                        ownCount++
                        appExtAccessibleCount++
                    },
                    onStep = { p -> report("Checking app external storage", p, 0.72f) }
                )
                appExtChecks.add(
                    DiagnosticPathCheck(
                        pathLabel = dir.absolutePath,
                        isAccessible = true,
                        itemCount = ownCount,
                        statusNote = "This app's own external directory is readable ($ownCount media files)."
                    )
                )
            }
        }

        // Check PW Android/data & Android/obb
        listOf(androidDataPw to "PW Android/data", androidObbPw to "PW Android/obb").forEach { (dir, label) ->
            val listed = runCatching { dir.listFiles() }.getOrNull()
            if (dir.exists() && dir.canRead() && listed != null) {
                var count = 0
                scanDirectoryTree(
                    dir = dir,
                    sourceType = StorageSourceType.ANDROID_DATA,
                    includeUnknownBinaries = true,
                    maxDepth = 5,
                    onFile = { discovered ->
                        filesExamined++
                        if (!discoveredByKey.containsKey(discovered.id)) {
                            discoveredByKey[discovered.id] = discovered
                            totalScannedBytes += discovered.sizeBytes
                        }
                        count++
                        appExtAccessibleCount++
                    },
                    onStep = { p -> report("Investigating $label", p, 0.76f) }
                )
                appExtChecks.add(
                    DiagnosticPathCheck(
                        pathLabel = dir.absolutePath,
                        isAccessible = true,
                        itemCount = count,
                        statusNote = "$label directory accessible ($count files inspected)."
                    )
                )
            } else {
                appExtInaccessibleCount++
                val reason = when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                        "Restricted on Android 11+ (API ${Build.VERSION.SDK_INT}): Scoped Storage blocks other apps from reading Android/data & Android/obb."
                    !dir.exists() ->
                        "Directory not visible or does not exist on external storage."
                    else ->
                        "Read permission denied by OS."
                }
                appExtChecks.add(
                    DiagnosticPathCheck(
                        pathLabel = dir.absolutePath,
                        isAccessible = false,
                        statusNote = reason
                    )
                )
            }
        }

        // 4. User-Selected SAF Folders
        report("Scanning user-selected SAF folders", "Storage Access Framework", 0.82f)
        val safUris = PermissionHelper.getPersistedSafFolders(context)
        val safChecks = mutableListOf<DiagnosticPathCheck>()
        var safAccessibleCount = 0
        var safInaccessibleCount = 0

        if (safUris.isEmpty()) {
            safChecks.add(
                DiagnosticPathCheck(
                    pathLabel = "No user-selected SAF folders configured",
                    isAccessible = false,
                    statusNote = "Tap 'Select Folder (SAF)' in Investigation or Diagnostics to grant read access to a specific folder."
                )
            )
        } else {
            for (treeUri in safUris) {
                currentCoroutineContext().ensureActive()
                val docTree = DocumentFile.fromTreeUri(context, treeUri)
                if (docTree != null && docTree.exists() && docTree.canRead()) {
                    var safFolderCount = 0
                    val treeName = docTree.name ?: treeUri.lastPathSegment ?: "SAF Folder"
                    val isPwTree = detectPwMatchReason(treeUri.toString(), treeName) != null
                    scanDocumentTree(
                        doc = docTree,
                        parentPath = "SAF:/$treeName",
                        includeUnknownBinaries = true,
                        forcePwParent = isPwTree,
                        maxDepth = 5,
                        onFile = { discovered ->
                            filesExamined++
                            if (!discoveredByKey.containsKey(discovered.id)) {
                                discoveredByKey[discovered.id] = discovered
                                totalScannedBytes += discovered.sizeBytes
                            }
                            safFolderCount++
                            safAccessibleCount++
                        },
                        onStep = { p -> report("Scanning SAF folder", p, 0.90f) }
                    )
                    safChecks.add(
                        DiagnosticPathCheck(
                            pathLabel = treeName,
                            isAccessible = true,
                            itemCount = safFolderCount,
                            statusNote = "SAF folder accessible ($safFolderCount files inspected)."
                        )
                    )
                } else {
                    safInaccessibleCount++
                    safChecks.add(
                        DiagnosticPathCheck(
                            pathLabel = treeUri.toString(),
                            isAccessible = false,
                            statusNote = "SAF URI permission expired or folder no longer exists."
                        )
                    )
                }
            }
        }

        // 5. Private Internal Storage Diagnostic (Read-only sandbox check)
        report("Evaluating private sandbox boundaries", "/data/data/$PW_PACKAGE_NAME", 0.96f)
        val pwPrivateDir = File("/data/data/$PW_PACKAGE_NAME")
        val pwUser0PrivateDir = File("/data/user/0/$PW_PACKAGE_NAME")
        val privateChecks = listOf(
            DiagnosticPathCheck(
                pathLabel = pwPrivateDir.absolutePath,
                isAccessible = false,
                statusNote = "Protected by Android Linux UID sandbox & SELinux (${if (pwStatus.isInstalled) "PW is installed" else "PW package not detected"}). Ordinary apps cannot access another app's private internal storage on a non-rooted device."
            ),
            DiagnosticPathCheck(
                pathLabel = pwUser0PrivateDir.absolutePath,
                isAccessible = false,
                statusNote = "Protected per-user app private data directory (/data/user/0). Access restricted to owning app UID only."
            ),
            DiagnosticPathCheck(
                pathLabel = context.filesDir.absolutePath,
                isAccessible = true,
                itemCount = context.filesDir.listFiles()?.size ?: 0,
                statusNote = "PW Storage Explorer's own private internal directory (accessible only to this app)."
            )
        )
        val privateInaccessibleCount = 2

        val diagnostics = listOf(
            StorageDiagnosticCategory(
                id = "public_storage",
                title = "A. Public Storage",
                subtitle = "MediaStore index, shared Movies/Downloads, and Android/media",
                accessibility = when {
                    publicAccessibleCount > 0 && publicInaccessibleCount == 0 -> DiagnosticAccessibility.ACCESSIBLE
                    publicAccessibleCount > 0 -> DiagnosticAccessibility.PARTIALLY_ACCESSIBLE
                    else -> DiagnosticAccessibility.RESTRICTED_BY_ANDROID
                },
                accessibleCount = publicAccessibleCount,
                inaccessibleCount = publicInaccessibleCount,
                checkedPaths = publicPathChecks,
                explanation = "Public media collections are accessible via MediaStore when video permissions are granted. Android/media is shared media space, though individual folders may require SAF on newer Android builds."
            ),
            StorageDiagnosticCategory(
                id = "user_selected_storage",
                title = "B. User-Selected Storage (SAF)",
                subtitle = "Folders explicitly authorized through Storage Access Framework",
                accessibility = when {
                    safUris.isNotEmpty() && safInaccessibleCount == 0 -> DiagnosticAccessibility.ACCESSIBLE
                    safUris.isNotEmpty() -> DiagnosticAccessibility.PARTIALLY_ACCESSIBLE
                    else -> DiagnosticAccessibility.PARTIALLY_ACCESSIBLE
                },
                accessibleCount = safAccessibleCount,
                inaccessibleCount = safInaccessibleCount,
                checkedPaths = safChecks,
                explanation = "SAF lets you explicitly pick folders to inspect without broad all-files permissions. Android blocks choosing root /Android/data or /Android/obb on Android 13+, but other accessible directories work."
            ),
            StorageDiagnosticCategory(
                id = "app_external_storage",
                title = "C. App-Specific External Storage",
                subtitle = "This app's external files & external Android/data boundaries",
                accessibility = if (appExtInaccessibleCount > 0) DiagnosticAccessibility.PARTIALLY_ACCESSIBLE else DiagnosticAccessibility.ACCESSIBLE,
                accessibleCount = appExtAccessibleCount,
                inaccessibleCount = appExtInaccessibleCount,
                checkedPaths = appExtChecks,
                explanation = "An app can freely read its own Android/data/<package> directory. Since Android 11 (API 30), Scoped Storage prevents third-party apps from reading another app's Android/data/xyz.penpencil.physicswala folder."
            ),
            StorageDiagnosticCategory(
                id = "private_internal_storage",
                title = "D. Private Internal Storage",
                subtitle = "App sandbox protection for /data/data/$PW_PACKAGE_NAME",
                accessibility = DiagnosticAccessibility.RESTRICTED_BY_ANDROID,
                accessibleCount = 1,
                inaccessibleCount = privateInaccessibleCount,
                checkedPaths = privateChecks,
                explanation = "Why ordinary apps cannot access PW's private storage: Every Android app runs under a unique Linux User ID (UID) with strict SELinux Mandatory Access Control. Private internal storage (/data/data/xyz.penpencil.physicswala) has 0700 permissions owned exclusively by PW's UID, so non-rooted third-party apps cannot read or recover offline lectures stored there."
            )
        )

        val totalInaccessible = publicInaccessibleCount + safInaccessibleCount + appExtInaccessibleCount + privateInaccessibleCount

        report("Finalizing scan report", "Complete", 1f)

        StorageScanResult(
            timestampMillis = timestamp,
            pwStatus = pwStatus,
            discoveredFiles = discoveredByKey.values.sortedByDescending { it.lastModifiedMillis },
            diagnostics = diagnostics,
            totalScannedBytes = totalScannedBytes,
            inaccessibleLocationsCount = totalInaccessible,
            volumeStats = volumeStats
        )
    }

    private suspend fun scanDirectoryTree(
        dir: File,
        sourceType: StorageSourceType,
        includeUnknownBinaries: Boolean,
        maxDepth: Int,
        depth: Int = 0,
        onFile: (DiscoveredFile) -> Unit,
        onStep: (String) -> Unit
    ) {
        if (depth > maxDepth) return
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            currentCoroutineContext().ensureActive()
            if (child.isDirectory) {
                if (child.name == ".thumbnails" || child.name == ".trash") continue
                val childIsPw = includeUnknownBinaries || detectPwMatchReason(child.absolutePath, child.name) != null
                scanDirectoryTree(
                    dir = child,
                    sourceType = sourceType,
                    includeUnknownBinaries = childIsPw,
                    maxDepth = maxDepth,
                    depth = depth + 1,
                    onFile = onFile,
                    onStep = onStep
                )
            } else if (child.isFile) {
                val ext = child.extension.lowercase(Locale.US)
                val isMediaExt = ext in videoAndManifestExtensions
                if (!isMediaExt && !includeUnknownBinaries) continue
                if (child.name.startsWith(".nomedia")) continue

                onStep(child.absolutePath)
                val uri = Uri.fromFile(child)
                val analysis = fileAnalyzer.analyzeUri(
                    uri = uri,
                    fileName = child.name,
                    extension = ext,
                    reportedMime = null,
                    sizeBytes = child.length(),
                    filePathIfLocal = child.absolutePath
                )
                val formatCategory = resolveFormatCategory(ext, analysis.detectedSignatureName)
                val pwReason = detectPwMatchReason(child.absolutePath, child.name)
                val dedupKey = child.absolutePath.lowercase(Locale.US)

                onFile(
                    DiscoveredFile(
                        id = dedupKey,
                        uri = uri,
                        name = child.name,
                        extension = ext.ifEmpty { "none" },
                        mimeType = FileAnalyzer.inferMimeType(ext, analysis.codecOrMimeFromMedia),
                        sizeBytes = child.length(),
                        location = child.absolutePath,
                        lastModifiedMillis = child.lastModified(),
                        sourceType = sourceType,
                        formatCategory = formatCategory,
                        isPlayable = analysis.hasPlayableVideoTrack || formatCategory in playableFormats(),
                        isFormatIdentified = analysis.classification == FileClassification.RECOGNIZED_VIDEO ||
                            analysis.classification == FileClassification.RECOGNIZED_MEDIA_CONTAINER,
                        isPwRelated = pwReason != null,
                        pwMatchReason = pwReason,
                        analysis = analysis
                    )
                )
            }
        }
    }

    private suspend fun scanDocumentTree(
        doc: DocumentFile,
        parentPath: String,
        includeUnknownBinaries: Boolean,
        forcePwParent: Boolean,
        maxDepth: Int,
        depth: Int = 0,
        onFile: (DiscoveredFile) -> Unit,
        onStep: (String) -> Unit
    ) {
        if (depth > maxDepth) return
        val children = runCatching { doc.listFiles() }.getOrNull() ?: return
        for (child in children) {
            currentCoroutineContext().ensureActive()
            val childName = child.name ?: continue
            val currentPath = "$parentPath/$childName"
            if (child.isDirectory) {
                val childPw = forcePwParent || detectPwMatchReason(currentPath, childName) != null
                scanDocumentTree(
                    doc = child,
                    parentPath = currentPath,
                    includeUnknownBinaries = includeUnknownBinaries,
                    forcePwParent = childPw,
                    maxDepth = maxDepth,
                    depth = depth + 1,
                    onFile = onFile,
                    onStep = onStep
                )
            } else if (child.isFile) {
                val ext = childName.substringAfterLast('.', "").lowercase(Locale.US)
                val isMediaExt = ext in videoAndManifestExtensions
                if (!isMediaExt && !includeUnknownBinaries && !forcePwParent) continue
                if (childName == ".nomedia") continue

                onStep(currentPath)
                val size = child.length()
                val analysis = fileAnalyzer.analyzeUri(
                    uri = child.uri,
                    fileName = childName,
                    extension = ext,
                    reportedMime = child.type,
                    sizeBytes = size,
                    filePathIfLocal = null
                )
                val formatCategory = resolveFormatCategory(ext, analysis.detectedSignatureName)
                val pwReason = detectPwMatchReason(currentPath, childName)
                    ?: if (forcePwParent) "Inside user-selected PW-named folder" else null

                onFile(
                    DiscoveredFile(
                        id = child.uri.toString(),
                        uri = child.uri,
                        name = childName,
                        extension = ext.ifEmpty { "none" },
                        mimeType = FileAnalyzer.inferMimeType(ext, analysis.codecOrMimeFromMedia ?: child.type),
                        sizeBytes = size,
                        location = currentPath,
                        lastModifiedMillis = child.lastModified(),
                        sourceType = StorageSourceType.SAF_USER_FOLDER,
                        formatCategory = formatCategory,
                        isPlayable = analysis.hasPlayableVideoTrack || formatCategory in playableFormats(),
                        isFormatIdentified = analysis.classification == FileClassification.RECOGNIZED_VIDEO ||
                            analysis.classification == FileClassification.RECOGNIZED_MEDIA_CONTAINER,
                        isPwRelated = pwReason != null,
                        pwMatchReason = pwReason,
                        analysis = analysis
                    )
                )
            }
        }
    }

    private fun resolveFormatCategory(ext: String, signatureName: String): FormatCategory {
        val fromExt = FileAnalyzer.formatCategoryFromExtension(ext)
        if (fromExt != FormatCategory.UNKNOWN_BINARY) return fromExt
        return when {
            signatureName.contains("MP4", ignoreCase = true) -> FormatCategory.MP4
            signatureName.contains("WebM", ignoreCase = true) -> FormatCategory.WEBM
            signatureName.contains("Matroska", ignoreCase = true) -> FormatCategory.MKV
            signatureName.contains("MPEG Transport", ignoreCase = true) -> FormatCategory.TS
            signatureName.contains("HLS", ignoreCase = true) -> FormatCategory.M3U8
            signatureName.contains("DASH", ignoreCase = true) -> FormatCategory.DASH
            else -> FormatCategory.UNKNOWN_BINARY
        }
    }

    private fun playableFormats(): Set<FormatCategory> = setOf(
        FormatCategory.MP4,
        FormatCategory.MKV,
        FormatCategory.M4V,
        FormatCategory.WEBM,
        FormatCategory.TS,
        FormatCategory.M3U8,
        FormatCategory.DASH,
        FormatCategory.OTHER_MEDIA
    )

    private fun detectPwMatchReason(fullPath: String, fileName: String): String? {
        val lowerPath = fullPath.lowercase(Locale.US)
        val lowerName = fileName.lowercase(Locale.US)
        for (keyword in pwKeywords) {
            if (lowerPath.contains(keyword)) {
                return "Path matches '$keyword'"
            }
            if (lowerName.contains(keyword)) {
                return "Filename matches '$keyword'"
            }
        }
        return null
    }

    private fun readExternalVolumeStats(): StorageVolumeStats {
        return runCatching {
            @Suppress("DEPRECATION")
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val total = stat.totalBytes
            val avail = stat.availableBytes
            StorageVolumeStats(
                totalBytes = total,
                availableBytes = avail,
                usedBytes = (total - avail).coerceAtLeast(0L)
            )
        }.getOrDefault(StorageVolumeStats())
    }
}
