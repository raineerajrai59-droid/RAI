package com.rai.app.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

data class InspectedMediaMetadata(
    val durationMs: Long?,
    val width: Int?,
    val height: Int?,
    val mimeType: String?,
    val hasVideoTrack: Boolean,
    val hasAudioTrack: Boolean,
    val audioMimeType: String?,
    val thumbnailUriString: String?
)

/**
 * Inspects local video and audio files using Android's MediaMetadataRetriever and MediaExtractor.
 * Never makes network calls or crashes on corrupted streams.
 */
open class MediaMetadataInspector(private val context: Context) {

    private val appContext = context.applicationContext

    open suspend fun inspect(
        uri: Uri,
        isVideo: Boolean,
        saveThumbnail: Boolean = true
    ): Result<InspectedMediaMetadata> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        try {
            retriever.setDataSource(appContext, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            val hasAudioMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            val hasVideoMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)

            var hasVideoTrack = hasVideoMeta.equals("yes", ignoreCase = true) || (width != null && width > 0)
            var hasAudioTrack = hasAudioMeta.equals("yes", ignoreCase = true)
            var audioMime: String? = null

            runCatching {
                extractor.setDataSource(appContext, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val trackMime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (trackMime.startsWith("video/")) {
                        hasVideoTrack = true
                    } else if (trackMime.startsWith("audio/")) {
                        hasAudioTrack = true
                        if (audioMime == null) audioMime = trackMime
                    }
                }
            }

            if (isVideo && !hasVideoTrack && !hasAudioTrack && durationMs == null) {
                return@withContext Result.failure(
                    IllegalStateException("Media file appears empty, corrupted, or uses an unsupported container.")
                )
            }
            if (!isVideo && !hasAudioTrack && durationMs == null) {
                return@withContext Result.failure(
                    IllegalStateException("Audio file appears empty, corrupted, or uses an unsupported format.")
                )
            }

            var thumbUri: String? = null
            if (isVideo && saveThumbnail && hasVideoTrack) {
                val frame = runCatching {
                    retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
                if (frame != null) {
                    thumbUri = savePreviewThumbnail(frame)
                    frame.recycle()
                }
            }

            Result.success(
                InspectedMediaMetadata(
                    durationMs = durationMs,
                    width = width,
                    height = height,
                    mimeType = mimeType,
                    hasVideoTrack = hasVideoTrack,
                    hasAudioTrack = hasAudioTrack,
                    audioMimeType = audioMime,
                    thumbnailUriString = thumbUri
                )
            )
        } catch (ex: Exception) {
            Result.failure(
                IllegalStateException("Unable to read media metadata: ${ex.message ?: "corrupted or unsupported file"}")
            )
        } finally {
            runCatching { retriever.release() }
            runCatching { extractor.release() }
        }
    }

    private fun savePreviewThumbnail(bitmap: Bitmap): String? {
        return runCatching {
            val dir = File(appContext.cacheDir, THUMB_CACHE_DIR).apply { mkdirs() }
            val outFile = File(dir, "thumb_${UUID.randomUUID()}.jpg")
            val scaled = scaleDownIfNeeded(bitmap, 640)
            FileOutputStream(outFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            if (scaled !== bitmap) scaled.recycle()
            Uri.fromFile(outFile).toString()
        }.getOrNull()
    }

    companion object {
        private const val THUMB_CACHE_DIR = "shared_imports"

        fun formatDuration(durationMs: Long?): String? {
            if (durationMs == null || durationMs <= 0L) return null
            val totalSec = durationMs / 1000L
            val mins = totalSec / 60L
            val secs = totalSec % 60L
            return String.format(Locale.US, "%d:%02d", mins, secs)
        }

        internal fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= maxDim && h <= maxDim) return bitmap
            val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
            val targetW = (w * ratio).toInt().coerceAtLeast(1)
            val targetH = (h * ratio).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        }
    }
}
