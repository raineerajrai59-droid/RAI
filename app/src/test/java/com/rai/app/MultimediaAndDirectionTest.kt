package com.rai.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.rai.app.data.ai.AnalysisCoordinator
import com.rai.app.data.ai.ExternalLlmProvider
import com.rai.app.data.media.AudioExtractor
import com.rai.app.data.media.AudioTranscriptionProvider
import com.rai.app.data.media.ExternalAudioTranscriptionProvider
import com.rai.app.data.media.InspectedMediaMetadata
import com.rai.app.data.media.MediaMetadataInspector
import com.rai.app.data.media.MultimediaExecutionResult
import com.rai.app.data.media.MultimediaPipelineCoordinator
import com.rai.app.data.media.PipelineStageId
import com.rai.app.data.media.StageExecutionStatus
import com.rai.app.data.media.TranscriptionOutcome
import com.rai.app.data.media.VideoFrameSampler
import com.rai.app.data.ocr.OcrTextExtractor
import com.rai.app.data.preferences.ExternalAiProviderType
import com.rai.app.data.preferences.UserPreferences
import com.rai.app.data.security.ApiKeyStore
import com.rai.app.data.share.SharedContentImporter
import com.rai.app.domain.engine.HeuristicContentAnalyzer
import com.rai.app.domain.engine.UrlAnalyzer
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.ClaimCategory
import com.rai.app.domain.model.InfluenceTechniqueType
import com.rai.app.domain.share.IncomingMediaKind
import com.rai.app.domain.share.MediaAttachmentType
import com.rai.app.domain.share.PendingSharePayload
import com.rai.app.domain.share.ShareContentParser
import com.rai.app.domain.share.SharedMediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class MultimediaAndDirectionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private val analyzer = HeuristicContentAnalyzer()
    private val urlAnalyzer = UrlAnalyzer()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun mediaTypeDetection_classifiesAllContentKindsAndSocialPlatforms() {
        assertEquals("YouTube", ShareContentParser.detectSocialPlatform("https://youtu.be/abc123"))
        assertEquals("Instagram", ShareContentParser.detectSocialPlatform("https://www.instagram.com/reel/xyz/"))
        assertEquals("X (Twitter)", ShareContentParser.detectSocialPlatform("https://x.com/user/status/1"))
        assertEquals("Telegram", ShareContentParser.detectSocialPlatform("https://t.me/channel/42"))

        assertEquals(MediaAttachmentType.VIDEO, ShareContentParser.classifyAttachmentType("video/mp4", "clip.mp4"))
        assertEquals(MediaAttachmentType.AUDIO, ShareContentParser.classifyAttachmentType("audio/mpeg", "voice.mp3"))
        assertEquals(MediaAttachmentType.AUDIO, ShareContentParser.classifyAttachmentType(null, "note.ogg"))
        assertEquals(MediaAttachmentType.DOCUMENT, ShareContentParser.classifyAttachmentType("application/pdf", "file.pdf"))

        val videoOnly = PendingSharePayload(
            mediaItems = listOf(SharedMediaItem(uriString = "file:///a.mp4", displayName = "a.mp4", attachmentType = MediaAttachmentType.VIDEO, hasAudioTrack = true))
        )
        val plan = videoOnly.buildRoutingPlan()
        assertEquals(IncomingMediaKind.VIDEO, plan.detectedKind)
        assertTrue(plan.requiresAudioExtraction)
        assertTrue(plan.requiresFrameSampling)
        assertTrue(plan.requiresTranscription)

        val mixed = PendingSharePayload(
            text = "Watch this clip",
            mediaItems = listOf(SharedMediaItem(uriString = "file:///a.mp3", displayName = "a.mp3", attachmentType = MediaAttachmentType.AUDIO))
        )
        assertEquals(IncomingMediaKind.MIXED, mixed.buildRoutingPlan().detectedKind)
    }

    @Test
    fun socialMediaUrlInspection_explainsMediaIsNotAccessibleWithoutScraping() {
        val urlRes = urlAnalyzer.analyze("https://www.instagram.com/reel/demo123/").getOrThrow()
        assertTrue(urlRes.isSocialMediaLink)
        assertEquals("Instagram", urlRes.platformName)
        assertTrue(urlRes.explanation.contains("RAI received the link, but the actual media was not accessible for direct analysis."))
        assertTrue(urlRes.recommendations.any { it.contains("Share the actual video or audio", ignoreCase = true) })
    }

    @Test
    fun directionOfInfluence_andExpandedTechniques_workWithoutFalseLabeling() {
        val purchaseText = "Limited stock! Buy now before this exclusive deal ends today—everyone in your college already bought it!"
        val purchaseRes = analyzer.analyze(purchaseText)
        val purchaseDir = purchaseRes.reportDetails?.directionOfInfluence
        assertNotNull(purchaseDir)
        assertFalse(purchaseDir!!.isUnclear)
        assertTrue(purchaseDir.primaryDirection.contains("purchase", ignoreCase = true))
        assertTrue(purchaseRes.detectedTechniques.any { it.technique == InfluenceTechniqueType.CALL_TO_ACTION_PRESSURE })
        assertTrue(purchaseRes.reportDetails?.persuasiveStructure != null)

        val politicalText = "Wake up people! Mainstream media lies every day—they want you to stay afraid while it's us vs them. 100% proven!"
        val politicalRes = analyzer.analyze(politicalText)
        assertTrue(politicalRes.detectedTechniques.any { it.technique == InfluenceTechniqueType.IDEOLOGICAL_PERSUASION })
        assertTrue(politicalRes.detectedTechniques.any { it.technique == InfluenceTechniqueType.US_VERSUS_THEM })
        assertTrue(politicalRes.detectedTechniques.any { it.technique == InfluenceTechniqueType.FALSE_CERTAINTY })
        assertTrue(politicalRes.reportDetails!!.emotionalSignals.isNotEmpty())
        assertTrue(politicalRes.reportDetails!!.claimsAndEvidence.any { it.category == ClaimCategory.UNVERIFIED_CLAIM })

        val neutralText = "Here is the lecture schedule for Friday morning. Please review chapter three."
        val neutralRes = analyzer.analyze(neutralText)
        assertTrue(neutralRes.reportDetails!!.directionOfInfluence.primaryDirection.contains("Neutral", ignoreCase = true))

        val unclearText = "Think about what happened yesterday evening."
        val unclearRes = analyzer.analyze(unclearText)
        assertTrue(unclearRes.reportDetails!!.directionOfInfluence.isUnclear)
    }

    @Test
    fun repeatedNarrativeDetector_flagsRepeatedSlogansInTranscripts() {
        val transcript = "Save your family now by acting fast. " +
            "We always say save your family now before it is too late. " +
            "Remember to save your family now and share this message with neighbors today."
        val res = analyzer.analyze(transcript)
        assertTrue(res.detectedTechniques.any { it.technique == InfluenceTechniqueType.REPEATED_NARRATIVE })
    }

    @Test
    fun corruptedOrEmptyMediaShared_reportsGracefulErrorWithoutCrashing() = runTest {
        val emptyAudio = tempFolder.newFile("empty.mp3").apply { writeBytes(ByteArray(0)) }
        val corruptVideo = tempFolder.newFile("corrupt.mp4").apply { writeText("not-a-real-mp4") }

        val importer = SharedContentImporter(context)

        val emptyIntent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/mpeg"
            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(emptyAudio))
        }
        val emptyPayload = importer.importFromIntent(emptyIntent)!!
        assertEquals(1, emptyPayload.audios.size)
        assertNotNull(emptyPayload.audios.first().loadError)
        assertFalse(emptyPayload.hasAnalyzableAudios)

        val corruptIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(corruptVideo))
        }
        val corruptPayload = importer.importFromIntent(corruptIntent)!!
        assertEquals(1, corruptPayload.videos.size)
        assertNotNull(corruptPayload.videos.first().loadError)
        assertFalse(corruptPayload.hasAnalyzableVideos)
    }

    @Test
    fun videoFrameSampler_computesBoundedIntervalTimestamps() {
        val sampler = VideoFrameSampler(context, OcrTextExtractor(context))
        assertEquals(listOf(0L), sampler.computeSampleTimestampsUs(800L))
        val samples = sampler.computeSampleTimestampsUs(60_000L)
        assertEquals(6, samples.size)
        assertTrue(samples.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun externalAudioTranscription_handlesConsentAndMockHttpResponses() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val audioFile = tempFolder.newFile("clip.mp3").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
            val fakeKeyStore = object : ApiKeyStore {
                override fun saveApiKey(apiKey: String) {}
                override fun getApiKey(): String = "sk-test"
                override fun clearApiKey() {}
                override fun hasApiKey(): Boolean = true
            }
            val prefs = UserPreferences(
                externalAiEnabled = true,
                externalAiConsentGiven = true,
                externalAiProvider = ExternalAiProviderType.OPENAI_COMPATIBLE,
                externalAiEndpoint = server.url("/v1/chat/completions").toString()
            )
            val provider = ExternalAudioTranscriptionProvider(
                context = context,
                preferencesProvider = { prefs },
                apiKeyStore = fakeKeyStore,
                okHttpClient = OkHttpClient()
            )

            // 1. Without explicit upload flag -> Unavailable (no data sent)
            val blocked = provider.transcribe(null, audioFile, "audio/mpeg", allowExternalUpload = false)
            assertTrue(blocked is TranscriptionOutcome.Unavailable)
            assertEquals(0, server.requestCount)

            // 2. HTTP 200 -> Success transcript
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"text":"Act immediately! Guaranteed 200% returns today!"}"""))
            val success = provider.transcribe(null, audioFile, "audio/mpeg", allowExternalUpload = true)
            assertTrue(success is TranscriptionOutcome.Success)
            assertTrue((success as TranscriptionOutcome.Success).transcript.contains("Guaranteed 200% returns"))

            // 3. HTTP 429 -> Failed safely
            server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":"rate limit"}"""))
            val rateLimited = provider.transcribe(null, audioFile, "audio/mpeg", allowExternalUpload = true)
            assertTrue(rateLimited is TranscriptionOutcome.Failed)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun multimediaPipeline_integratesTranscriptAndRespectsCancellation() = runBlocking {
        val audioFile = tempFolder.newFile("sample.m4a").apply { writeBytes(byteArrayOf(10, 20, 30)) }
        val fakeKeyStore = object : ApiKeyStore {
            override fun saveApiKey(apiKey: String) {}
            override fun getApiKey(): String? = null
            override fun clearApiKey() {}
            override fun hasApiKey(): Boolean = false
        }
        val prefs = UserPreferences()
        val coordinator = AnalysisCoordinator(
            heuristicAnalyzer = analyzer,
            externalLlmProvider = ExternalLlmProvider({ prefs }, fakeKeyStore),
            preferencesProvider = { prefs },
            apiKeyStore = fakeKeyStore
        )

        val slowCancellingTranscriber = object : AudioTranscriptionProvider {
            override suspend fun transcribe(
                audioUri: Uri?,
                audioFile: File?,
                mimeType: String,
                allowExternalUpload: Boolean
            ): TranscriptionOutcome {
                delay(2_000)
                return TranscriptionOutcome.Success("Never reached", "Test")
            }
        }

        val testMetadataInspector = object : MediaMetadataInspector(context) {
            override suspend fun inspect(
                uri: Uri,
                isVideo: Boolean,
                saveThumbnail: Boolean
            ): Result<InspectedMediaMetadata> {
                return Result.success(
                    InspectedMediaMetadata(
                        durationMs = 15_000L,
                        width = null,
                        height = null,
                        mimeType = "audio/mp4",
                        hasVideoTrack = false,
                        hasAudioTrack = true,
                        audioMimeType = "audio/mp4a-latm",
                        thumbnailUriString = null
                    )
                )
            }
        }

        val pipeline = MultimediaPipelineCoordinator(
            mediaMetadataInspector = testMetadataInspector,
            videoFrameSampler = VideoFrameSampler(context, OcrTextExtractor(context)),
            audioExtractor = AudioExtractor(context),
            audioTranscriber = slowCancellingTranscriber,
            ocrTextExtractor = OcrTextExtractor(context),
            urlAnalyzer = urlAnalyzer,
            analysisCoordinator = coordinator
        )

        // Verify stages and execution on text + manual transcript + link mixed payload
        val mixedText = "Check https://instagram.com/reel/abc"
        val mixedPayload = PendingSharePayload(
            text = mixedText,
            extractedUrls = ShareContentParser.extractUrls(mixedText),
            manualTranscriptOrContext = "Limited offer! Invest today and receive guaranteed 300% returns next month."
        )
        val stageSnapshots = mutableListOf<List<com.rai.app.data.media.PipelineStageItem>>()
        val outcome = pipeline.execute(
            payload = mixedPayload,
            allowExternalAiForContent = false,
            allowExternalAudioTranscription = false,
            onStagesUpdated = { stageSnapshots += it }
        )

        assertTrue(outcome is MultimediaExecutionResult.ContentReport)
        val report = (outcome as MultimediaExecutionResult.ContentReport).result
        assertEquals(AnalysisType.SHARED, report.analysisType)
        assertNotNull(report.reportDetails?.directionOfInfluence)
        assertTrue(report.reportDetails?.mediaSummary?.unavailableModalities?.any { it.contains("Instagram", ignoreCase = true) } == true)
        assertTrue(stageSnapshots.last().any { it.id == PipelineStageId.REPORT_GENERATION && it.status == StageExecutionStatus.COMPLETED })

        // Verify cancellation propagates cleanly without swallowing CancellationException
        val job = async {
            pipeline.execute(
                payload = PendingSharePayload(
                    mediaItems = listOf(
                        SharedMediaItem(
                            uriString = Uri.fromFile(audioFile).toString(),
                            displayName = "sample.m4a",
                            attachmentType = MediaAttachmentType.AUDIO
                        )
                    )
                ),
                allowExternalAiForContent = false,
                allowExternalAudioTranscription = false,
                onStagesUpdated = {}
            )
        }
        delay(20)
        job.cancel()
        var cancelled = false
        try {
            job.await()
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
    }
}
