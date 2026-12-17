package com.example.data.analyzer

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.webkit.MimeTypeMap
import com.example.data.model.FileAnalysisDetails
import com.example.data.model.FileClassification
import com.example.data.model.FormatCategory
import java.io.File
import java.util.Locale
import kotlin.math.log2

class FileAnalyzer(private val context: Context) {

    data class SignatureMatch(
        val name: String,
        val formatCategory: FormatCategory,
        val mimeGuess: String?,
        val isMediaContainer: Boolean
    )

    fun analyzeUri(
        uri: Uri,
        fileName: String,
        extension: String,
        reportedMime: String?,
        sizeBytes: Long,
        filePathIfLocal: String? = null
    ): FileAnalysisDetails {
        val headerBytes = readHeaderBytes(uri, filePathIfLocal, maxBytes = 4096)

        if (headerBytes == null || headerBytes.isEmpty()) {
            val mediaMeta = probeMediaMetadata(uri, filePathIfLocal)
            return if (mediaMeta.hasVideoTrack) {
                FileAnalysisDetails(
                    signatureHex = "Unavailable (stream/permission restricted)",
                    asciiHeaderPreview = "",
                    detectedSignatureName = "Media framework verified",
                    hasPlayableVideoTrack = true,
                    durationMs = mediaMeta.durationMs,
                    width = mediaMeta.width,
                    height = mediaMeta.height,
                    bitrateBps = mediaMeta.bitrateBps,
                    codecOrMimeFromMedia = mediaMeta.mime,
                    classification = FileClassification.RECOGNIZED_VIDEO,
                    classificationReason = "Direct byte header could not be read, but Android MediaMetadataRetriever/MediaExtractor verified a playable video track."
                )
            } else {
                FileAnalysisDetails(
                    signatureHex = "Unreadable",
                    asciiHeaderPreview = "",
                    detectedSignatureName = "No header access",
                    hasPlayableVideoTrack = false,
                    classification = FileClassification.NOT_ENOUGH_EVIDENCE,
                    classificationReason = "Unable to read initial file bytes or extract media tracks (empty file, restricted stream, or unsupported container)."
                )
            }
        }

        val sigPreviewCount = minOf(24, headerBytes.size)
        val signatureHex = headerBytes.take(sigPreviewCount).joinToString(" ") { "%02X".format(it) }
        val asciiPreview = headerBytes.take(32).map { b ->
            val c = b.toInt() and 0xFF
            if (c in 32..126) c.toChar() else '.'
        }.joinToString("")

        val entropy = calculateEntropy(headerBytes)
        val sigMatch = detectMagicSignature(headerBytes)
        val protectionIndicators = detectProtectionIndicators(headerBytes, extension)
        val mediaMeta = if (sigMatch?.isMediaContainer == true || isKnownMediaExtension(extension)) {
            probeMediaMetadata(uri, filePathIfLocal)
        } else {
            MediaProbeResult()
        }

        val hasDrmOrEncryptionMarker = protectionIndicators.isNotEmpty() || mediaMeta.hasDrmTrack

        val (classification, reason) = when {
            hasDrmOrEncryptionMarker -> {
                val reasons = buildList {
                    addAll(protectionIndicators)
                    if (mediaMeta.hasDrmTrack) add("MediaExtractor reported protected/DRM track")
                }
                FileClassification.POSSIBLY_PROTECTED_CONTENT to
                    "Detected explicit protection indicators: ${reasons.joinToString("; ")}. Extension alone was not used."
            }
            mediaMeta.hasVideoTrack -> {
                val sigInfo = sigMatch?.name ?: "Media framework container"
                FileClassification.RECOGNIZED_VIDEO to
                    "Verified by $sigInfo and playable video track metadata (${mediaMeta.width ?: "?"}x${mediaMeta.height ?: "?"})."
            }
            sigMatch != null && sigMatch.isMediaContainer -> {
                FileClassification.RECOGNIZED_MEDIA_CONTAINER to
                    "Header matches ${sigMatch.name}, though no decodable video track was confirmed by MediaExtractor."
            }
            headerBytes.size < 16 -> {
                FileClassification.NOT_ENOUGH_EVIDENCE to
                    "Only ${headerBytes.size} bytes available; insufficient data for reliable signature classification."
            }
            else -> {
                FileClassification.UNKNOWN_FILE to
                    buildString {
                        append("Header signature ($signatureHex) does not match known MP4/MKV/WEBM/TS/M3U8/MPD video signatures.")
                        if (entropy > 7.5 && sizeBytes > 1024) {
                            append(" High header entropy (${"%.2f".format(Locale.US, entropy)} bits/byte) observed, which can occur in compressed, obfuscated, or encrypted binary blobs, but is not proof of encryption.")
                        }
                    }
            }
        }

        return FileAnalysisDetails(
            signatureHex = signatureHex,
            asciiHeaderPreview = asciiPreview,
            detectedSignatureName = sigMatch?.name ?: "Unrecognized binary header",
            shannonEntropy = entropy,
            protectionIndicators = protectionIndicators,
            hasPlayableVideoTrack = mediaMeta.hasVideoTrack,
            durationMs = mediaMeta.durationMs,
            width = mediaMeta.width,
            height = mediaMeta.height,
            bitrateBps = mediaMeta.bitrateBps,
            codecOrMimeFromMedia = mediaMeta.mime ?: sigMatch?.mimeGuess ?: reportedMime,
            classification = classification,
            classificationReason = reason
        )
    }

    fun detectMagicSignature(bytes: ByteArray): SignatureMatch? {
        if (bytes.size >= 12 &&
            bytes[4] == 'f'.code.toByte() &&
            bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() &&
            bytes[7] == 'p'.code.toByte()
        ) {
            val brand = String(bytes, 8, 4, Charsets.US_ASCII)
            val category = if (brand.equals("M4V ", ignoreCase = true)) FormatCategory.M4V else FormatCategory.MP4
            return SignatureMatch(
                name = "ISO Base Media / MP4 (ftyp$brand)",
                formatCategory = category,
                mimeGuess = "video/mp4",
                isMediaContainer = true
            )
        }

        // EBML (Matroska / WebM): 1A 45 DF A3
        if (bytes.size >= 4 &&
            bytes[0] == 0x1A.toByte() &&
            bytes[1] == 0x45.toByte() &&
            bytes[2] == 0xDF.toByte() &&
            bytes[3] == 0xA3.toByte()
        ) {
            val headerSlice = String(bytes, 0, minOf(bytes.size, 128), Charsets.ISO_8859_1).lowercase(Locale.US)
            return if (headerSlice.contains("webm")) {
                SignatureMatch("WebM (EBML)", FormatCategory.WEBM, "video/webm", true)
            } else {
                SignatureMatch("Matroska / MKV (EBML)", FormatCategory.MKV, "video/x-matroska", true)
            }
        }

        // MPEG-TS sync byte 0x47 at 0 and 188
        if (bytes.size >= 189 && bytes[0] == 0x47.toByte() && bytes[188] == 0x47.toByte()) {
            return SignatureMatch("MPEG Transport Stream (0x47 sync)", FormatCategory.TS, "video/mp2t", true)
        }

        // AVI RIFF....AVI
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'A'.code.toByte() && bytes[9] == 'V'.code.toByte() && bytes[10] == 'I'.code.toByte()
        ) {
            return SignatureMatch("AVI Container (RIFF/AVI)", FormatCategory.OTHER_MEDIA, "video/x-msvideo", true)
        }

        // FLV
        if (bytes.size >= 4 &&
            bytes[0] == 'F'.code.toByte() && bytes[1] == 'L'.code.toByte() &&
            bytes[2] == 'V'.code.toByte() && bytes[3] == 0x01.toByte()
        ) {
            return SignatureMatch("Flash Video (FLV)", FormatCategory.OTHER_MEDIA, "video/x-flv", true)
        }

        // Text-based manifests
        val textHead = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8).trimStart()
        if (textHead.startsWith("#EXTM3U")) {
            return SignatureMatch("HLS Playlist (#EXTM3U)", FormatCategory.M3U8, "application/vnd.apple.mpegurl", true)
        }
        if (textHead.contains("<MPD", ignoreCase = true) && textHead.contains("dash", ignoreCase = true)) {
            return SignatureMatch("MPEG-DASH Manifest (<MPD>)", FormatCategory.DASH, "application/dash+xml", true)
        }
        if (textHead.startsWith("<MPD", ignoreCase = true) ||
            (textHead.startsWith("<?xml", ignoreCase = true) && textHead.contains("<MPD", ignoreCase = true))
        ) {
            return SignatureMatch("MPEG-DASH XML Manifest", FormatCategory.DASH, "application/dash+xml", true)
        }

        // Non-media recognizable containers for transparency
        if (bytes.size >= 15 && String(bytes, 0, 15, Charsets.US_ASCII) == "SQLite format 3") {
            return SignatureMatch("SQLite 3 Database", FormatCategory.UNKNOWN_BINARY, "application/x-sqlite3", false)
        }
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()
        ) {
            return SignatureMatch("ZIP / Archive (PK)", FormatCategory.UNKNOWN_BINARY, "application/zip", false)
        }

        return null
    }

    private fun detectProtectionIndicators(bytes: ByteArray, extension: String): List<String> {
        val indicators = mutableListOf<String>()
        val ascii = String(bytes, Charsets.ISO_8859_1)

        // ISO BMFF / MP4 DRM boxes in initial header chunk
        if (ascii.contains("pssh")) indicators.add("MP4 'pssh' (Protection System Specific Header) box")
        if (ascii.contains("encv") || ascii.contains("enca")) indicators.add("Encrypted sample entry ('encv'/'enca')")
        if (ascii.contains("sinf") && ascii.contains("schm")) indicators.add("Protection scheme info ('sinf'/'schm')")

        // HLS / DASH protection declarations
        if (extension.equals("m3u8", ignoreCase = true) || ascii.contains("#EXTM3U")) {
            if (ascii.contains("#EXT-X-KEY", ignoreCase = true)) {
                indicators.add("HLS #EXT-X-KEY encryption directive")
            }
            if (ascii.contains("SAMPLE-AES", ignoreCase = true) || ascii.contains("AES-128", ignoreCase = true)) {
                indicators.add("HLS key method specification")
            }
        }
        if (extension.equals("mpd", ignoreCase = true) || ascii.contains("<MPD", ignoreCase = true)) {
            if (ascii.contains("ContentProtection", ignoreCase = true)) {
                indicators.add("DASH <ContentProtection> descriptor")
            }
        }

        return indicators.distinct()
    }

    fun calculateEntropy(bytes: ByteArray): Double {
        if (bytes.isEmpty()) return 0.0
        val counts = IntArray(256)
        for (b in bytes) {
            counts[b.toInt() and 0xFF]++
        }
        var entropy = 0.0
        val total = bytes.size.toDouble()
        for (count in counts) {
            if (count > 0) {
                val p = count / total
                entropy -= p * log2(p)
            }
        }
        return entropy
    }

    private fun readHeaderBytes(uri: Uri, filePathIfLocal: String?, maxBytes: Int): ByteArray? {
        if (!filePathIfLocal.isNullOrBlank()) {
            val file = File(filePathIfLocal)
            if (file.exists() && file.canRead() && file.isFile) {
                runCatching {
                    file.inputStream().use { input ->
                        val buffer = ByteArray(maxBytes)
                        val read = input.read(buffer)
                        if (read > 0) return buffer.copyOf(read)
                    }
                }
            }
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(maxBytes)
                val read = input.read(buffer)
                if (read > 0) buffer.copyOf(read) else null
            }
        }.getOrNull()
    }

    private data class MediaProbeResult(
        val hasVideoTrack: Boolean = false,
        val hasDrmTrack: Boolean = false,
        val durationMs: Long? = null,
        val width: Int? = null,
        val height: Int? = null,
        val bitrateBps: Long? = null,
        val mime: String? = null
    )

    private fun probeMediaMetadata(uri: Uri, filePathIfLocal: String?): MediaProbeResult {
        var hasVideoTrack = false
        var hasDrmTrack = false
        var durationMs: Long? = null
        var width: Int? = null
        var height: Int? = null
        var bitrateBps: Long? = null
        var mime: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            if (!filePathIfLocal.isNullOrBlank() && File(filePathIfLocal).canRead()) {
                retriever.setDataSource(filePathIfLocal)
            } else {
                retriever.setDataSource(context, uri)
            }
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            hasVideoTrack = hasVideo.equals("yes", ignoreCase = true)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
            mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
        } catch (_: Exception) {
            // Retriever may fail on manifests or unplayable binary files
        } finally {
            runCatching { retriever.release() }
        }

        val extractor = MediaExtractor()
        try {
            if (!filePathIfLocal.isNullOrBlank() && File(filePathIfLocal).canRead()) {
                extractor.setDataSource(filePathIfLocal)
            } else {
                extractor.setDataSource(context, uri, null)
            }
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (trackMime.startsWith("video/")) {
                    hasVideoTrack = true
                    if (mime == null) mime = trackMime
                }
                if (format.containsKey("crypto-mode") ||
                    format.containsKey("crypto-key") ||
                    trackMime.contains("drm", ignoreCase = true)
                ) {
                    hasDrmTrack = true
                }
            }
            if (extractor.psshInfo?.isNotEmpty() == true) {
                hasDrmTrack = true
            }
        } catch (_: Exception) {
            // Not a standard demuxable media file
        } finally {
            runCatching { extractor.release() }
        }

        return MediaProbeResult(
            hasVideoTrack = hasVideoTrack,
            hasDrmTrack = hasDrmTrack,
            durationMs = durationMs,
            width = width,
            height = height,
            bitrateBps = bitrateBps,
            mime = mime
        )
    }

    private fun isKnownMediaExtension(extension: String): Boolean {
        return extension.lowercase(Locale.US) in setOf(
            "mp4", "mkv", "m4v", "webm", "ts", "m3u8", "mpd", "3gp", "mov", "avi", "flv"
        )
    }

    companion object {
        fun inferMimeType(extension: String, fallback: String?): String {
            if (!fallback.isNullOrBlank() && fallback != "application/octet-stream") return fallback
            val ext = extension.lowercase(Locale.US)
            return when (ext) {
                "mp4" -> "video/mp4"
                "m4v" -> "video/x-m4v"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "ts" -> "video/mp2t"
                "m3u8" -> "application/vnd.apple.mpegurl"
                "mpd" -> "application/dash+xml"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
            }
        }

        fun formatCategoryFromExtension(extension: String): FormatCategory {
            return when (extension.lowercase(Locale.US)) {
                "mp4" -> FormatCategory.MP4
                "mkv" -> FormatCategory.MKV
                "m4v" -> FormatCategory.M4V
                "webm" -> FormatCategory.WEBM
                "ts" -> FormatCategory.TS
                "m3u8" -> FormatCategory.M3U8
                "mpd" -> FormatCategory.DASH
                "3gp", "mov", "avi", "flv" -> FormatCategory.OTHER_MEDIA
                else -> FormatCategory.UNKNOWN_BINARY
            }
        }
    }
}
