package com.rai.app.data.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.rai.app.data.ocr.OcrTextExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class VideoVisualAnalysisResult(
    val sampledFrameCount: Int,
    val framesWithTextCount: Int,
    val extractedOcrText: String,
    val visualContextNotes: List<String>,
    val statusDescription: String
)

/**
 * Samples representative keyframes across a video at controlled intervals (max 6 frames)
 * and runs on-device ML Kit OCR to capture on-screen captions, overlays, and banners.
 */
class VideoFrameSampler(
    private val context: Context,
    private val ocrTextExtractor: OcrTextExtractor
) {

    private val appContext = context.applicationContext

    suspend fun sampleAndExtractText(
        videoUri: Uri,
        durationMs: Long?
    ): Result<VideoVisualAnalysisResult> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, videoUri)
            val effectiveDurationMs = durationMs
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: 0L

            val timestampsUs = computeSampleTimestampsUs(effectiveDurationMs)
            val seenLines = linkedSetOf<String>()
            var sampledCount = 0
            var framesWithText = 0

            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()

            for (timeUs in timestampsUs) {
                coroutineContext.ensureActive()
                val rawFrame = runCatching {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull() ?: continue

                sampledCount++
                val scaled = MediaMetadataInspector.scaleDownIfNeeded(rawFrame, MAX_FRAME_DIM)
                if (scaled !== rawFrame) rawFrame.recycle()

                val ocrOutcome = try {
                    ocrTextExtractor.extractTextFromBitmap(scaled)
                } finally {
                    scaled.recycle()
                }

                ocrOutcome.onSuccess { text ->
                    val lines = text.lines().map { it.trim() }.filter { it.length >= 3 }
                    if (lines.isNotEmpty()) {
                        framesWithText++
                        seenLines.addAll(lines)
                    }
                }
            }

            if (sampledCount == 0) {
                return@withContext Result.failure(
                    IllegalStateException("Could not decode any video frames for visual inspection.")
                )
            }

            val combinedOcr = seenLines.joinToString("\n")
            val contextNotes = buildList {
                if (width != null && height != null) {
                    val orientation = if (height > width) "vertical/short-form" else "landscape"
                    add("Video resolution ${width}x${height} ($orientation layout).")
                }
                add("Sampled $sampledCount representative keyframe(s) on-device; on-screen text detected in $framesWithText frame(s).")
                if (combinedOcr.isBlank()) {
                    add("No readable on-screen captions or text overlays were detected in sampled frames.")
                }
            }

            Result.success(
                VideoVisualAnalysisResult(
                    sampledFrameCount = sampledCount,
                    framesWithTextCount = framesWithText,
                    extractedOcrText = combinedOcr,
                    visualContextNotes = contextNotes,
                    statusDescription = "Analyzed $sampledCount sampled frame(s) on-device ($framesWithText with readable text)"
                )
            )
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (ex: Exception) {
            Result.failure(
                IllegalStateException("Video frame sampling failed: ${ex.message ?: "unsupported video codec"}")
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    internal fun computeSampleTimestampsUs(durationMs: Long): List<Long> {
        if (durationMs <= 1_500L) return listOf(0L)
        val ratios = listOf(0.08, 0.25, 0.42, 0.58, 0.75, 0.90)
        return ratios.map { ratio ->
            ((durationMs * ratio).toLong() * 1_000L).coerceAtLeast(0L)
        }.distinct()
    }

    companion object {
        private const val MAX_FRAME_DIM = 960
    }
}
