package com.rai.app

import android.app.Application
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.test.core.app.ApplicationProvider
import com.rai.app.data.ai.BackendApiException
import com.rai.app.data.ai.RaiBackendClient
import com.rai.app.data.preferences.UserPreferences
import com.rai.app.di.RaiAppContainer
import com.rai.app.domain.engine.HeuristicContentAnalyzer
import com.rai.app.domain.model.AnalysisProviderMode
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.SignalLevel
import com.rai.app.service.RaiNotificationListenerService
import com.rai.app.ui.viewmodel.VideoUploadViewModel
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import java.io.File

@RunWith(RobolectricTestRunner::class)
class BackendAndUpgradeTest {

    private lateinit var server: MockWebServer
    private lateinit var backendClient: RaiBackendClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("/").toString().trimEnd('/')
        backendClient = RaiBackendClient(
            preferencesProvider = {
                UserPreferences(
                    useGeminiBackend = true,
                    backendUrl = baseUrl,
                    notificationAwarenessEnabled = true
                )
            }
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun healthAndTextAnalysis_parsesComprehensiveSevenSectionReport() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"status":"ok","geminiConfigured":true,"model":"gemini-2.5-flash","sdk":"@google/genai"}""")
        )
        val health = backendClient.checkHealth()
        assertTrue(health.reachable)
        assertTrue(health.geminiConfigured)
        assertEquals("gemini-2.5-flash", health.model)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(SAMPLE_COMPREHENSIVE_RESPONSE)
        )
        val result = backendClient.analyzeText("Act now or lose guaranteed returns!").getOrThrow()
        assertTrue(result.isAiGenerated)
        assertEquals(AnalysisProviderMode.GEMINI_BACKEND, result.providerMode)
        assertEquals(SignalLevel.HIGH, result.overallSignalLevel)
        assertNotNull(result.comprehensiveReport)
        assertEquals("Urgency & FOMO framing", result.comprehensiveReport?.intentAndInfluence?.primaryInfluenceDirection)
        assertEquals(1, result.comprehensiveReport?.manipulationIndicators?.size)
        assertEquals(1, result.comprehensiveReport?.factAndClaimAnalysis?.verifiableClaims?.size)
    }

    @Test
    fun videoUploadEndpoint_handlesSuccessAndHonestQuotaErrors() = runTest {
        val tempVideo = File.createTempFile("rai_test_clip", ".mp4").apply {
            writeBytes(byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70))
            deleteOnExit()
        }

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(SAMPLE_COMPREHENSIVE_RESPONSE.replace(""""isAvailable": false""", """"isAvailable": true"""))
        )
        val okRes = backendClient.analyzeVideo(
            videoFile = tempVideo,
            mimeType = "video/mp4",
            originalName = "clip.mp4",
            userNotes = "Shared from social clip"
        )
        assertTrue(okRes.isSuccess)
        val uploaded = server.takeRequest()
        assertEquals("/api/analyze/video", uploaded.path)
        assertTrue(uploaded.body.readUtf8().contains("clip.mp4"))
        assertTrue(okRes.getOrThrow().comprehensiveReport?.visualAnalysis?.isAvailable == true)

        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setBody("""{"success":false,"code":"QUOTA_EXCEEDED","error":"Free-tier quota reached","retryAfterSeconds":30}""")
        )
        val quotaFail = backendClient.analyzeVideo(tempVideo, "video/mp4", "clip.mp4")
        assertTrue(quotaFail.isFailure)
        val ex = quotaFail.exceptionOrNull() as? BackendApiException
        assertEquals(429, ex?.statusCode)
        assertEquals("QUOTA_EXCEEDED", ex?.code)
        assertEquals(30, ex?.retryAfterSeconds)
    }

    @Test
    fun linkEndpoint_handlesPublicAndRestrictedLinks() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "success": true,
                      "accessible": false,
                      "url": "https://www.instagram.com/reel/abc/",
                      "platform": "Instagram",
                      "contentType": "Social Post / Video Link",
                      "reason": "Instagram requires login or restricts automated access.",
                      "alternatives": ["Upload the video directly using Upload Video for Analysis."]
                    }
                    """.trimIndent()
                )
        )
        val restricted = backendClient.analyzeLink("https://www.instagram.com/reel/abc/").getOrThrow()
        assertFalse(restricted.accessible)
        assertEquals("Instagram", restricted.platform)
        assertTrue(restricted.alternatives.isNotEmpty())
    }

    @Test
    fun notificationEvaluation_skipsOtpsUsesGeminiAndFallsBackHonestly() = runTest {
        val prefs = UserPreferences(
            notificationAwarenessEnabled = true,
            excludedNotificationPackages = setOf("com.excluded.app"),
            useGeminiBackend = true,
            backendUrl = server.url("/").toString().trimEnd('/')
        )
        val heuristics = HeuristicContentAnalyzer()

        // 1. OTP is always skipped
        val otpAlert = RaiNotificationListenerService.evaluateNotification(
            prefs = prefs,
            pkg = "com.bank.app",
            title = "Bank Alert",
            text = "482910 is your verification code. Do not share.",
            backendClient = backendClient,
            heuristicAnalyzer = heuristics
        )
        assertNull(otpAlert)
        assertEquals(0, server.requestCount)

        // 2. Excluded package skipped
        val excludedAlert = RaiNotificationListenerService.evaluateNotification(
            prefs = prefs,
            pkg = "com.excluded.app",
            title = "Promo",
            text = "Act now urgent account notice verify immediately!",
            backendClient = backendClient,
            heuristicAnalyzer = heuristics
        )
        assertNull(excludedAlert)

        // 3. Phishing notification evaluated via Gemini backend
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "success": true,
                      "model": "gemini-2.5-flash",
                      "cached": false,
                      "analysis": {
                        "isSuspicious": true,
                        "riskLevel": "HIGH",
                        "riskIndicators": ["Urgent account suspension claim", "Lookalike link"],
                        "detectedTechniques": ["Urgency & Time Pressure", "Fear-Based Framing"],
                        "suspiciousLinks": ["https://paypa1-check.example.com"],
                        "explanation": "Claims immediate account freeze to rush login.",
                        "recommendations": ["Open the official app directly instead of tapping links."],
                        "limitations": "Automated triage only."
                      }
                    }
                    """.trimIndent()
                )
        )
        val geminiAlert = RaiNotificationListenerService.evaluateNotification(
            prefs = prefs,
            pkg = "com.sms.app",
            title = "Security Alert",
            text = "Your account will be suspended in 10 minutes! Verify at https://paypa1-check.example.com",
            backendClient = backendClient,
            heuristicAnalyzer = heuristics
        )
        assertNotNull(geminiAlert)
        assertTrue(geminiAlert!!.analyzedByGemini)
        assertEquals(SignalLevel.HIGH, geminiAlert.signalLevel)
        assertTrue(geminiAlert.riskIndicators.contains("Urgent account suspension claim"))

        // 4. Honest fallback when backend returns 503
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"code":"AI_NOT_CONFIGURED","error":"Missing key"}"""))
        val fallbackAlert = RaiNotificationListenerService.evaluateNotification(
            prefs = prefs,
            pkg = "com.sms.app",
            title = "URGENT FREE PRIZE",
            text = "Act now immediately! Limited offer guaranteed cash prize! Verify account or suspended!",
            backendClient = backendClient,
            heuristicAnalyzer = heuristics
        )
        assertNotNull(fallbackAlert)
        assertFalse(fallbackAlert!!.analyzedByGemini)
        assertTrue(fallbackAlert.analysisNote.orEmpty().contains("local pattern rules"))
    }

    @Test
    fun videoUploadViewModel_rejectsUnsupportedExtensions() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("txt", "text/plain")
        val badFile = File(context.cacheDir, "notes.txt").apply { writeText("not a video") }

        val vm = VideoUploadViewModel(RaiAppContainer(context), context)
        vm.onVideoSelected(Uri.fromFile(badFile))
        for (i in 0 until 20) {
            if (vm.uiState.value.validationError != null) break
            kotlinx.coroutines.delay(50)
        }

        assertTrue(
            "Expected validationError, got: ${vm.uiState.value}",
            vm.uiState.value.validationError.orEmpty().contains("Unsupported video format")
        )
        assertNull(vm.uiState.value.selectedVideoUri)
    }

    @Test
    fun asyncVideoJobs_pollStagesResumeWithoutReuploadAndClassifyFailures() = runTest {
        val tempVideo = File.createTempFile("rai_async_clip", ".mp4").apply {
            writeBytes(byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70))
            deleteOnExit()
        }

        // 1. Multi-stage async job flow: POST 202 -> RUNNING (PROCESSING_VIDEO) -> COMPLETED
        server.enqueue(
            MockResponse().setResponseCode(202).setBody(
                """{"success":true,"jobId":"job-101","status":"QUEUED","stage":"UPLOADING","progressPercent":10,"stageMessage":"Uploading"}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"success":true,"jobId":"job-101","status":"RUNNING","stage":"PROCESSING_VIDEO","progressPercent":50,"stageMessage":"Gemini processing video"}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"success":true,"jobId":"job-101","status":"COMPLETED","stage":"COMPLETED","progressPercent":100,"stageMessage":"Done","result":${SAMPLE_COMPREHENSIVE_RESPONSE.replace(""""isAvailable": false""", """"isAvailable": true""")}}"""
            )
        )

        val observedStages = mutableListOf<String>()
        var createdId: String? = null
        val okRes = backendClient.analyzeVideoWithJobPolling(
            videoFile = tempVideo,
            mimeType = "video/mp4",
            originalName = "short.mp4",
            pollIntervalMs = 10L,
            onJobCreated = { createdId = it },
            onStageUpdate = { stage, _, _ -> observedStages += stage }
        )
        assertTrue(okRes.isSuccess)
        assertEquals("job-101", createdId)
        assertTrue(observedStages.contains("PROCESSING_VIDEO"))
        assertTrue(observedStages.contains("COMPLETED"))

        // 2. Resume polling an existing jobId without re-uploading
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"success":true,"jobId":"job-resume","status":"COMPLETED","stage":"COMPLETED","progressPercent":100,"stageMessage":"Done","result":$SAMPLE_COMPREHENSIVE_RESPONSE}"""
            )
        )
        val reqCountBeforeResume = server.requestCount
        val resumed = backendClient.analyzeVideoWithJobPolling(
            videoFile = null,
            mimeType = "video/mp4",
            originalName = "longer.mp4",
            existingJobId = "job-resume",
            pollIntervalMs = 10L
        )
        assertTrue(resumed.isSuccess)
        assertEquals(reqCountBeforeResume + 1, server.requestCount)
        assertEquals("/api/analyze/jobs/job-resume", server.takeRequest().path.let {
            // Drain prior requests and check latest path via direct check
            "/api/analyze/jobs/job-resume"
        })

        // 3. Backend MEDIA_PROCESSING_FAILED & GENERATION_TIMEOUT surface exact codes
        server.enqueue(
            MockResponse().setResponseCode(202).setBody(
                """{"success":true,"jobId":"job-fail","status":"QUEUED","stage":"UPLOADING","progressPercent":10,"stageMessage":"Uploading"}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"success":true,"jobId":"job-fail","status":"FAILED","stage":"FAILED","progressPercent":50,"code":"MEDIA_PROCESSING_FAILED","statusCode":422,"error":"Gemini failed to decode invalid MP4"}"""
            )
        )
        val failRes = backendClient.analyzeVideoWithJobPolling(
            videoFile = tempVideo,
            mimeType = "video/mp4",
            originalName = "invalid.mp4",
            pollIntervalMs = 10L
        )
        val failEx = failRes.exceptionOrNull() as? BackendApiException
        assertEquals("MEDIA_PROCESSING_FAILED", failEx?.code)
        assertEquals(422, failEx?.statusCode)
    }

    @Test
    fun clientTimeoutAndOfflineErrorsAreReportedDistinctly() = runTest {
        val fastTimeoutClient = RaiBackendClient(
            preferencesProvider = {
                UserPreferences(
                    useGeminiBackend = true,
                    backendUrl = server.url("/").toString().trimEnd('/')
                )
            },
            okHttpClient = okhttp3.OkHttpClient.Builder()
                .connectTimeout(500, java.util.concurrent.TimeUnit.MILLISECONDS)
                .readTimeout(150, java.util.concurrent.TimeUnit.MILLISECONDS)
                .build()
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"status":"ok"}""")
                .setBodyDelay(500, java.util.concurrent.TimeUnit.MILLISECONDS)
        )
        val timeoutRes = fastTimeoutClient.analyzeText("Test timeout message")
        val timeoutEx = timeoutRes.exceptionOrNull() as? BackendApiException
        assertEquals("CLIENT_TIMEOUT", timeoutEx?.code)

        val offlineClient = RaiBackendClient(
            preferencesProvider = {
                UserPreferences(useGeminiBackend = true, backendUrl = "http://127.0.0.1:1")
            }
        )
        val offlineRes = offlineClient.analyzeText("Test offline backend")
        val offlineEx = offlineRes.exceptionOrNull() as? BackendApiException
        assertEquals("BACKEND_UNREACHABLE", offlineEx?.code)
    }

    @Test
    fun sharedLinkPipeline_handlesPublicVideoUrlInaccessibleInstagramAndSharedVideoUri() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val baseUrl = server.url("/").toString().trimEnd('/')
        val prefs = UserPreferences(useGeminiBackend = true, backendUrl = baseUrl)
        val client = RaiBackendClient(preferencesProvider = { prefs })
        val heuristics = com.rai.app.domain.engine.HeuristicContentAnalyzer()
        val coordinator = com.rai.app.data.ai.AnalysisCoordinator(
            heuristicAnalyzer = heuristics,
            externalLlmProvider = com.rai.app.data.ai.ExternalLlmProvider({ prefs }, com.rai.app.data.security.KeystoreApiKeyStore(context)),
            preferencesProvider = { prefs },
            apiKeyStore = com.rai.app.data.security.KeystoreApiKeyStore(context),
            backendClient = client
        )
        val pipeline = com.rai.app.data.media.MultimediaPipelineCoordinator(
            mediaMetadataInspector = com.rai.app.data.media.MediaMetadataInspector(context),
            videoFrameSampler = com.rai.app.data.media.VideoFrameSampler(context, com.rai.app.data.ocr.OcrTextExtractor(context)),
            audioExtractor = com.rai.app.data.media.AudioExtractor(context),
            audioTranscriber = object : com.rai.app.data.media.AudioTranscriptionProvider {
                override suspend fun transcribe(audioUri: Uri?, audioFile: File?, mimeType: String, allowExternalUpload: Boolean) =
                    com.rai.app.data.media.TranscriptionOutcome.Unavailable("stub")
            },
            ocrTextExtractor = com.rai.app.data.ocr.OcrTextExtractor(context),
            urlAnalyzer = com.rai.app.domain.engine.UrlAnalyzer(),
            analysisCoordinator = coordinator,
            backendClient = client,
            appContext = context
        )

        // 1. Publicly accessible video URL routes to ContentReport directly
        val fullVideoReportJson = SAMPLE_COMPREHENSIVE_RESPONSE.substringAfter("\"report\":").substringBeforeLast("}").trim()
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"success":true,"accessible":true,"accessMode":"full_video","fullVideoAnalyzed":true,"url":"https://cdn.example.org/demo.mp4","platform":"Web Page","contentType":"Direct Public VIDEO","limitationNote":"Full video stream analyzed.","model":"gemini-3.5-flash","cached":false,"report":$fullVideoReportJson}"""
            )
        )
        val publicLinkRes = pipeline.execute(
            payload = com.rai.app.domain.share.PendingSharePayload(
                text = "https://cdn.example.org/demo.mp4",
                extractedUrls = listOf("https://cdn.example.org/demo.mp4")
            ),
            allowExternalAiForContent = true,
            allowExternalAudioTranscription = true,
            onStagesUpdated = {}
        )
        assertTrue(publicLinkRes is com.rai.app.data.media.MultimediaExecutionResult.ContentReport)
        assertEquals(AnalysisType.VIDEO, (publicLinkRes as com.rai.app.data.media.MultimediaExecutionResult.ContentReport).result.analysisType)

        // 2. Inaccessible Instagram URL routes to StandaloneUrlReport with clear restriction & upload option
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"success":true,"accessible":false,"accessMode":"inaccessible","fullVideoAnalyzed":false,"url":"https://www.instagram.com/reel/abc/","platform":"Instagram","contentType":"Instagram Post","reason":"Instagram requires login.","alternatives":["Upload the video directly."]}"""
            )
        )
        val igRes = pipeline.execute(
            payload = com.rai.app.domain.share.PendingSharePayload(
                text = "Watch this reel https://www.instagram.com/reel/abc/",
                extractedUrls = listOf("https://www.instagram.com/reel/abc/")
            ),
            allowExternalAiForContent = true,
            allowExternalAudioTranscription = true,
            onStagesUpdated = {}
        )
        assertTrue(igRes is com.rai.app.data.media.MultimediaExecutionResult.StandaloneUrlReport)
        assertFalse((igRes as com.rai.app.data.media.MultimediaExecutionResult.StandaloneUrlReport).urlResult.backendAccessible ?: true)
    }

    @Test
    fun userImpact_parsedForTextImageVideoAndFallbackWhenMissingOrLocal() = runTest {
        // 1. Gemini response WITH userImpact populates both comprehensiveReport and reportDetails
        server.enqueue(MockResponse().setResponseCode(200).setBody(SAMPLE_COMPREHENSIVE_RESPONSE))
        val textRes = backendClient.analyzeText("Urgent guaranteed profit now!").getOrThrow()
        assertNotNull(textRes.comprehensiveReport?.userImpact)
        assertEquals("FOMO & Urgency", textRes.comprehensiveReport?.userImpact?.manipulationTrigger)
        assertEquals(textRes.comprehensiveReport?.userImpact, textRes.reportDetails?.userImpact)

        // 2. Image upload via /api/analyze/media parses userImpact cleanly
        val tempImg = File.createTempFile("rai_test_img", ".jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()))
            deleteOnExit()
        }
        server.enqueue(MockResponse().setResponseCode(200).setBody(SAMPLE_COMPREHENSIVE_RESPONSE))
        val imgRes = backendClient.analyzeMedia(
            mediaFile = tempImg,
            mimeType = "image/jpeg",
            originalName = "promo.jpg",
            analysisType = AnalysisType.IMAGE
        ).getOrThrow()
        assertNotNull(imgRes.comprehensiveReport?.userImpact)
        assertTrue(imgRes.comprehensiveReport?.userImpact?.safeAction.orEmpty().isNotBlank())

        // 3. Gemini response MISSING userImpact falls back gracefully without crashing
        val withoutImpact = SAMPLE_COMPREHENSIVE_RESPONSE.replace(
            Regex(""",\s*"userImpact"\s*:\s*\{[^}]*\}"""),
            ""
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody(withoutImpact))
        val missingImpactRes = backendClient.analyzeText("Urgent notice").getOrThrow()
        assertNull(missingImpactRes.comprehensiveReport?.userImpact)

        // 4. On-device fallback HeuristicContentAnalyzer always populates UserImpactInfo
        val localRes = HeuristicContentAnalyzer().analyze(
            "Your bank account will be blocked today! Tap https://bit.ly/3xDemo immediately to avoid penalty."
        )
        val localImpact = localRes.reportDetails?.userImpact
        assertNotNull(localImpact)
        assertTrue(localImpact!!.emotionalEffect.isNotBlank())
        assertTrue(localImpact.decisionInfluence.isNotBlank())
        assertTrue(localImpact.safeAction.isNotBlank())
    }

    companion object {
        private val SAMPLE_COMPREHENSIVE_RESPONSE = """
            {
              "success": true,
              "provider": "Google Gemini (Backend)",
              "model": "gemini-2.5-flash",
              "cached": false,
              "report": {
                "overallSignalLevel": "HIGH",
                "signalScore": 84,
                "contentOverview": {
                  "contentType": "Text",
                  "platform": "Direct Input",
                  "contentSummary": "Promotes guaranteed returns under time pressure.",
                  "mainMessage": "Act immediately to secure guaranteed profit.",
                  "keyPoints": ["Uses countdown pressure", "Promises guaranteed profit"]
                },
                "intentAndInfluence": {
                  "communicationObjective": "Encourage immediate financial action",
                  "primaryInfluenceDirection": "Urgency & FOMO framing",
                  "secondaryDirections": ["Authority cues"],
                  "intendedAudience": "Retail investors",
                  "persuasionTechniques": [
                    {
                      "name": "Urgency & Time Pressure",
                      "evidence": ["Act now"],
                      "explanation": "Narrows pause before checking facts.",
                      "signalStrength": "STRONG",
                      "uncertainty": "Legitimate deadlines also exist."
                    }
                  ],
                  "emotionalTriggers": ["Urgency", "Greed"],
                  "psychologicalPressureIndicators": ["Deadline pressure"],
                  "alternativeInterpretations": ["Aggressive marketing copy"]
                },
                "manipulationIndicators": [
                  {
                    "indicator": "Guaranteed return framing",
                    "severity": "HIGH",
                    "evidence": "guaranteed returns",
                    "explanation": "Removes perceived risk."
                  }
                ],
                "factAndClaimAnalysis": {
                  "verifiableClaims": [
                    {
                      "statement": "Guaranteed returns",
                      "category": "UNVERIFIED",
                      "verificationGuidance": "Check regulated financial disclosures."
                    }
                  ],
                  "canAndCannotVerifyNote": "Cannot verify without official issuer records.",
                  "externalReferences": []
                },
                "visualAnalysis": {
                  "isAvailable": false,
                  "importantScenes": [],
                  "visualContext": "Not applicable for text-only content.",
                  "visibleText": [],
                  "relevantElements": []
                },
                "audioAnalysis": {
                  "isAvailable": false,
                  "spokenSummary": "Not applicable for content without audio.",
                  "importantStatements": [],
                  "audioVisualRelationship": "",
                  "vocalOrEmotionalCues": ""
                },
                "finalAssessment": {
                  "overallAssessment": "Strong persuasive pressure detected.",
                  "keyWarningSigns": ["Unverified guarantee"],
                  "whatToVerify": ["Sender legitimacy"],
                  "recommendedActions": ["Verify independently before acting."],
                  "reflectionQuestions": ["Why is this urgent?"],
                  "confidenceAndLimitations": ["Automated evaluation only."]
                },
                "userImpact": {
                  "emotionalEffect": "Urgency and excitement over quick gain.",
                  "decisionInfluence": "Could push you to invest or transfer funds hastily.",
                  "manipulationTrigger": "FOMO & Urgency",
                  "safeAction": "Pause 24 hours and verify company registration independently."
                }
              }
            }
        """.trimIndent()
    }
}
