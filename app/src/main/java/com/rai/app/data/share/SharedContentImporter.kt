package com.rai.app.data.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat
import com.rai.app.data.media.MediaMetadataInspector
import com.rai.app.domain.share.MediaAttachmentType
import com.rai.app.domain.share.PendingSharePayload
import com.rai.app.domain.share.ShareContentParser
import com.rai.app.domain.share.SharedMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Safely imports shared text, URLs, images, videos, and audio content:// URIs from ACTION_SEND / ACTION_SEND_MULTIPLE.
 * Copies temporary content:// streams into app-private cacheDir so temporary URI permissions
 * cannot expire mid-review or during configuration changes.
 */
class SharedContentImporter(
    private val context: Context,
    private val mediaMetadataInspector: MediaMetadataInspector = MediaMetadataInspector(context)
) {

    private val appContext = context.applicationContext
    private val cacheRoot: File
        get() = File(appContext.cacheDir, CACHE_FOLDER_NAME).apply { mkdirs() }

    suspend fun importFromIntent(intent: Intent?): PendingSharePayload? = withContext(Dispatchers.IO) {
        if (intent == null) return@withContext null
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) {
            return@withContext null
        }

        // Replace prior temporary cached share files before importing the new share
        clearCachedImports()

        val rawSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
        val rawExtraText = intent.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            ?: intent.getStringExtra(Intent.EXTRA_HTML_TEXT)?.let { ShareContentParser.stripBasicHtml(it) }
            ?: extractTextFromClipData(intent.clipData)

        val normalizedText = ShareContentParser.normalizeSharedText(rawExtraText, rawSubject)
        val extractedUrls = ShareContentParser.extractUrls(normalizedText)

        val incomingUris = collectIncomingUris(intent)
        val mediaItems = mutableListOf<SharedMediaItem>()
        var unsupportedCount = 0
        var documentCount = 0

        val boundedUris = incomingUris.take(MAX_SHARED_MEDIA)
        val truncatedCount = (incomingUris.size - boundedUris.size).coerceAtLeast(0)

        for (uri in boundedUris) {
            val resolvedMime = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
            val effectiveMime = resolvedMime ?: intent.type?.takeIf {
                it.startsWith("image/", ignoreCase = true) ||
                    it.startsWith("video/", ignoreCase = true) ||
                    it.startsWith("audio/", ignoreCase = true)
            }
            val displayName = queryDisplayName(uri) ?: "Shared item"
            val attachmentType = ShareContentParser.classifyAttachmentType(
                effectiveMime,
                displayName.ifBlank { uri.toString() }
            )

            when (attachmentType) {
                MediaAttachmentType.IMAGE -> {
                    mediaItems += copyMediaToPrivateCache(
                        sourceUri = uri,
                        displayName = displayName,
                        mimeType = effectiveMime,
                        attachmentType = MediaAttachmentType.IMAGE,
                        maxBytes = MAX_IMAGE_BYTES
                    )
                }

                MediaAttachmentType.VIDEO -> {
                    val cached = copyMediaToPrivateCache(
                        sourceUri = uri,
                        displayName = displayName,
                        mimeType = effectiveMime,
                        attachmentType = MediaAttachmentType.VIDEO,
                        maxBytes = MAX_AV_BYTES
                    )
                    mediaItems += enrichWithAvMetadata(cached, isVideo = true)
                }

                MediaAttachmentType.AUDIO -> {
                    val cached = copyMediaToPrivateCache(
                        sourceUri = uri,
                        displayName = displayName,
                        mimeType = effectiveMime,
                        attachmentType = MediaAttachmentType.AUDIO,
                        maxBytes = MAX_AV_BYTES
                    )
                    mediaItems += enrichWithAvMetadata(cached, isVideo = false)
                }

                MediaAttachmentType.DOCUMENT -> {
                    documentCount++
                }

                MediaAttachmentType.UNSUPPORTED -> {
                    unsupportedCount++
                }
            }
        }

        val warnings = mutableListOf<String>()
        if (documentCount > 0) {
            warnings += "$documentCount document attachment(s) detected. Document text extraction is not supported directly—copy and paste key text instead."
        }
        if (unsupportedCount > 0) {
            warnings += "$unsupportedCount unsupported attachment(s) skipped (RAI supports text, links, images, video, and audio)."
        }
        if (truncatedCount > 0) {
            warnings += "Only the first $MAX_SHARED_MEDIA shared media items were loaded."
        }
        if (normalizedText.length >= ShareContentParser.MAX_SHARED_TEXT_CHARS) {
            warnings += "Shared text was truncated to ${ShareContentParser.MAX_SHARED_TEXT_CHARS} characters for safe processing."
        }

        val isEmpty = normalizedText.isBlank() && mediaItems.isEmpty()
        if (isEmpty && warnings.isEmpty()) {
            warnings += "No supported text, link, image, audio, or video content was provided by the source app."
        }

        PendingSharePayload(
            text = normalizedText,
            extractedUrls = extractedUrls,
            mediaItems = mediaItems,
            warningMessage = warnings.takeIf { it.isNotEmpty() }?.joinToString(" "),
            isEmptyOrUnsupported = isEmpty
        )
    }

    fun clearCachedImports() {
        runCatching {
            val dir = File(appContext.cacheDir, CACHE_FOLDER_NAME)
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    fun deleteCachedMedia(item: SharedMediaItem) {
        deleteFileIfCached(item.uriString)
        item.thumbnailUriString?.let { deleteFileIfCached(it) }
    }

    private fun deleteFileIfCached(uriString: String) {
        runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                val path = uri.path ?: return
                val target = File(path)
                if (target.parentFile?.name == CACHE_FOLDER_NAME) {
                    target.delete()
                }
            }
        }
    }

    private suspend fun enrichWithAvMetadata(item: SharedMediaItem, isVideo: Boolean): SharedMediaItem {
        if (item.loadError != null) return item
        val inspected = mediaMetadataInspector.inspect(
            uri = Uri.parse(item.uriString),
            isVideo = isVideo,
            saveThumbnail = isVideo
        )
        return inspected.fold(
            onSuccess = { meta ->
                item.copy(
                    mimeType = meta.mimeType ?: item.mimeType,
                    durationMs = meta.durationMs,
                    hasAudioTrack = meta.hasAudioTrack,
                    hasVideoTrack = meta.hasVideoTrack,
                    thumbnailUriString = meta.thumbnailUriString
                )
            },
            onFailure = { err ->
                item.copy(loadError = err.message ?: "Unable to read media metadata.")
            }
        )
    }

    private fun collectIncomingUris(intent: Intent): List<Uri> {
        val result = LinkedHashSet<Uri>()

        if (intent.action == Intent.ACTION_SEND) {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
                result += it
            }
        } else if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { list ->
                result.addAll(list)
            }
        }

        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i).uri?.let { result += it }
            }
        }

        if (result.isEmpty()) {
            intent.data?.takeIf { it.scheme == "content" || it.scheme == "file" }?.let {
                result += it
            }
        }

        return result.toList()
    }

    private fun extractTextFromClipData(clipData: ClipData?): String? {
        if (clipData == null) return null
        val parts = mutableListOf<String>()
        for (i in 0 until clipData.itemCount) {
            val text = clipData.getItemAt(i).text?.toString()?.trim()
            if (!text.isNullOrEmpty()) parts += text
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }

    private fun copyMediaToPrivateCache(
        sourceUri: Uri,
        displayName: String,
        mimeType: String?,
        attachmentType: MediaAttachmentType,
        maxBytes: Long
    ): SharedMediaItem {
        val ext = guessExtension(attachmentType, mimeType, displayName)
        return try {
            val destFile = File(cacheRoot, "share_${UUID.randomUUID()}.$ext")
            var totalBytes = 0L
            val input = appContext.contentResolver.openInputStream(sourceUri)
                ?: return SharedMediaItem(
                    uriString = sourceUri.toString(),
                    displayName = displayName,
                    mimeType = mimeType,
                    attachmentType = attachmentType,
                    loadError = "Unable to open shared media stream."
                )

            input.use { stream ->
                FileOutputStream(destFile).use { out ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > maxBytes) {
                            destFile.delete()
                            val limitMb = maxBytes / (1024L * 1024L)
                            return SharedMediaItem(
                                uriString = sourceUri.toString(),
                                displayName = displayName,
                                mimeType = mimeType,
                                attachmentType = attachmentType,
                                loadError = "File exceeds ${limitMb} MB size limit."
                            )
                        }
                        out.write(buffer, 0, read)
                    }
                }
            }

            if (totalBytes == 0L) {
                destFile.delete()
                return SharedMediaItem(
                    uriString = sourceUri.toString(),
                    displayName = displayName,
                    mimeType = mimeType,
                    attachmentType = attachmentType,
                    loadError = "Shared media file was empty."
                )
            }

            SharedMediaItem(
                uriString = Uri.fromFile(destFile).toString(),
                displayName = displayName,
                mimeType = mimeType,
                attachmentType = attachmentType,
                sizeBytes = totalBytes
            )
        } catch (_: SecurityException) {
            SharedMediaItem(
                uriString = sourceUri.toString(),
                displayName = displayName,
                mimeType = mimeType,
                attachmentType = attachmentType,
                loadError = "Permission to read this shared file was denied or revoked."
            )
        } catch (ex: Exception) {
            SharedMediaItem(
                uriString = sourceUri.toString(),
                displayName = displayName,
                mimeType = mimeType,
                attachmentType = attachmentType,
                loadError = ex.message ?: "Could not load shared file."
            )
        }
    }

    private fun guessExtension(
        type: MediaAttachmentType,
        mimeType: String?,
        displayName: String
    ): String {
        val fromName = displayName.substringAfterLast('.', "").lowercase()
        if (fromName.length in 2..5 && fromName.all { it.isLetterOrDigit() }) return fromName
        val sub = mimeType?.substringAfter('/', "")?.substringBefore(';')?.lowercase().orEmpty()
        return when {
            sub == "mpeg" -> "mp3"
            sub == "mp4" && type == MediaAttachmentType.AUDIO -> "m4a"
            sub.isNotBlank() && sub != "*" -> sub
            type == MediaAttachmentType.VIDEO -> "mp4"
            type == MediaAttachmentType.AUDIO -> "m4a"
            else -> "img"
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull() ?: uri.lastPathSegment
    }

    companion object {
        private const val CACHE_FOLDER_NAME = "shared_imports"
        private const val MAX_SHARED_MEDIA = 10
        private const val MAX_IMAGE_BYTES = 15L * 1024L * 1024L
        private const val MAX_AV_BYTES = 100L * 1024L * 1024L
    }
}
