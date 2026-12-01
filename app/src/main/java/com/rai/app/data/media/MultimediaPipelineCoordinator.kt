package com.rai.app.data.media

import android.content.Context
import android.net.Uri
import com.rai.app.data.ai.AnalysisCoordinator
import com.rai.app.data.ai.RaiBackendClient
import com.rai.app.data.ocr.OcrTextExtractor
import com.rai.app.domain.engine.UrlAnalyzer
import com.rai.app.domain.model.AnalysisResult
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.MediaProcessingSummary
import com.rai.app.domain.share.IncomingMediaKind
import com.rai.app.domain.share.MediaAttachmentType
import com.rai.app.domain.share.PendingSharePayload
import com.rai.app.domain.share.ShareContentParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import java.io.File
import kotlin.coroutines.coroutineContext

enum class PipelineStageId(val title: String) {
    CONTENT_RECEIVED("Content Received"),
    MEDIA_PROCESSING("Media Processing"),
    AUDIO_TRANSCRIPTION("Audio Transcription"),
    VISUAL_ANALYSIS("Visual Analysis"),
    INFLUENCE_ANALYSIS("Influence Analysis"),
    REPORT_GENERATION("Report Generation")
}

enum class StageExecutionStatus {
    PENDING,
    IN_PROGRESS,
    COMPLETED,
    SKIPPED,
    FAILED
}

data class PipelineStageItem(
    val id: PipelineStageId,
    val status: StageExecutionStatus,
    val detail: String = ""
)

sealed class MultimediaExecutionResult {
    data class ContentReport(
        val result: AnalysisResult,
        val notice: String? = null
    ) : MultimediaExecutionResult()

    data class StandaloneUrlReport(
        val urlResult: com.rai.app.domain.model.UrlAnalysisResult
    ) : MultimediaExecutionResult()

    data class Error(val message: String) : MultimediaExecutionResult()
}

/**
 * Unified multimodal orchestration pipeline for text, URLs, images, audio, video, and mixed shares.
 * Emits honest per-stage progress (skipping unavailable stages with reasons, never faking completion).
 */
class MultimediaPipelineCoordinator(
    private val mediaMetadataInspector: MediaMetadataInspector,
    private val videoFrameSampler: VideoFrameSampler,
    private val audioExtractor: AudioExtractor,
    private val audioTranscriber: AudioTranscriptionProvider,
    private val ocrTextExtractor: OcrTextExtractor,
    private val urlAnalyzer: UrlAnalyzer,
    private val analysisCoordinator: AnalysisCoordinator,
    private val backendClient: RaiBackendClient? = null,
    private val appContext: Context? = null
) {

    fun buildInitialStages(payload: PendingSharePayload): List<PipelineStageItem> {
        val plan = payload.buildRoutingPlan()
        return buildList {
            add(PipelineStageItem(PipelineStageId.CONTENT_RECEIVED, StageExecutionStatus.COMPLETED, plan.detectedKind.label))
            if (plan.hasLocalMedia) {
                add(PipelineStageItem(PipelineStageId.MEDIA_PROCESSING, StageExecutionStatus.PENDING))
            }
            if (plan.requiresTranscription) {
                add(PipelineStageItem(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.PENDING))
            }
            if (plan.requiresOcr || plan.requiresFrameSampling) {
                add(PipelineStageItem(PipelineStageId.VISUAL_ANALYSIS, StageExecutionStatus.PENDING))
            }
            add(PipelineStageItem(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.PENDING))
            add(PipelineStageItem(PipelineStageId.REPORT_GENERATION, StageExecutionStatus.PENDING))
        }
    }

    suspend fun execute(
        payload: PendingSharePayload,
        allowExternalAiForContent: Boolean,
        allowExternalAudioTranscription: Boolean,
        onStagesUpdated: (List<PipelineStageItem>) -> Unit
    ): MultimediaExecutionResult {
        val plan = payload.buildRoutingPlan()
        if (!plan.isAccessible || !payload.hasAnalyzableContent) {
            return MultimediaExecutionResult.Error(
                "No accessible or analyzable text, link, image, audio, or video content is available."
            )
        }

        val stages = buildInitialStages(payload).toMutableList()
        fun updateStage(id: PipelineStageId, status: StageExecutionStatus, detail: String = "") {
            val idx = stages.indexOfFirst { it.id == id }
            if (idx >= 0) {
                stages[idx] = stages[idx].copy(status = status, detail = detail)
                onStagesUpdated(stages.toList())
            }
        }
        onStagesUpdated(stages.toList())

        val validImages = payload.images.filter { it.loadError == null }
        val validVideos = payload.videos.filter { it.loadError == null }
        val validAudios = payload.audios.filter { it.loadError == null }
        val trimmedText = payload.text.trim()
        val manualTranscript = payload.manualTranscriptOrContext.trim()
        val urls = payload.extractedUrls

        // Shared URL (either standalone or URL + short platform share wrapper text) with no local media
        val nonUrlTextWords = trimmedText
            .let { text -> urls.fold(text) { acc, u -> acc.replace(u, " ") } }
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        val isStandaloneOrWrapperUrl = urls.size == 1 &&
            validImages.isEmpty() &&
            validVideos.isEmpty() &&
            validAudios.isEmpty() &&
            (trimmedText.equals(urls.first(), ignoreCase = true) || nonUrlTextWords.size <= 5) &&
            manualTranscript.isBlank()

        var linkAccessWarning: String? = null
        if (urls.isNotEmpty() && validImages.isEmpty() && validVideos.isEmpty() && validAudios.isEmpty()) {
            updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.IN_PROGRESS, "Inspecting URL & retrieving permitted public content")
            val inspected = urlAnalyzer.analyze(urls.first())
            if (isStandaloneOrWrapperUrl && inspected.isFailure) {
                val errMsg = inspected.exceptionOrNull()?.message ?: "Unable to inspect shared URL."
                updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.FAILED, errMsg)
                return MultimediaExecutionResult.Error(errMsg)
            }

            if (allowExternalAiForContent && backendClient != null) {
                val linkOutcome = backendClient.analyzeLink(
                    url = urls.first(),
                    userNotes = listOf(trimmedText, manualTranscript).filter { it.isNotBlank() }.joinToString("\n")
                ).getOrNull()

                if (linkOutcome != null) {
                    if (linkOutcome.accessible && linkOutcome.report != null) {
                        val mapped = backendClient.buildAnalysisResultFromLinkOutcome(
                            outcome = linkOutcome,
                            extraContent = listOf(trimmedText, manualTranscript).filter { it.isNotBlank() }.joinToString("\n\n")
                        )
                        if (mapped != null) {
                            updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.COMPLETED)
                            updateStage(PipelineStageId.REPORT_GENERATION, StageExecutionStatus.COMPLETED)
                            return MultimediaExecutionResult.ContentReport(
                                result = mapped,
                                notice = linkOutcome.limitationNote
                            )
                        }
                    }

                    if (!linkOutcome.accessible) {
                        if (isStandaloneOrWrapperUrl && inspected.isSuccess) {
                            val finalUrlRes = inspected.getOrThrow().copy(
                                platformName = linkOutcome.platform.takeIf { it.isNotBlank() } ?: inspected.getOrThrow().platformName,
                                backendAccessible = false,
                                accessMode = linkOutcome.accessMode,
                                fullVideoAnalyzed = false,
                                restrictedReason = linkOutcome.reason,
                                suggestedAlternatives = linkOutcome.alternatives,
                                explanation = "${inspected.getOrThrow().explanation} ${linkOutcome.reason.orEmpty()}".trim()
                            )
                            updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.COMPLETED)
                            updateStage(PipelineStageId.REPORT_GENERATION, StageExecutionStatus.COMPLETED)
                            return MultimediaExecutionResult.StandaloneUrlReport(finalUrlRes)
                        }
                        linkAccessWarning = "Could not access full media at ${linkOutcome.platform} (${linkOutcome.reason}). Analyzing shared text/caption only."
                    }
                }
            }

            if (isStandaloneOrWrapperUrl && inspected.isSuccess) {
                updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.COMPLETED)
                updateStage(PipelineStageId.REPORT_GENERATION, StageExecutionStatus.COMPLETED)
                return MultimediaExecutionResult.StandaloneUrlReport(inspected.getOrThrow())
            }
        }

        val tempFilesToClean = mutableListOf<File>()
        val analyzedModalities = mutableListOf<String>()
        val unavailableModalities = mutableListOf<String>().apply {
            if (!linkAccessWarning.isNullOrBlank()) add(linkAccessWarning)
        }
        val transcriptParts = mutableListOf<String>()
        val ocrParts = mutableListOf<String>()
        val visualNotes = mutableListOf<String>()

        var totalDurationMs: Long? = null
        var sampledFramesTotal = 0
        var mediaProcessingDesc = "Not applicable"
        var transcriptionDesc = "Not applicable"
        var visualDesc = "Not applicable"

        try {
            if (trimmedText.isNotBlank()) analyzedModalities += "Shared text"
            if (manualTranscript.isNotBlank()) analyzedModalities += "User-supplied transcript/context"

            // Try direct Gemini multimodal upload for shared single video, audio, or image file if enabled
            var backendNotice: String? = null
            val singleSharedMediaCount = listOf(validVideos.size, validAudios.size, validImages.size).sum()
            if (allowExternalAiForContent && backendClient != null && appContext != null && singleSharedMediaCount == 1) {
                val isVideo = validVideos.size == 1
                val isImage = validImages.size == 1
                val attachment = when {
                    isVideo -> validVideos.first()
                    isImage -> validImages.first()
                    else -> validAudios.first()
                }
                val mediaUri = Uri.parse(attachment.uriString)
                val cachedUpload = copyUriToTempFile(appContext, mediaUri, attachment.displayName)
                if (cachedUpload != null) {
                    tempFilesToClean += cachedUpload
                    updateStage(PipelineStageId.MEDIA_PROCESSING, StageExecutionStatus.COMPLETED, "Prepared ${attachment.displayName}")
                    if (plan.requiresTranscription) {
                        updateStage(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.COMPLETED, "Included in Gemini multimodal stream")
                    }
                    if (plan.requiresFrameSampling || isImage) {
                        updateStage(PipelineStageId.VISUAL_ANALYSIS, StageExecutionStatus.COMPLETED, "Included in Gemini multimodal stream")
                    }
                    updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.IN_PROGRESS, "Analyzing media via Gemini AI backend")

                    val notesCombined = listOf(trimmedText, manualTranscript).filter { it.isNotBlank() }.joinToString("\n\n")
                    val mime = attachment.mimeType ?: when {
                        isVideo -> "video/mp4"
                        isImage -> "image/jpeg"
                        else -> "audio/mp4"
                    }
                    val aiAttempt = when {
                        isVideo -> backendClient.analyzeVideoWithJobPolling(
                            videoFile = cachedUpload,
                            mimeType = mime,
                            originalName = attachment.displayName,
                            userNotes = notesCombined,
                            sourceLabel = "Shared Video (${attachment.displayName})",
                            onStageUpdate = { stage, _, message ->
                                when (stage) {
                                    "UPLOADING", "UPLOADING_TO_GEMINI" ->
                                        updateStage(PipelineStageId.MEDIA_PROCESSING, StageExecutionStatus.IN_PROGRESS, message)
                                    "PROCESSING_VIDEO" -> {
                                        updateStage(PipelineStageId.MEDIA_PROCESSING, StageExecutionStatus.COMPLETED, "Uploaded to Gemini")
                                        if (plan.requiresTranscription) {
                                            updateStage(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.IN_PROGRESS, message)
                                        }
                                        if (plan.requiresFrameSampling) {
                                            updateStage(PipelineStageId.VISUAL_ANALYSIS, StageExecutionStatus.IN_PROGRESS, message)
                                        }
                                    }
                                    "GEMINI_ANALYSIS" -> {
                                        if (plan.requiresTranscription) {
                                            updateStage(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.COMPLETED, "Included in Gemini multimodal stream")
                                        }
                                        if (plan.requiresFrameSampling) {
                                            updateStage(PipelineStageId.VISUAL_ANALYSIS, StageExecutionStatus.COMPLETED, "Included in Gemini multimodal stream")
                                        }
                                        updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.IN_PROGRESS, message)
                                    }
                                    "GENERATING_REPORT" -> {
                                        updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.COMPLETED)
                                        updateStage(PipelineStageId.REPORT_GENERATION, StageExecutionStatus.IN_PROGRESS, message)
                                    }
                                }
                            }
                        )
                        isImage -> backendClient.analyzeMedia(
                            mediaFile = cachedUpload,
                            mimeType = mime,
                            originalName = attachment.displayName,
                            analysisType = AnalysisType.IMAGE,
                            userNotes = notesCombined,
                            sourceLabel = "Shared Image (${attachment.displayName})"
                        )
                        else -> backendClient.analyzeMedia(
                            mediaFile = cachedUpload,
                            mimeType = mime,
                            originalName = attachment.displayName,
                            analysisType = AnalysisType.AUDIO,
                            userNotes = notesCombined,
                            sourceLabel = "Shared Audio (${attachment.displayName})"
                        )
                    }

                    if (aiAttempt.isSuccess) {
                        updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.COMPLETED, "Gemini multimodal report ready")
                        updateStage(PipelineStageId.REPORT_GENERATION, StageExecutionStatus.COMPLETED)
                        return MultimediaExecutionResult.ContentReport(result = aiAttempt.getOrThrow())
                    }
                    backendNotice = "Gemini multimodal backend unavailable (${aiAttempt.exceptionOrNull()?.message}). Falling back to on-device extraction."
                }
            }

            // Stage 2 & 3 & 4 for VIDEO
            for (video in validVideos) {
                coroutineContext.ensureActive()
                val videoUri = Uri.parse(video.uriString)
                updateStage(PipelineStageId.MEDIA_PROCESSING, StageExecutionStatus.IN_PROGRESS, "Inspecting ${video.displayName}")

                val metaRes = mediaMetadataInspector.inspect(videoUri, isVideo = true, saveThumbnail = false)
                val meta = metaRes.getOrNull()
                if (metaRes.isFailure || meta == null) {
                    val err = metaRes.exceptionOrNull()?.message ?: "Video container unreadable"
                    updateStage(PipelineStageId.MEDIA_PROCESSING, StageExecutionStatus.FAILED, err)
                    unavailableModalities += "Video (${video.displayName}): $err"
                    mediaProcessingDesc = err
                    continue
                }

                totalDurationMs = meta.durationMs ?: video.durationMs
                mediaProcessingDesc = buildString {
                    append("Video inspected")
                    if (meta.width != null && meta.height != null) append(" (${meta.width}x${meta.height})")
                    MediaMetadataInspector.formatDuration(totalDurationMs)?.let { append(", duration $it") }
                }

                // Extract audio track if present
                var extractedAudio: ExtractedAudioResult? = null
                if (meta.hasAudioTrack) {
                    val extractRes = audioExtractor.extractAudioTrack(videoUri)
                    extractRes.onSuccess { res ->
                        extractedAudio = res
                        tempFilesToClean += res.audioFile
                    }.onFailure { err ->
                        unavailableModalities += "Audio extraction from video: ${err.message}"
                    }
                    updateStage(PipelineStageId.MEDIA_PROCESSING, StageExecutionStatus.COMPLETED, mediaProcessingDesc)

                    // Stage 3: Audio Transcription
                    updateStage(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.IN_PROGRESS, "Transcribing video audio")
                    val transcriptionOutcome = audioTranscriber.transcribe(
                        audioUri = if (extractedAudio == null) videoUri else null,
                        audioFile = extractedAudio?.audioFile,
                        mimeType = extractedAudio?.mimeType ?: meta.audioMimeType ?: "audio/mp4",
                        allowExternalUpload = allowExternalAudioTranscription
                    )
                    when (transcriptionOutcome) {
                        is TranscriptionOutcome.Success -> {
                            transcriptParts += transcriptionOutcome.transcript
                            analyzedModalities += "Video audio transcript (${transcriptionOutcome.providerLabel})"
                            transcriptionDesc = "Transcribed (${transcriptionOutcome.providerLabel})"
                            updateStage(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.COMPLETED, transcriptionDesc)
                        }
                        is TranscriptionOutcome.Unavailable -> {
                            unavailableModalities += "Video audio transcription (${transcriptionOutcome.reason})"
                            transcriptionDesc = "Skipped: ${transcriptionOutcome.reason}"
                            updateStage(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.SKIPPED, transcriptionOutcome.reason)
                        }
                        is TranscriptionOutcome.Failed -> {
                            unavailableModalities += "Video audio transcription failed (${transcriptionOutcome.reason})"
                            transcriptionDesc = "Failed: ${transcriptionOutcome.reason}"
                            updateStage(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.FAILED, transcriptionOutcome.reason)
                        }
                    }
                } else {
                    updateStage(PipelineStageId.MEDIA_PROCESSING, StageExecutionStatus.COMPLETED, "$mediaProcessingDesc • No audio track")
                    transcriptionDesc = "No audio track in video"
                    unavailableModalities += "Audio track (video is silent)"
                    updateStage(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.SKIPPED, transcriptionDesc)
                }

                // Stage 4: Video Frame Sampling & On-Device OCR
                if (meta.hasVideoTrack) {
                    updateStage(PipelineStageId.VISUAL_ANALYSIS, StageExecutionStatus.IN_PROGRESS, "Sampling keyframes & running on-device OCR")
                    val frameRes = videoFrameSampler.sampleAndExtractText(videoUri, totalDurationMs)
                    frameRes.onSuccess { visual ->
                        sampledFramesTotal += visual.sampledFrameCount
                        visualNotes.addAll(visual.visualContextNotes)
                        if (visual.extractedOcrText.isNotBlank()) {
                            ocrParts += visual.extractedOcrText
                            analyzedModalities += "Sampled video frame OCR (${visual.sampledFrameCount} frames)"
                        } else {
                            analyzedModalities += "Sampled video frames (${visual.sampledFrameCount} frames, no on-screen text)"
                        }
                        visualDesc = visual.statusDescription
                        updateStage(PipelineStageId.VISUAL_ANALYSIS, StageExecutionStatus.COMPLETED, visualDesc)
                    }.onFailure { err ->
                        val msg = err.message ?: "Frame analysis failed"
                        unavailableModalities += "Video visual frames ($msg)"
                        visualDesc = "Failed: $msg"
                        updateStage(PipelineStageId.VISUAL_ANALYSIS, StageExecutionStatus.FAILED, msg)
                    }
                }
            }

            // AUDIO files
            for (audio in validAudios) {
                coroutineContext.ensureActive()
                val audioUri = Uri.parse(audio.uriString)
                updateStage(PipelineStageId.MEDIA_PROCESSING, StageExecutionStatus.IN_PROGRESS, "Inspecting ${audio.displayName}")
                val metaRes = mediaMetadataInspector.inspect(audioUri, isVideo = false, saveThumbnail = false)
                val meta = metaRes.getOrNull()
                if (metaRes.isFailure || meta == null) {
                    val err = metaRes.exceptionOrNull()?.message ?: "Audio file unreadable"
                    updateStage(PipelineStageId.MEDIA_PROCESSING, StageExecutionStatus.FAILED, err)
                    unavailableModalities += "Audio (${audio.displayName}): $err"
                    mediaProcessingDesc = err
                    continue
                }

                totalDurationMs = meta.durationMs ?: audio.durationMs
                mediaProcessingDesc = buildString {
                    append("Audio inspected")
                    meta.audioMimeType?.let { append(" ($it)") }
                    MediaMetadataInspector.formatDuration(totalDurationMs)?.let { append(", duration $it") }
                }
                updateStage(PipelineStageId.MEDIA_PROCESSING, StageExecutionStatus.COMPLETED, mediaProcessingDesc)

                updateStage(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.IN_PROGRESS, "Transcribing audio")
                when (val outcome = audioTranscriber.transcribe(
                    audioUri = audioUri,
                    audioFile = null,
                    mimeType = meta.audioMimeType ?: audio.mimeType ?: "audio/mpeg",
                    allowExternalUpload = allowExternalAudioTranscription
                )) {
                    is TranscriptionOutcome.Success -> {
                        transcriptParts += outcome.transcript
                        analyzedModalities += "Audio transcript (${outcome.providerLabel})"
                        transcriptionDesc = "Transcribed (${outcome.providerLabel})"
                        updateStage(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.COMPLETED, transcriptionDesc)
                    }
                    is TranscriptionOutcome.Unavailable -> {
                        unavailableModalities += "Audio transcription (${outcome.reason})"
                        transcriptionDesc = "Skipped: ${outcome.reason}"
                        updateStage(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.SKIPPED, outcome.reason)
                    }
                    is TranscriptionOutcome.Failed -> {
                        unavailableModalities += "Audio transcription failed (${outcome.reason})"
                        transcriptionDesc = "Failed: ${outcome.reason}"
                        updateStage(PipelineStageId.AUDIO_TRANSCRIPTION, StageExecutionStatus.FAILED, outcome.reason)
                    }
                }
                if (validVideos.isEmpty() && validImages.isEmpty()) {
                    visualDesc = "Not applicable (audio-only media)"
                }
            }

            // IMAGES (OCR)
            if (validImages.isNotEmpty()) {
                updateStage(PipelineStageId.VISUAL_ANALYSIS, StageExecutionStatus.IN_PROGRESS, "Running on-device ML Kit OCR on ${validImages.size} image(s)")
                val imageFailures = mutableListOf<String>()
                for ((idx, img) in validImages.withIndex()) {
                    coroutineContext.ensureActive()
                    val ocrRes = ocrTextExtractor.extractText(Uri.parse(img.uriString))
                    ocrRes.onSuccess { text ->
                        ocrParts += if (validImages.size > 1) "[Image ${idx + 1}] $text" else text
                    }.onFailure { err ->
                        imageFailures += "${img.displayName}: ${err.message ?: "no readable text"}"
                    }
                }
                if (ocrParts.isNotEmpty()) {
                    analyzedModalities += "Image OCR (${validImages.size} image(s))"
                    visualDesc = "On-device OCR extracted text from ${validImages.size} image(s)"
                    updateStage(PipelineStageId.VISUAL_ANALYSIS, StageExecutionStatus.COMPLETED, visualDesc)
                } else if (imageFailures.isNotEmpty()) {
                    val msg = imageFailures.joinToString("; ")
                    unavailableModalities += "Image OCR ($msg)"
                    visualDesc = "No text extracted: $msg"
                    updateStage(PipelineStageId.VISUAL_ANALYSIS, StageExecutionStatus.SKIPPED, msg)
                }
            }

            // Inspect any embedded URLs offline
            val urlNotes = urls.mapNotNull { url ->
                urlAnalyzer.analyze(url).getOrNull()?.let { inspected ->
                    if (inspected.isSocialMediaLink) {
                        unavailableModalities += "${inspected.platformName ?: "Social"} link media (URL only—actual media not accessible)"
                        "RAI received the ${inspected.platformName ?: "social media"} link '${inspected.host}', but the actual media was not accessible for direct analysis."
                    } else {
                        "Link '${inspected.host}' (${inspected.overallSignalLevel.label}): ${inspected.explanation}"
                    }
                }
            }
            if (urls.isNotEmpty()) analyzedModalities += "Offline URL structure (${urls.size} link(s))"

            val transcriptCombined = transcriptParts.joinToString("\n\n").trim()
            val ocrCombined = ocrParts.joinToString("\n\n").trim()

            val analysisInputText = buildString {
                if (trimmedText.isNotBlank()) append(trimmedText)
                if (manualTranscript.isNotBlank()) {
                    if (isNotEmpty()) append("\n\n")
                    append(manualTranscript)
                }
                if (transcriptCombined.isNotBlank()) {
                    if (isNotEmpty()) append("\n\n")
                    append(transcriptCombined)
                }
                if (ocrCombined.isNotBlank()) {
                    if (isNotEmpty()) append("\n\n")
                    append(ocrCombined)
                }
            }.trim()

            if (analysisInputText.isBlank()) {
                updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.FAILED, "No text, transcript, or on-screen text available to analyze")
                val reason = buildString {
                    append("Media metadata was inspected, but no spoken transcript or readable on-screen text could be extracted locally.")
                    if (unavailableModalities.isNotEmpty()) {
                        append(" Details: ${unavailableModalities.joinToString("; ")}.")
                    }
                    append(" You can enable External AI transcription in Settings or paste captions/transcript manually.")
                }
                return MultimediaExecutionResult.Error(reason)
            }

            // Stage 5: Influence Analysis
            updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.IN_PROGRESS, "Evaluating influence techniques & Direction of Influence")

            val resultType = when (plan.detectedKind) {
                IncomingMediaKind.VIDEO -> AnalysisType.VIDEO
                IncomingMediaKind.AUDIO -> AnalysisType.AUDIO
                IncomingMediaKind.IMAGE -> AnalysisType.IMAGE
                else -> AnalysisType.SHARED
            }

            val mediaSummary = if (plan.hasLocalMedia || urls.isNotEmpty()) {
                MediaProcessingSummary(
                    mediaTypeLabel = plan.detectedKind.label,
                    durationFormatted = MediaMetadataInspector.formatDuration(totalDurationMs),
                    mediaProcessingStatus = mediaProcessingDesc,
                    transcriptionStatus = transcriptionDesc,
                    visualAnalysisStatus = visualDesc,
                    transcriptText = transcriptCombined.ifBlank { manualTranscript.ifBlank { null } },
                    visualOcrText = ocrCombined.ifBlank { null },
                    sampledFrameCount = sampledFramesTotal,
                    analyzedModalities = analyzedModalities.distinct(),
                    unavailableModalities = unavailableModalities.distinct()
                )
            } else null

            val outcome = analysisCoordinator.analyzeContent(
                content = analysisInputText,
                analysisType = resultType,
                useExternalAiIfReady = allowExternalAiForContent,
                sourceLabel = "${plan.detectedKind.label} (${analyzedModalities.joinToString(" + ")})",
                mediaSummary = mediaSummary
            )

            return outcome.fold(
                onSuccess = { coordinated ->
                    updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.COMPLETED)
                    updateStage(PipelineStageId.REPORT_GENERATION, StageExecutionStatus.IN_PROGRESS, "Assembling 10-section report")

                    var finalResult = coordinated.result
                    if (urlNotes.isNotEmpty() || visualNotes.isNotEmpty()) {
                        finalResult = finalResult.copy(
                            suggestions = (urlNotes + finalResult.suggestions).distinct(),
                            limitations = (finalResult.limitations + visualNotes).distinct()
                        )
                    }
                    updateStage(PipelineStageId.REPORT_GENERATION, StageExecutionStatus.COMPLETED)
                    val combinedNotice = listOfNotNull(linkAccessWarning, backendNotice, coordinated.fallbackNotice)
                        .distinct()
                        .joinToString(" ")
                        .ifBlank { null }
                    MultimediaExecutionResult.ContentReport(
                        result = finalResult,
                        notice = combinedNotice
                    )
                },
                onFailure = { err ->
                    updateStage(PipelineStageId.INFLUENCE_ANALYSIS, StageExecutionStatus.FAILED, err.message.orEmpty())
                    MultimediaExecutionResult.Error(err.message ?: "Influence analysis failed.")
                }
            )
        } catch (ce: CancellationException) {
            throw ce
        } finally {
            // Delete temporary extracted audio / staged media files immediately after pipeline completes or cancels
            tempFilesToClean.forEach { file -> runCatching { file.delete() } }
        }
    }

    private fun copyUriToTempFile(context: Context, uri: Uri, displayName: String): File? {
        return runCatching {
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "media.bin" }
            val outDir = File(context.cacheDir, "rai_upload_staging").apply { mkdirs() }
            val outFile = File(outDir, "stage_${System.currentTimeMillis()}_$safeName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            if (outFile.length() > 0L) outFile else null
        }.getOrNull()
    }
}
