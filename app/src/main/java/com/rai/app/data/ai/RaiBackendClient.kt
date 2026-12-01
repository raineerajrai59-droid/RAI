package com.rai.app.data.ai

import com.rai.app.data.preferences.UserPreferences
import com.rai.app.domain.model.AnalysisProviderMode
import com.rai.app.domain.model.AnalysisResult
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.AudioAnalysisInfo
import com.rai.app.domain.model.ClaimAnalysisItem
import com.rai.app.domain.model.ClaimCategory
import com.rai.app.domain.model.ComprehensiveAnalysisReport
import com.rai.app.domain.model.ContentOverviewInfo
import com.rai.app.domain.model.DetectedTechnique
import com.rai.app.domain.model.DirectionOfInfluence
import com.rai.app.domain.model.EmotionalSignalItem
import com.rai.app.domain.model.FactAndClaimAnalysisInfo
import com.rai.app.domain.model.FactClaimItem
import com.rai.app.domain.model.FinalAssessmentInfo
import com.rai.app.domain.model.InfluenceReportDetails
import com.rai.app.domain.model.InfluenceTechniqueType
import com.rai.app.domain.model.IntentAndInfluenceInfo
import com.rai.app.domain.model.ManipulationIndicatorItem
import com.rai.app.domain.model.MediaProcessingSummary
import com.rai.app.domain.model.PersuasiveStructureInfo
import com.rai.app.domain.model.SignalLevel
import com.rai.app.domain.model.SignalStrength
import com.rai.app.domain.model.UserImpactInfo
import com.rai.app.domain.model.VisualAnalysisInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.TimeUnit

data class BackendHealthStatus(
    val reachable: Boolean,
    val geminiConfigured: Boolean,
    val model: String = "",
    val sdk: String = "",
    val errorMessage: String? = null
)

data class BackendLinkOutcome(
    val accessible: Boolean,
    val accessMode: String = if (accessible) "metadata_only" else "inaccessible",
    val fullVideoAnalyzed: Boolean = false,
    val url: String,
    val platform: String,
    val contentType: String,
    val reason: String? = null,
    val alternatives: List<String> = emptyList(),
    val limitationNote: String? = null,
    val model: String? = null,
    val cached: Boolean = false,
    val report: ComprehensiveAnalysisReport? = null,
    val overallSignalLevel: SignalLevel = SignalLevel.LOW,
    val signalScore: Int = 15
)

data class VideoJobStatus(
    val jobId: String,
    val status: String,
    val stage: String,
    val progressPercent: Int,
    val stageMessage: String,
    val elapsedMs: Long = 0L,
    val result: AnalysisResult? = null,
    val error: String? = null,
    val code: String? = null,
    val statusCode: Int? = null,
    val retryAfterSeconds: Int? = null
)

data class BackendNotificationOutcome(
    val isSuspicious: Boolean,
    val riskLevel: SignalLevel,
    val riskIndicators: List<String>,
    val detectedTechniques: List<String>,
    val suspiciousLinks: List<String>,
    val explanation: String,
    val recommendations: List<String>,
    val limitations: String,
    val model: String,
    val cached: Boolean
)

class BackendApiException(
    val statusCode: Int,
    val code: String,
    override val message: String,
    val retryAfterSeconds: Int? = null
) : IOException(message)

/**
 * HTTP client for the RAI Node.js + Google Gemini backend.
 * Keeps all Gemini API keys strictly server-side; the Android client sends content only to the
 * configured backend endpoints and surfaces honest unavailable/quota errors without mocking AI.
 */
class RaiBackendClient(
    private val preferencesProvider: suspend () -> UserPreferences,
    private val okHttpClient: OkHttpClient = defaultClient()
) {

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun checkHealth(overrideBaseUrl: String? = null): BackendHealthStatus = withContext(Dispatchers.IO) {
        val baseUrl = (overrideBaseUrl ?: preferencesProvider().backendUrl).trim().trimEnd('/')
        if (!isValidBackendUrl(baseUrl)) {
            return@withContext BackendHealthStatus(
                reachable = false,
                geminiConfigured = false,
                errorMessage = "Invalid backend URL."
            )
        }

        val request = Request.Builder()
            .url("$baseUrl/api/health")
            .get()
            .build()

        try {
            okHttpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext BackendHealthStatus(
                        reachable = false,
                        geminiConfigured = false,
                        errorMessage = "Backend health returned HTTP ${resp.code}."
                    )
                }
                val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
                    ?: return@withContext BackendHealthStatus(
                        reachable = false,
                        geminiConfigured = false,
                        errorMessage = "Malformed health response from backend."
                    )
                BackendHealthStatus(
                    reachable = true,
                    geminiConfigured = root.bool("geminiConfigured") ?: false,
                    model = root.str("model").orEmpty(),
                    sdk = root.str("sdk").orEmpty()
                )
            }
        } catch (ex: Exception) {
            BackendHealthStatus(
                reachable = false,
                geminiConfigured = false,
                errorMessage = ex.message ?: "Unable to reach RAI backend."
            )
        }
    }

    suspend fun analyzeText(
        content: String,
        analysisType: AnalysisType = AnalysisType.TEXT,
        sourceLabel: String? = null,
        mediaSummary: MediaProcessingSummary? = null,
        platform: String = "Direct Input",
        contentType: String = analysisType.label,
        additionalContext: String = ""
    ): Result<AnalysisResult> = withContext(Dispatchers.IO) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter content to analyze."))
        }

        val baseUrl = resolveBaseUrlOrFail()
            ?: return@withContext Result.failure(IllegalStateException("Backend URL is not configured."))

        val bodyJson = buildJsonObject {
            put("text", trimmed.take(MAX_TEXT_CHARS))
            put("platform", platform)
            put("contentType", contentType)
            val contextCombined = buildString {
                if (additionalContext.isNotBlank()) append(additionalContext.trim())
                if (!sourceLabel.isNullOrBlank()) {
                    if (isNotEmpty()) append(" ")
                    append("Source: $sourceLabel.")
                }
                if (mediaSummary != null && mediaSummary.unavailableModalities.isNotEmpty()) {
                    if (isNotEmpty()) append(" ")
                    append("Unavailable modalities: ${mediaSummary.unavailableModalities.joinToString("; ")}.")
                }
            }
            if (contextCombined.isNotBlank()) put("additionalContext", contextCombined)
        }

        val request = Request.Builder()
            .url("$baseUrl/api/analyze/text")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        executeAndMapReport(
            request = request,
            originalContent = trimmed,
            analysisType = analysisType,
            sourceLabel = sourceLabel,
            mediaSummary = mediaSummary
        )
    }

    suspend fun submitVideoJob(
        videoFile: File,
        mimeType: String,
        originalName: String,
        userNotes: String = ""
    ): Result<VideoJobStatus> = withContext(Dispatchers.IO) {
        if (!videoFile.exists() || !videoFile.canRead() || videoFile.length() <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("Selected video file cannot be read."))
        }
        val baseUrl = resolveBaseUrlOrFail()
            ?: return@withContext Result.failure(IllegalStateException("Backend URL is not configured."))

        val fileMediaType = runCatching { mimeType.toMediaType() }
            .getOrElse { "video/mp4".toMediaType() }

        val multipartBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                name = "file",
                filename = originalName.ifBlank { videoFile.name },
                body = videoFile.asRequestBody(fileMediaType)
            )
            .apply {
                if (userNotes.isNotBlank()) {
                    addFormDataPart("userNotes", userNotes.trim().take(2000))
                }
            }
            .build()

        val request = Request.Builder()
            .url("$baseUrl/api/analyze/video/jobs")
            .post(multipartBody)
            .build()

        executeRequest(request).mapCatching { root ->
            parseJobStatus(root, originalContent = "[Video] $originalName", sourceLabel = originalName)
        }
    }

    suspend fun getVideoJobStatus(
        jobId: String,
        originalName: String = "video.mp4",
        userNotes: String = "",
        sourceLabel: String? = null
    ): Result<VideoJobStatus> = withContext(Dispatchers.IO) {
        val baseUrl = resolveBaseUrlOrFail()
            ?: return@withContext Result.failure(IllegalStateException("Backend URL is not configured."))

        val request = Request.Builder()
            .url("$baseUrl/api/analyze/jobs/$jobId")
            .get()
            .build()

        val displayOriginal = buildString {
            append("[Video Analysis] $originalName")
            if (userNotes.isNotBlank()) append("\nNotes: ${userNotes.trim()}")
        }

        executeRequest(request).mapCatching { root ->
            parseJobStatus(
                root = root,
                originalContent = displayOriginal,
                sourceLabel = sourceLabel ?: originalName
            )
        }
    }

    /**
     * Submits a video analysis job (or resumes polling an existing jobId) and polls backend stage progress
     * until completion or structured failure, avoiding long blocking single HTTP requests.
     */
    suspend fun analyzeVideoWithJobPolling(
        videoFile: File?,
        mimeType: String,
        originalName: String,
        userNotes: String = "",
        sourceLabel: String? = "Uploaded Video",
        existingJobId: String? = null,
        pollIntervalMs: Long = 1500L,
        maxPollDurationMs: Long = 240_000L,
        onJobCreated: (String) -> Unit = {},
        onStageUpdate: (stage: String, progress: Int, message: String) -> Unit = { _, _, _ -> }
    ): Result<AnalysisResult> = withContext(Dispatchers.IO) {
        var activeJobId = existingJobId

        if (activeJobId.isNullOrBlank()) {
            val fileToUpload = videoFile
                ?: return@withContext Result.failure(IllegalArgumentException("No video file provided for upload."))
            onStageUpdate("UPLOADING", 12, "Uploading video to RAI backend...")
            val submitted = submitVideoJob(fileToUpload, mimeType, originalName, userNotes)
            if (submitted.isFailure) {
                return@withContext Result.failure(submitted.exceptionOrNull()!!)
            }
            val initial = submitted.getOrThrow()
            activeJobId = initial.jobId
            onJobCreated(activeJobId)
            onStageUpdate(initial.stage, initial.progressPercent, initial.stageMessage)
        }

        val deadline = System.currentTimeMillis() + maxPollDurationMs
        var consecutivePollFailures = 0

        while (System.currentTimeMillis() < deadline) {
            delay(pollIntervalMs)
            val statusAttempt = getVideoJobStatus(
                jobId = activeJobId,
                originalName = originalName,
                userNotes = userNotes,
                sourceLabel = sourceLabel
            )

            if (statusAttempt.isFailure) {
                val err = statusAttempt.exceptionOrNull()
                if (err is BackendApiException && err.statusCode == 404) {
                    return@withContext Result.failure(err)
                }
                consecutivePollFailures++
                if (consecutivePollFailures >= 3) {
                    return@withContext Result.failure(
                        err ?: BackendApiException(
                            statusCode = 0,
                            code = "POLL_FAILED",
                            message = "Lost connection while checking video analysis status (jobId=$activeJobId). You can resume checking without re-uploading."
                        )
                    )
                }
                continue
            }

            consecutivePollFailures = 0
            val job = statusAttempt.getOrThrow()
            onStageUpdate(job.stage, job.progressPercent, job.stageMessage)

            when (job.status.uppercase(Locale.US)) {
                "COMPLETED" -> {
                    val res = job.result
                        ?: return@withContext Result.failure(
                            BackendApiException(502, "MISSING_REPORT", "Job completed without a valid report.")
                        )
                    return@withContext Result.success(res)
                }
                "FAILED" -> {
                    return@withContext Result.failure(
                        BackendApiException(
                            statusCode = job.statusCode ?: 502,
                            code = job.code ?: "JOB_FAILED",
                            message = job.error ?: "Video analysis failed on the backend.",
                            retryAfterSeconds = job.retryAfterSeconds
                        )
                    )
                }
            }
        }

        Result.failure(
            BackendApiException(
                statusCode = 504,
                code = "POLL_TIMEOUT",
                message = "Video is still processing on the backend after ${maxPollDurationMs / 1000}s. Tap Resume/Retry to check again without re-uploading."
            )
        )
    }

    suspend fun analyzeVideo(
        videoFile: File,
        mimeType: String,
        originalName: String,
        userNotes: String = "",
        sourceLabel: String? = "Uploaded Video",
        mediaSummary: MediaProcessingSummary? = null
    ): Result<AnalysisResult> = uploadAndAnalyze(
        endpointPath = "/api/analyze/video",
        file = videoFile,
        mimeType = mimeType,
        originalName = originalName,
        userNotes = userNotes,
        analysisType = AnalysisType.VIDEO,
        sourceLabel = sourceLabel,
        mediaSummary = mediaSummary
    )

    suspend fun analyzeMedia(
        mediaFile: File,
        mimeType: String,
        originalName: String,
        analysisType: AnalysisType,
        userNotes: String = "",
        sourceLabel: String? = null,
        mediaSummary: MediaProcessingSummary? = null
    ): Result<AnalysisResult> = uploadAndAnalyze(
        endpointPath = "/api/analyze/media",
        file = mediaFile,
        mimeType = mimeType,
        originalName = originalName,
        userNotes = userNotes,
        analysisType = analysisType,
        sourceLabel = sourceLabel,
        mediaSummary = mediaSummary
    )

    private suspend fun uploadAndAnalyze(
        endpointPath: String,
        file: File,
        mimeType: String,
        originalName: String,
        userNotes: String,
        analysisType: AnalysisType,
        sourceLabel: String?,
        mediaSummary: MediaProcessingSummary?
    ): Result<AnalysisResult> = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.canRead() || file.length() <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("Selected media file cannot be read."))
        }
        val baseUrl = resolveBaseUrlOrFail()
            ?: return@withContext Result.failure(IllegalStateException("Backend URL is not configured."))

        val fileMediaType = runCatching { mimeType.toMediaType() }
            .getOrElse { "application/octet-stream".toMediaType() }

        val multipartBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                name = "file",
                filename = originalName.ifBlank { file.name },
                body = file.asRequestBody(fileMediaType)
            )
            .apply {
                if (userNotes.isNotBlank()) {
                    addFormDataPart("userNotes", userNotes.trim().take(2000))
                }
            }
            .build()

        val request = Request.Builder()
            .url("$baseUrl$endpointPath")
            .post(multipartBody)
            .build()

        val displayOriginal = buildString {
            append("[${analysisType.label}] $originalName")
            if (userNotes.isNotBlank()) {
                append("\nNotes: ${userNotes.trim()}")
            }
        }

        executeAndMapReport(
            request = request,
            originalContent = displayOriginal,
            analysisType = analysisType,
            sourceLabel = sourceLabel ?: originalName,
            mediaSummary = mediaSummary
        )
    }

    suspend fun analyzeLink(url: String, userNotes: String = ""): Result<BackendLinkOutcome> = withContext(Dispatchers.IO) {
        val baseUrl = resolveBaseUrlOrFail()
            ?: return@withContext Result.failure(IllegalStateException("Backend URL is not configured."))

        val bodyJson = buildJsonObject {
            put("url", url.trim())
            if (userNotes.isNotBlank()) put("userNotes", userNotes.trim())
        }

        val request = Request.Builder()
            .url("$baseUrl/api/analyze/link")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        executeRequest(request).mapCatching { root ->
            val accessible = root.bool("accessible") ?: false
            val accessMode = root.str("accessMode") ?: if (accessible) "metadata_only" else "inaccessible"
            val fullVideoAnalyzed = root.bool("fullVideoAnalyzed") ?: false
            val resolvedUrl = root.str("url") ?: url
            val platform = root.str("platform") ?: "Web"
            val contentType = root.str("contentType") ?: "Web Page"

            if (!accessible) {
                return@mapCatching BackendLinkOutcome(
                    accessible = false,
                    accessMode = accessMode,
                    fullVideoAnalyzed = false,
                    url = resolvedUrl,
                    platform = platform,
                    contentType = contentType,
                    reason = root.str("reason")
                        ?: "This link requires login or restricts automated access.",
                    alternatives = root.strList("alternatives")
                )
            }

            val model = root.str("model")
            val cached = root.bool("cached") ?: false
            val reportObj = root["report"]?.jsonObject
                ?: throw IllegalStateException("Backend link response omitted report payload.")

            val level = parseSignalLevel(reportObj.str("overallSignalLevel"))
            val score = (reportObj.int("signalScore") ?: 25).coerceIn(0, 100)
            val comprehensive = parseComprehensiveReport(reportObj, model = model, cached = cached)

            BackendLinkOutcome(
                accessible = true,
                accessMode = accessMode,
                fullVideoAnalyzed = fullVideoAnalyzed,
                url = resolvedUrl,
                platform = platform,
                contentType = contentType,
                limitationNote = root.str("limitationNote"),
                model = model,
                cached = cached,
                report = comprehensive,
                overallSignalLevel = level,
                signalScore = score
            )
        }
    }

    suspend fun analyzeNotification(
        appPackage: String,
        title: String,
        text: String
    ): Result<BackendNotificationOutcome> = withContext(Dispatchers.IO) {
        val baseUrl = resolveBaseUrlOrFail()
            ?: return@withContext Result.failure(IllegalStateException("Backend URL is not configured."))

        val bodyJson = buildJsonObject {
            put("appPackage", appPackage.trim())
            put("title", title.trim().take(200))
            put("text", text.trim().take(1200))
        }

        val request = Request.Builder()
            .url("$baseUrl/api/analyze/notification")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        executeRequest(request).mapCatching { root ->
            val analysisObj = root["analysis"]?.jsonObject
                ?: throw IllegalStateException("Notification analysis payload missing.")
            BackendNotificationOutcome(
                isSuspicious = analysisObj.bool("isSuspicious") ?: false,
                riskLevel = parseSignalLevel(analysisObj.str("riskLevel")),
                riskIndicators = analysisObj.strList("riskIndicators"),
                detectedTechniques = analysisObj.strList("detectedTechniques"),
                suspiciousLinks = analysisObj.strList("suspiciousLinks"),
                explanation = analysisObj.str("explanation").orEmpty(),
                recommendations = analysisObj.strList("recommendations"),
                limitations = analysisObj.str("limitations").orEmpty(),
                model = root.str("model").orEmpty(),
                cached = root.bool("cached") ?: false
            )
        }
    }

    private suspend fun executeAndMapReport(
        request: Request,
        originalContent: String,
        analysisType: AnalysisType,
        sourceLabel: String?,
        mediaSummary: MediaProcessingSummary?
    ): Result<AnalysisResult> = executeRequest(request).mapCatching { root ->
        val model = root.str("model").orEmpty()
        val cached = root.bool("cached") ?: false
        val provider = root.str("provider") ?: "Google Gemini (Backend)"
        val reportObj = root["report"]?.jsonObject
            ?: throw IllegalStateException("Backend response missing structured report.")

        mapReportJsonToAnalysisResult(
            reportObj = reportObj,
            originalContent = originalContent,
            analysisType = analysisType,
            sourceLabel = sourceLabel,
            mediaSummary = mediaSummary,
            providerLabel = provider,
            modelName = model,
            cached = cached
        )
    }

    private fun executeRequest(request: Request): Result<JsonObject> {
        return try {
            okHttpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val parsed = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()

                if (!resp.isSuccessful) {
                    val errCode = parsed?.str("code") ?: "HTTP_${resp.code}"
                    val errMsg = parsed?.str("error") ?: defaultHttpErrorMessage(resp.code)
                    val retryAfter = parsed?.int("retryAfterSeconds")
                    return Result.failure(
                        BackendApiException(
                            statusCode = resp.code,
                            code = errCode,
                            message = errMsg,
                            retryAfterSeconds = retryAfter
                        )
                    )
                }

                if (parsed == null) {
                    return Result.failure(
                        BackendApiException(
                            statusCode = resp.code,
                            code = "INVALID_JSON",
                            message = "Backend returned unreadable JSON."
                        )
                    )
                }

                Result.success(parsed)
            }
        } catch (st: SocketTimeoutException) {
            Result.failure(
                BackendApiException(
                    statusCode = 504,
                    code = "CLIENT_TIMEOUT",
                    message = "Network request timed out while communicating with the RAI backend (${st.message ?: "socket timeout"}). Verify Wi-Fi connectivity and that the server is running."
                )
            )
        } catch (io: IOException) {
            Result.failure(
                BackendApiException(
                    statusCode = 0,
                    code = "BACKEND_UNREACHABLE",
                    message = "Unable to connect to the RAI backend (${io.message ?: "network error"})."
                )
            )
        }
    }

    private suspend fun resolveBaseUrlOrFail(): String? {
        val prefs = preferencesProvider()
        val trimmed = prefs.backendUrl.trim().trimEnd('/')
        return trimmed.takeIf { isValidBackendUrl(it) }
    }

    fun isValidBackendUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.US)
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    private fun parseJobStatus(
        root: JsonObject,
        originalContent: String,
        sourceLabel: String?
    ): VideoJobStatus {
        val status = root.str("status") ?: "QUEUED"
        val resultObj = root["result"]?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.jsonObject
        val reportObj = resultObj?.get("report")?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.jsonObject

        val mappedResult = if (status.equals("COMPLETED", ignoreCase = true) && reportObj != null) {
            mapReportJsonToAnalysisResult(
                reportObj = reportObj,
                originalContent = originalContent,
                analysisType = AnalysisType.VIDEO,
                sourceLabel = sourceLabel,
                mediaSummary = null,
                providerLabel = resultObj.str("provider") ?: "Google Gemini Multimodal (Backend)",
                modelName = resultObj.str("model").orEmpty(),
                cached = resultObj.bool("cached") ?: false
            )
        } else null

        return VideoJobStatus(
            jobId = root.str("jobId").orEmpty(),
            status = status,
            stage = root.str("stage") ?: "UPLOADING",
            progressPercent = root.int("progressPercent") ?: 0,
            stageMessage = root.str("stageMessage").orEmpty(),
            elapsedMs = (root.int("elapsedMs") ?: 0).toLong(),
            result = mappedResult,
            error = root.str("error"),
            code = root.str("code"),
            statusCode = root.int("statusCode"),
            retryAfterSeconds = root.int("retryAfterSeconds")
        )
    }

    fun buildAnalysisResultFromLinkOutcome(
        outcome: BackendLinkOutcome,
        extraContent: String = ""
    ): AnalysisResult? {
        val comprehensive = outcome.report ?: return null
        val accessBadge = when (outcome.accessMode) {
            "full_video" -> "Full Video Analysis (${outcome.platform})"
            "transcript_based" -> "Transcript-Based Analysis (${outcome.platform})"
            else -> "Public Metadata Analysis (${outcome.platform})"
        }
        val original = buildString {
            append(outcome.url)
            if (extraContent.isNotBlank() && !extraContent.equals(outcome.url, ignoreCase = true)) {
                append("\n\n").append(extraContent)
            }
        }
        val reportDetails = buildReportDetails(
            comprehensive = comprehensive,
            detectedTechniques = emptyList(),
            mediaSummary = null
        )
        val limitations = (
            listOfNotNull(outcome.limitationNote) +
                comprehensive.finalAssessment.confidenceAndLimitations +
                AnalysisResult.DEFAULT_LIMITATIONS
            ).distinct()

        return AnalysisResult(
            originalContent = original,
            analysisType = if (outcome.fullVideoAnalyzed) AnalysisType.VIDEO else AnalysisType.LINK,
            overallSignalLevel = outcome.overallSignalLevel,
            totalSignalScore = outcome.signalScore,
            summary = comprehensive.contentOverview.contentSummary
                .ifBlank { comprehensive.finalAssessment.overallAssessment },
            detectedTechniques = comprehensive.manipulationIndicators.map { item ->
                val matched = mapTechniqueType(item.indicator)
                DetectedTechnique(
                    technique = matched,
                    displayName = item.indicator,
                    shortDescription = matched.shortDescription,
                    evidence = listOfNotNull(item.evidence.takeIf { it.isNotBlank() }),
                    whyItInfluences = item.explanation.ifBlank { matched.whyItInfluences },
                    signalStrength = when (item.severity.uppercase(Locale.US)) {
                        "HIGH" -> SignalStrength.STRONG
                        "LOW" -> SignalStrength.SUBTLE
                        else -> SignalStrength.MODERATE
                    },
                    uncertaintyExplanation = matched.uncertaintyExplanation,
                    weightScore = 12
                )
            },
            evidenceSpans = emptyList(),
            suggestions = comprehensive.finalAssessment.recommendedActions.ifEmpty {
                listOf("Verify factual claims independently before acting on or resharing.")
            },
            reflectionQuestions = comprehensive.finalAssessment.reflectionQuestions.ifEmpty {
                listOf("What key context or visual/spoken evidence might be missing?")
            },
            providerMode = AnalysisProviderMode.GEMINI_BACKEND,
            providerDescription = "Google Gemini ($accessBadge) • Model: ${outcome.model ?: "Gemini"}",
            signalStrengthDescription = "$accessBadge: ${outcome.overallSignalLevel.label} (${outcome.signalScore}/100)",
            limitations = limitations,
            sourceLabel = accessBadge,
            reportDetails = reportDetails,
            comprehensiveReport = comprehensive,
            isAiGenerated = true
        )
    }

    private fun buildReportDetails(
        comprehensive: ComprehensiveAnalysisReport,
        detectedTechniques: List<DetectedTechnique>,
        mediaSummary: MediaProcessingSummary?
    ): InfluenceReportDetails {
        val emotionalSignals = comprehensive.intentAndInfluence.emotionalTriggers.map { emo ->
            EmotionalSignalItem(
                emotion = emo,
                evidence = emptyList(),
                framingNote = "Identified in multimodal/linguistic influence evaluation."
            )
        }
        val claimsAndEvidence = comprehensive.factAndClaimAnalysis.verifiableClaims.map { claim ->
            ClaimAnalysisItem(
                statement = claim.statement,
                category = when (claim.category.uppercase(Locale.US)) {
                    "FACT_CLAIM" -> ClaimCategory.DIRECT_STATEMENT
                    "OPINION" -> ClaimCategory.OPINION
                    "PREDICTION" -> ClaimCategory.PREDICTION
                    "ASSUMPTION", "UNVERIFIED" -> ClaimCategory.UNVERIFIED_CLAIM
                    else -> ClaimCategory.REQUIRES_VERIFICATION
                },
                note = claim.verificationGuidance
            )
        }
        return InfluenceReportDetails(
            whatContentIsSaying = buildString {
                append(comprehensive.contentOverview.mainMessage.ifBlank { comprehensive.contentOverview.contentSummary })
                if (comprehensive.contentOverview.keyPoints.isNotEmpty()) {
                    append("\n\nKey points:\n")
                    append(comprehensive.contentOverview.keyPoints.joinToString("\n") { "• $it" })
                }
            },
            directionOfInfluence = DirectionOfInfluence(
                primaryDirection = comprehensive.intentAndInfluence.primaryInfluenceDirection
                    .ifBlank { "Potential persuasive framing — review context independently." },
                secondaryDirections = comprehensive.intentAndInfluence.secondaryDirections,
                supportingEvidence = detectedTechniques.flatMap { it.evidence }.distinct().take(6),
                alternativeInterpretations = comprehensive.intentAndInfluence.alternativeInterpretations,
                isUnclear = comprehensive.intentAndInfluence.primaryInfluenceDirection.isBlank()
            ),
            emotionalSignals = emotionalSignals,
            claimsAndEvidence = claimsAndEvidence,
            persuasiveStructure = if (comprehensive.intentAndInfluence.psychologicalPressureIndicators.isNotEmpty()) {
                PersuasiveStructureInfo(
                    stages = comprehensive.intentAndInfluence.psychologicalPressureIndicators,
                    explanation = comprehensive.intentAndInfluence.communicationObjective
                )
            } else null,
            mediaSummary = mediaSummary,
            userImpact = comprehensive.userImpact
        )
    }

    private fun mapReportJsonToAnalysisResult(
        reportObj: JsonObject,
        originalContent: String,
        analysisType: AnalysisType,
        sourceLabel: String?,
        mediaSummary: MediaProcessingSummary?,
        providerLabel: String,
        modelName: String,
        cached: Boolean
    ): AnalysisResult {
        val comprehensive = parseComprehensiveReport(reportObj, model = modelName, cached = cached)
        val signalLevel = parseSignalLevel(reportObj.str("overallSignalLevel"))
        val signalScore = (reportObj.int("signalScore") ?: defaultScoreForLevel(signalLevel)).coerceIn(0, 100)

        val intentObj = reportObj["intentAndInfluence"]?.jsonObject
        val techArr = intentObj?.get("persuasionTechniques") as? JsonArray ?: JsonArray(emptyList())
        val detectedTechniques = techArr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val name = obj.str("name").orEmpty().ifBlank { return@mapNotNull null }
            val matchedType = mapTechniqueType(name)
            val evidence = obj.strList("evidence")
            val explanation = obj.str("explanation").orEmpty().ifBlank { matchedType.whyItInfluences }
            val strength = when (obj.str("signalStrength")?.uppercase(Locale.US)) {
                "STRONG" -> SignalStrength.STRONG
                "SUBTLE" -> SignalStrength.SUBTLE
                else -> SignalStrength.MODERATE
            }
            val uncertainty = obj.str("uncertainty").orEmpty().ifBlank { matchedType.uncertaintyExplanation }

            DetectedTechnique(
                technique = matchedType,
                displayName = name,
                shortDescription = matchedType.shortDescription,
                evidence = evidence,
                whyItInfluences = explanation,
                signalStrength = strength,
                uncertaintyExplanation = uncertainty,
                weightScore = when (strength) {
                    SignalStrength.STRONG -> 18
                    SignalStrength.MODERATE -> 12
                    SignalStrength.SUBTLE -> 6
                }
            )
        }

        val emotionalSignals = comprehensive.intentAndInfluence.emotionalTriggers.map { emo ->
            EmotionalSignalItem(
                emotion = emo,
                evidence = emptyList(),
                framingNote = "Identified in multimodal/linguistic influence evaluation."
            )
        }

        val claimsAndEvidence = comprehensive.factAndClaimAnalysis.verifiableClaims.map { claim ->
            ClaimAnalysisItem(
                statement = claim.statement,
                category = when (claim.category.uppercase(Locale.US)) {
                    "FACT_CLAIM" -> ClaimCategory.DIRECT_STATEMENT
                    "OPINION" -> ClaimCategory.OPINION
                    "PREDICTION" -> ClaimCategory.PREDICTION
                    "ASSUMPTION", "UNVERIFIED" -> ClaimCategory.UNVERIFIED_CLAIM
                    else -> ClaimCategory.REQUIRES_VERIFICATION
                },
                note = claim.verificationGuidance
            )
        }

        val mergedMediaSummary = buildMergedMediaSummary(
            existing = mediaSummary,
            comprehensive = comprehensive,
            analysisType = analysisType
        )

        val reportDetails = InfluenceReportDetails(
            whatContentIsSaying = buildString {
                append(comprehensive.contentOverview.mainMessage.ifBlank { comprehensive.contentOverview.contentSummary })
                if (comprehensive.contentOverview.keyPoints.isNotEmpty()) {
                    append("\n\nKey points:\n")
                    append(comprehensive.contentOverview.keyPoints.joinToString("\n") { "• $it" })
                }
            },
            directionOfInfluence = DirectionOfInfluence(
                primaryDirection = comprehensive.intentAndInfluence.primaryInfluenceDirection
                    .ifBlank { "Potential persuasive framing — review context independently." },
                secondaryDirections = comprehensive.intentAndInfluence.secondaryDirections,
                supportingEvidence = detectedTechniques.flatMap { it.evidence }.distinct().take(6),
                alternativeInterpretations = comprehensive.intentAndInfluence.alternativeInterpretations,
                isUnclear = comprehensive.intentAndInfluence.primaryInfluenceDirection.isBlank()
            ),
            emotionalSignals = emotionalSignals,
            claimsAndEvidence = claimsAndEvidence,
            persuasiveStructure = if (comprehensive.intentAndInfluence.psychologicalPressureIndicators.isNotEmpty()) {
                PersuasiveStructureInfo(
                    stages = comprehensive.intentAndInfluence.psychologicalPressureIndicators,
                    explanation = comprehensive.intentAndInfluence.communicationObjective
                )
            } else null,
            mediaSummary = mergedMediaSummary,
            userImpact = comprehensive.userImpact
        )

        val suggestions = comprehensive.finalAssessment.recommendedActions.ifEmpty {
            listOf(
                "Pause before acting or sharing until claims are checked against independent sources.",
                "Separate verifiable facts from emotional or urgent framing."
            )
        }

        val reflectionQuestions = comprehensive.finalAssessment.reflectionQuestions.ifEmpty {
            listOf(
                "What evidence supports the main claim independently of how it is framed?",
                "What action or belief does this content encourage right now?"
            )
        }

        val limitations = (comprehensive.finalAssessment.confidenceAndLimitations + AnalysisResult.DEFAULT_LIMITATIONS)
            .distinct()

        val cacheNote = if (cached) " (cached result)" else ""

        return AnalysisResult(
            originalContent = originalContent,
            analysisType = analysisType,
            overallSignalLevel = signalLevel,
            totalSignalScore = signalScore,
            summary = comprehensive.contentOverview.contentSummary
                .ifBlank { comprehensive.finalAssessment.overallAssessment },
            detectedTechniques = detectedTechniques,
            evidenceSpans = emptyList(),
            suggestions = suggestions,
            reflectionQuestions = reflectionQuestions,
            providerMode = AnalysisProviderMode.GEMINI_BACKEND,
            providerDescription = "$providerLabel • Model: ${modelName.ifBlank { "Gemini" }}$cacheNote",
            signalStrengthDescription = "Gemini AI Assessment: ${signalLevel.label} ($signalScore/100)",
            limitations = limitations,
            sourceLabel = sourceLabel,
            reportDetails = reportDetails,
            comprehensiveReport = comprehensive,
            isAiGenerated = true
        )
    }

    private fun parseComprehensiveReport(
        reportObj: JsonObject,
        model: String?,
        cached: Boolean
    ): ComprehensiveAnalysisReport {
        val overviewObj = reportObj["contentOverview"]?.jsonObject
        val intentObj = reportObj["intentAndInfluence"]?.jsonObject
        val manipArr = reportObj["manipulationIndicators"] as? JsonArray ?: JsonArray(emptyList())
        val factObj = reportObj["factAndClaimAnalysis"]?.jsonObject
        val visualObj = reportObj["visualAnalysis"]?.jsonObject
        val audioObj = reportObj["audioAnalysis"]?.jsonObject
        val finalObj = reportObj["finalAssessment"]?.jsonObject
        val impactObj = reportObj["userImpact"]?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.jsonObject
        val parsedImpact = impactObj?.let { obj ->
            UserImpactInfo(
                emotionalEffect = obj.str("emotionalEffect").orEmpty(),
                decisionInfluence = obj.str("decisionInfluence").orEmpty(),
                manipulationTrigger = obj.str("manipulationTrigger").orEmpty(),
                safeAction = obj.str("safeAction").orEmpty()
            ).takeIf {
                it.emotionalEffect.isNotBlank() ||
                    it.decisionInfluence.isNotBlank() ||
                    it.manipulationTrigger.isNotBlank() ||
                    it.safeAction.isNotBlank()
            }
        }

        return ComprehensiveAnalysisReport(
            contentOverview = ContentOverviewInfo(
                contentType = overviewObj?.str("contentType").orEmpty().ifBlank { "Content" },
                platform = overviewObj?.str("platform").orEmpty().ifBlank { "Direct Input" },
                contentSummary = overviewObj?.str("contentSummary").orEmpty(),
                mainMessage = overviewObj?.str("mainMessage").orEmpty(),
                keyPoints = overviewObj?.strList("keyPoints").orEmpty()
            ),
            intentAndInfluence = IntentAndInfluenceInfo(
                communicationObjective = intentObj?.str("communicationObjective").orEmpty(),
                primaryInfluenceDirection = intentObj?.str("primaryInfluenceDirection").orEmpty(),
                secondaryDirections = intentObj?.strList("secondaryDirections").orEmpty(),
                intendedAudience = intentObj?.str("intendedAudience").orEmpty(),
                emotionalTriggers = intentObj?.strList("emotionalTriggers").orEmpty(),
                psychologicalPressureIndicators = intentObj?.strList("psychologicalPressureIndicators").orEmpty(),
                alternativeInterpretations = intentObj?.strList("alternativeInterpretations").orEmpty()
            ),
            manipulationIndicators = manipArr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                ManipulationIndicatorItem(
                    indicator = obj.str("indicator").orEmpty(),
                    severity = obj.str("severity").orEmpty().ifBlank { "MODERATE" },
                    evidence = obj.str("evidence").orEmpty(),
                    explanation = obj.str("explanation").orEmpty()
                )
            }.filter { it.indicator.isNotBlank() },
            factAndClaimAnalysis = FactAndClaimAnalysisInfo(
                verifiableClaims = (factObj?.get("verifiableClaims") as? JsonArray ?: JsonArray(emptyList()))
                    .mapNotNull { elem ->
                        val obj = elem as? JsonObject ?: return@mapNotNull null
                        FactClaimItem(
                            statement = obj.str("statement").orEmpty(),
                            category = obj.str("category").orEmpty().ifBlank { "UNVERIFIED" },
                            verificationGuidance = obj.str("verificationGuidance").orEmpty()
                        )
                    }.filter { it.statement.isNotBlank() },
                missingContext = factObj?.strList("missingContext").orEmpty(),
                canAndCannotVerifyNote = factObj?.str("canAndCannotVerifyNote").orEmpty(),
                externalReferences = factObj?.strList("externalReferences").orEmpty()
            ),
            visualAnalysis = VisualAnalysisInfo(
                isAvailable = visualObj?.bool("isAvailable") ?: false,
                importantScenes = visualObj?.strList("importantScenes").orEmpty(),
                visualContext = visualObj?.str("visualContext").orEmpty()
                    .ifBlank { "Not applicable for text-only content." },
                visibleText = visualObj?.strList("visibleText").orEmpty(),
                relevantElements = visualObj?.strList("relevantElements").orEmpty()
            ),
            audioAnalysis = AudioAnalysisInfo(
                isAvailable = audioObj?.bool("isAvailable") ?: false,
                spokenSummary = audioObj?.str("spokenSummary").orEmpty()
                    .ifBlank { "Not applicable for content without audio." },
                importantStatements = audioObj?.strList("importantStatements").orEmpty(),
                audioVisualRelationship = audioObj?.str("audioVisualRelationship").orEmpty(),
                vocalOrEmotionalCues = audioObj?.str("vocalOrEmotionalCues").orEmpty()
            ),
            finalAssessment = FinalAssessmentInfo(
                overallAssessment = finalObj?.str("overallAssessment").orEmpty(),
                keyWarningSigns = finalObj?.strList("keyWarningSigns").orEmpty(),
                whatToVerify = finalObj?.strList("whatToVerify").orEmpty(),
                recommendedActions = finalObj?.strList("recommendedActions").orEmpty(),
                reflectionQuestions = finalObj?.strList("reflectionQuestions").orEmpty(),
                confidenceAndLimitations = finalObj?.strList("confidenceAndLimitations").orEmpty()
            ),
            userImpact = parsedImpact,
            modelName = model,
            cached = cached
        )
    }

    private fun buildMergedMediaSummary(
        existing: MediaProcessingSummary?,
        comprehensive: ComprehensiveAnalysisReport,
        analysisType: AnalysisType
    ): MediaProcessingSummary? {
        if (existing != null) {
            return existing.copy(
                transcriptText = existing.transcriptText ?: comprehensive.audioAnalysis.spokenSummary.takeIf {
                    comprehensive.audioAnalysis.isAvailable && it.isNotBlank()
                },
                visualOcrText = existing.visualOcrText ?: comprehensive.visualAnalysis.visibleText
                    .takeIf { comprehensive.visualAnalysis.isAvailable && it.isNotEmpty() }
                    ?.joinToString("\n")
            )
        }
        if (analysisType != AnalysisType.VIDEO && analysisType != AnalysisType.AUDIO) return null

        val analyzed = buildList {
            if (comprehensive.audioAnalysis.isAvailable) add("Gemini Multimodal Audio")
            if (comprehensive.visualAnalysis.isAvailable) add("Gemini Multimodal Video Frames & Text")
        }
        val unavailable = buildList {
            if (!comprehensive.audioAnalysis.isAvailable) add("Audio track unavailable or silent")
            if (!comprehensive.visualAnalysis.isAvailable && analysisType == AnalysisType.VIDEO) {
                add("Visual track unavailable")
            }
        }
        return MediaProcessingSummary(
            mediaTypeLabel = analysisType.label,
            mediaProcessingStatus = "Processed directly via Gemini Multimodal File API",
            transcriptionStatus = if (comprehensive.audioAnalysis.isAvailable) "Spoken content analyzed by Gemini" else "No spoken audio detected",
            visualAnalysisStatus = if (comprehensive.visualAnalysis.isAvailable) "Video frames & on-screen text analyzed by Gemini" else "Not applicable",
            transcriptText = comprehensive.audioAnalysis.spokenSummary.takeIf { comprehensive.audioAnalysis.isAvailable },
            visualOcrText = comprehensive.visualAnalysis.visibleText.takeIf { it.isNotEmpty() }?.joinToString("\n"),
            analyzedModalities = analyzed,
            unavailableModalities = unavailable
        )
    }

    private fun parseSignalLevel(raw: String?): SignalLevel = when (raw?.uppercase(Locale.US)) {
        "LOW" -> SignalLevel.LOW
        "ELEVATED" -> SignalLevel.ELEVATED
        "HIGH" -> SignalLevel.HIGH
        else -> SignalLevel.MODERATE
    }

    private fun defaultScoreForLevel(level: SignalLevel): Int = when (level) {
        SignalLevel.LOW -> 18
        SignalLevel.MODERATE -> 45
        SignalLevel.ELEVATED -> 70
        SignalLevel.HIGH -> 88
    }

    private fun mapTechniqueType(name: String): InfluenceTechniqueType {
        val lower = name.lowercase(Locale.US)
        return when {
            "urgency" in lower || "time pressure" in lower || "deadline" in lower -> InfluenceTechniqueType.URGENCY
            "fear" in lower || "threat" in lower || "panic" in lower -> InfluenceTechniqueType.FEAR
            "fomo" in lower || "missing out" in lower -> InfluenceTechniqueType.FOMO
            "scarcity" in lower || "limited" in lower || "exclusive" in lower -> InfluenceTechniqueType.SCARCITY
            "social" in lower || "peer" in lower || "crowd" in lower -> InfluenceTechniqueType.SOCIAL_PRESSURE
            "authority" in lower || "impersonat" in lower || "official" in lower -> InfluenceTechniqueType.AUTHORITY
            "guilt" in lower || "shame" in lower -> InfluenceTechniqueType.GUILT_SHAME_PRESSURE
            "emotion" in lower || "sympathy" in lower || "flattery" in lower || "outrage" in lower -> InfluenceTechniqueType.EMOTIONAL_PRESSURE
            "financial" in lower || "profit" in lower || "prize" in lower || "money" in lower -> InfluenceTechniqueType.FINANCIAL_MANIPULATION
            "ideolog" in lower || "politic" in lower || "partisan" in lower -> InfluenceTechniqueType.IDEOLOGICAL_PERSUASION
            "one-sided" in lower || "selective" in lower || "bias" in lower -> InfluenceTechniqueType.SELECTIVE_FRAMING
            "unsupported" in lower || "unverified" in lower -> InfluenceTechniqueType.UNSUPPORTED_CLAIMS
            "absolute" in lower || "certainty" in lower || "guarantee" in lower || "exaggerat" in lower -> InfluenceTechniqueType.FALSE_CERTAINTY
            "repetit" in lower || "repeat" in lower || "slogan" in lower -> InfluenceTechniqueType.REPEATED_NARRATIVE
            "call to action" in lower || "cta" in lower || "click" in lower -> InfluenceTechniqueType.CALL_TO_ACTION_PRESSURE
            "story" in lower || "anecdote" in lower -> InfluenceTechniqueType.PERSUASIVE_STORYTELLING
            "us-versus-them" in lower || "in-group" in lower || "polariz" in lower -> InfluenceTechniqueType.US_VERSUS_THEM
            else -> InfluenceTechniqueType.DECEPTIVE_FRAMING
        }
    }

    private fun defaultHttpErrorMessage(code: Int): String = when (code) {
        400, 415 -> "Submitted content or file format could not be processed."
        413 -> "Uploaded file exceeds the backend size limit."
        429 -> "Gemini API quota or rate limit exceeded. Please try again later."
        503 -> "Gemini AI is not configured or temporarily unavailable on the backend."
        else -> "RAI backend returned HTTP $code."
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.int(key: String): Int? =
        this[key]?.jsonPrimitive?.intOrNull

    private fun JsonObject.bool(key: String): Boolean? =
        this[key]?.jsonPrimitive?.booleanOrNull

    private fun JsonObject.strList(key: String): List<String> =
        (this[key] as? JsonArray)?.mapNotNull {
            (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.takeIf { s -> s.isNotBlank() }
        }.orEmpty()

    companion object {
        private const val MAX_TEXT_CHARS = 18_000

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(150, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .callTimeout(180, TimeUnit.SECONDS)
            .build()
    }
}
