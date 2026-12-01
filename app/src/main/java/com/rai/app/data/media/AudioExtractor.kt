package com.rai.app.data.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID

data class ExtractedAudioResult(
    val audioFile: File,
    val mimeType: String,
    val isTemporaryFile: Boolean
)

/**
 * Extracts the audio track from a shared video into an M4A container using Android MediaExtractor + MediaMuxer.
 * Supports cancellation and avoids unnecessary heavy native dependencies.
 */
class AudioExtractor(private val context: Context) {

    private val appContext = context.applicationContext

    suspend fun extractAudioTrack(videoUri: Uri): Result<ExtractedAudioResult> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var outFile: File? = null

        try {
            extractor.setDataSource(appContext, videoUri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            var audioMime = ""

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    audioMime = mime
                    break
                }
            }

            if (audioTrackIndex == -1 || audioFormat == null) {
                return@withContext Result.failure(
                    IllegalStateException("This video contains no audio track.")
                )
            }

            // MediaMuxer MPEG_4 container supports AAC ('audio/mp4a-latm') cleanly across API 26+
            if (!audioMime.equals("audio/mp4a-latm", ignoreCase = true)) {
                return@withContext Result.failure(
                    IllegalStateException("Video audio codec '$audioMime' cannot be remuxed to M4A directly on-device.")
                )
            }

            val dir = File(appContext.cacheDir, TEMP_AUDIO_DIR).apply { mkdirs() }
            val dest = File(dir, "audio_${UUID.randomUUID()}.m4a")
            outFile = dest

            extractor.selectTrack(audioTrackIndex)
            muxer = MediaMuxer(dest.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrackIdx = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(BUFFER_SIZE_BYTES)
            val bufferInfo = MediaCodec.BufferInfo()
            var totalBytesWritten = 0L

            while (true) {
                coroutineContext.ensureActive()
                bufferInfo.offset = 0
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                totalBytesWritten += sampleSize
                if (totalBytesWritten > MAX_EXTRACTED_AUDIO_BYTES) {
                    return@withContext Result.failure(
                        IllegalStateException("Extracted audio exceeds 20 MB processing limit.")
                    )
                }

                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = extractor.sampleTime
                bufferInfo.flags = extractor.sampleFlags
                muxer.writeSampleData(muxTrackIdx, buffer, bufferInfo)
                extractor.advance()
            }

            if (totalBytesWritten == 0L) {
                return@withContext Result.failure(IllegalStateException("Audio track contained no readable samples."))
            }

            Result.success(
                ExtractedAudioResult(
                    audioFile = dest,
                    mimeType = "audio/mp4",
                    isTemporaryFile = true
                )
            )
        } catch (ce: kotlinx.coroutines.CancellationException) {
            outFile?.delete()
            throw ce
        } catch (ex: Exception) {
            outFile?.delete()
            Result.failure(
                IllegalStateException("Audio extraction failed: ${ex.message ?: "unable to demux audio track"}")
            )
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    companion object {
        private const val TEMP_AUDIO_DIR = "shared_imports"
        private const val BUFFER_SIZE_BYTES = 256 * 1024
        private const val MAX_EXTRACTED_AUDIO_BYTES = 20L * 1024L * 1024L
    }
}
