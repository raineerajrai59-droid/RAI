package com.rai.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import com.rai.app.data.share.SharedContentImporter
import com.rai.app.di.RaiAppContainer
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.SignalLevel
import com.rai.app.domain.share.ShareContentParser
import com.rai.app.ui.viewmodel.SharePreviewViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ShareContentIntegrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var importer: SharedContentImporter

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        importer = SharedContentImporter(context)
    }

    @Test
    fun shareParser_extractsMultipleUrlsAndStripsHtml() {
        val text = "Check this deal https://bit.ly/3xTest and also www.example-verify.com/login!"
        val urls = ShareContentParser.extractUrls(text)
        assertEquals(listOf("https://bit.ly/3xTest", "www.example-verify.com/login"), urls)

        val cleaned = ShareContentParser.stripBasicHtml("<p>Urgent <b>notice</b>!<br/>Click here</p>")
        assertTrue(cleaned.contains("Urgent notice"))
        assertFalse(cleaned.contains("<p>"))
    }

    @Test
    fun importPlainText_andUrlWithSubject_succeeds() = runTest {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Breaking Alert")
            putExtra(Intent.EXTRA_TEXT, "Act immediately! See https://example.com/claim-reward")
        }

        val payload = importer.importFromIntent(intent)!!
        assertFalse(payload.isEmptyOrUnsupported)
        assertTrue(payload.text.contains("Breaking Alert"))
        assertTrue(payload.text.contains("Act immediately!"))
        assertEquals(listOf("https://example.com/claim-reward"), payload.extractedUrls)
        assertTrue(payload.hasAnalyzableContent)
    }

    @Test
    fun importSingleAndMultipleImages_copiesStreamsToPrivateCache() = runTest {
        val img1 = tempFolder.newFile("photo1.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val img2 = tempFolder.newFile("photo2.jpg").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }
        val uri1 = Uri.fromFile(img1)
        val uri2 = Uri.fromFile(img2)

        val multiIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(uri1, uri2))
            putExtra(Intent.EXTRA_TEXT, "Shared caption with 2 screenshots")
        }

        val payload = importer.importFromIntent(multiIntent)!!
        assertEquals(2, payload.images.size)
        assertTrue(payload.images.all { it.loadError == null })
        assertTrue(payload.text.contains("Shared caption"))
        assertTrue(payload.hasAnalyzableImages)

        // Verify copied to app private cache, not using original file path directly
        payload.images.forEach { item ->
            val cached = File(Uri.parse(item.uriString).path!!)
            assertTrue(cached.exists())
            assertTrue(cached.absolutePath.contains("shared_imports"))
        }
    }

    @Test
    fun importInaccessibleUri_recordsErrorWithoutCrashing() = runTest {
        val missingUri = Uri.parse("content://com.whatsapp.provider.media/item/999999")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, missingUri)
        }

        val payload = importer.importFromIntent(intent)!!
        assertEquals(1, payload.images.size)
        assertNotNull(payload.images.first().loadError)
        assertFalse(payload.hasAnalyzableImages)
        assertFalse(payload.hasAnalyzableContent)
    }

    @Test
    fun importEmptyAndUnsupportedIntents_handledGracefully() = runTest {
        val emptyIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
        }
        val emptyPayload = importer.importFromIntent(emptyIntent)!!
        assertTrue(emptyPayload.isEmptyOrUnsupported)
        assertFalse(emptyPayload.hasAnalyzableContent)
        assertNotNull(emptyPayload.warningMessage)

        val pdfUri = Uri.fromFile(tempFolder.newFile("doc.pdf").apply { writeText("pdf") })
        val docIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, pdfUri)
        }
        val docPayload = importer.importFromIntent(docIntent)!!
        assertTrue(docPayload.mediaItems.isEmpty())
        assertTrue(docPayload.warningMessage?.contains("not supported", ignoreCase = true) == true)

        val binUri = Uri.fromFile(tempFolder.newFile("app.bin").apply { writeText("bin") })
        val unsupportedIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, binUri)
        }
        val unsupportedPayload = importer.importFromIntent(unsupportedIntent)!!
        assertTrue(unsupportedPayload.mediaItems.isEmpty())
        assertTrue(unsupportedPayload.warningMessage?.contains("unsupported", ignoreCase = true) == true)
    }

    @Test
    fun sharePreviewViewModel_supportsEditRemoveClearAndAnalysis() = runBlocking {
        val container = RaiAppContainer(context)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "Your bank account will be suspended in 10 minutes! Visit http://192.168.1.50/verify"
            )
        }
        val payload = container.sharedContentImporter.importFromIntent(intent)!!
        container.setPendingShare(payload)

        val vm = SharePreviewViewModel(container)

        // Edit & remove URL
        vm.removeUrl("http://192.168.1.50/verify")
        assertTrue(container.pendingSharePayload.value?.extractedUrls?.isEmpty() == true)

        // Edit text
        vm.updateSharedText("Act immediately! Your bank account will be suspended in 10 minutes.")
        assertTrue(container.pendingSharePayload.value?.text?.contains("Act immediately!") == true)

        // Analyze through existing coordinator
        var openedText = false
        var openedLink = false
        vm.analyzeContent(
            onOpenTextResult = { openedText = true },
            onOpenLinkResult = { openedLink = true }
        )

        awaitMainCondition { openedText }

        assertTrue(openedText)
        assertFalse(openedLink)
        val result = container.sessionAnalysisResult.value
        assertNotNull(result)
        assertEquals(AnalysisType.SHARED, result?.analysisType)
        assertEquals(SignalLevel.HIGH, result?.overallSignalLevel)

        // Clear All resets analyzable content
        vm.clearAll()
        assertFalse(container.pendingSharePayload.value?.hasAnalyzableContent == true)

        // Cancel / Dismiss clears pending share
        vm.dismissShare()
        assertNull(container.pendingSharePayload.value)
    }

    @Test
    fun sharePreviewViewModel_standaloneUrlRoutesToLinkInspector() = runBlocking {
        val container = RaiAppContainer(context)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "http://192.168.1.40/verify-account")
        }
        container.setPendingShare(container.sharedContentImporter.importFromIntent(intent)!!)
        val vm = SharePreviewViewModel(container)

        var openedLink = false
        vm.analyzeContent(
            onOpenTextResult = {},
            onOpenLinkResult = { openedLink = true }
        )
        awaitMainCondition { openedLink }

        assertTrue(openedLink)
        assertNotNull(container.sessionUrlResult.value)
        assertEquals(SignalLevel.HIGH, container.sessionUrlResult.value?.overallSignalLevel)
    }

    @Test
    fun coldStartAndWarmStart_activityLifecycleHandlesAndPreventsDuplicateReimport() {
        val coldIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Urgent: Act immediately!")
        }
        val duplicateRotateIntent = Intent(coldIntent)

        val controller = Robolectric.buildActivity(MainActivity::class.java, coldIntent)
        val activity = controller.create().start().resume().get()
        val appContainer = (activity.application as RaiApplication).container
        awaitMainCondition { appContainer.pendingSharePayload.value != null }

        val firstShareId = appContainer.pendingSharePayload.value?.shareId
        assertNotNull(firstShareId)
        assertEquals("Urgent: Act immediately!", appContainer.pendingSharePayload.value?.text)

        // Simulate user clearing/dismissing share and then rotating (recreate with non-null Bundle)
        appContainer.setPendingShare(null)
        controller.saveInstanceState(Bundle()).pause().stop().destroy()

        val recreated = Robolectric.buildActivity(MainActivity::class.java, duplicateRotateIntent)
        recreated.create(Bundle().apply { putString("restored", "1") }).start().resume()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNull(appContainer.pendingSharePayload.value)

        // Warm start via onNewIntent
        val warmIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://bit.ly/warmShareTest")
        }
        recreated.newIntent(warmIntent)
        awaitMainCondition { appContainer.pendingSharePayload.value?.text == "https://bit.ly/warmShareTest" }

        assertNotNull(appContainer.pendingSharePayload.value)
        assertEquals("https://bit.ly/warmShareTest", appContainer.pendingSharePayload.value?.text)
        assertEquals(listOf("https://bit.ly/warmShareTest"), appContainer.pendingSharePayload.value?.extractedUrls)
    }

    private fun awaitMainCondition(timeoutMs: Long = 3_000, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }
}
