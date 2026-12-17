package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.analyzer.FileAnalyzer
import com.example.data.db.AppDatabase
import com.example.data.db.ScanHistoryEntity
import com.example.data.model.FileClassification
import com.example.data.model.FormatCategory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name matches PW Storage Explorer`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("PW Storage Explorer", context.getString(R.string.app_name))
    }

    @Test
    fun `file analyzer identifies mp4 webm m3u8 and unknown headers accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val analyzer = FileAnalyzer(context)

        // MP4 ftyp header
        val mp4Bytes = byteArrayOf(0x00, 0x00, 0x00, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte())
        val mp4Sig = analyzer.detectMagicSignature(mp4Bytes)
        assertEquals(FormatCategory.MP4, mp4Sig?.formatCategory)

        // WebM EBML header
        val webmBytes = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) + "webm".toByteArray()
        val webmSig = analyzer.detectMagicSignature(webmBytes)
        assertEquals(FormatCategory.WEBM, webmSig?.formatCategory)

        // HLS #EXTM3U header
        val hlsBytes = "#EXTM3U\n#EXT-X-VERSION:3\n".toByteArray()
        val hlsSig = analyzer.detectMagicSignature(hlsBytes)
        assertEquals(FormatCategory.M3U8, hlsSig?.formatCategory)

        // Unknown binary header does not falsely classify as video even if named .mp4
        val tempUnknown = File(context.cacheDir, "test_unknown.mp4").apply {
            writeBytes(ByteArray(64) { (it * 7 + 3).toByte() })
        }
        val analysis = analyzer.analyzeUri(
            uri = Uri.fromFile(tempUnknown),
            fileName = tempUnknown.name,
            extension = "mp4",
            reportedMime = "video/mp4",
            sizeBytes = tempUnknown.length(),
            filePathIfLocal = tempUnknown.absolutePath
        )
        assertEquals(FileClassification.UNKNOWN_FILE, analysis.classification)
        tempUnknown.delete()

        // Unrecognized header returns null
        assertNull(analyzer.detectMagicSignature(byteArrayOf(0x01, 0x02, 0x03, 0x04)))
    }

    @Test
    fun `file analyzer detects explicit HLS EXT-X-KEY protection indicator`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val analyzer = FileAnalyzer(context)
        val protectedPlaylist = File(context.cacheDir, "protected.m3u8").apply {
            writeText("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"https://example.com/key\"\n#EXTINF:10.0,\nseg0.ts\n")
        }
        val analysis = analyzer.analyzeUri(
            uri = Uri.fromFile(protectedPlaylist),
            fileName = protectedPlaylist.name,
            extension = "m3u8",
            reportedMime = "application/vnd.apple.mpegurl",
            sizeBytes = protectedPlaylist.length(),
            filePathIfLocal = protectedPlaylist.absolutePath
        )
        assertEquals(FileClassification.POSSIBLY_PROTECTED_CONTENT, analysis.classification)
        assertTrue(analysis.protectionIndicators.isNotEmpty())
        protectedPlaylist.delete()
    }

    @Test
    fun `room scan history inserts reads and deletes scan records`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.scanHistoryDao()

        val id = dao.insertScan(
            ScanHistoryEntity(
                scanDateMillis = 1_700_000_000_000L,
                totalFilesFound = 4,
                totalAccessibleVideos = 3,
                totalPwRelatedFiles = 1,
                totalScannedBytes = 2048L,
                inaccessibleLocationsCount = 2,
                pwInstalled = false,
                pwVersionName = null,
                diagnosticResultsSummary = "Public: accessible"
            )
        )
        val listAfterInsert = dao.getAllScans().first()
        assertEquals(1, listAfterInsert.size)
        assertEquals(4, listAfterInsert.first().totalFilesFound)

        dao.deleteScanById(id)
        val listAfterDelete = dao.getAllScans().first()
        assertTrue(listAfterDelete.isEmpty())
        db.close()
    }

    @Test
    fun `bottom navigation switches across all five screens`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("PW Storage Explorer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_lazy_column")
            .performScrollToNode(hasTestTag("dashboard_scan_storage"))
        composeTestRule.onNodeWithTag("dashboard_scan_storage").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_investigation").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("PW Download Investigation").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_videos").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("videos_search_input").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_diagnostics").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("diag_tab_adb").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Windows USB Debugging Guide").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Appearance").assertIsDisplayed()
    }
}
