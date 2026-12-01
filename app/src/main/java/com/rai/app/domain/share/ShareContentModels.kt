package com.rai.app.domain.share

import java.util.UUID

enum class IncomingMediaKind(val label: String) {
    PLAIN_TEXT("Plain Text"),
    URL("URL"),
    IMAGE("Image"),
    AUDIO("Audio"),
    VIDEO("Video"),
    DOCUMENT("Document"),
    MIXED("Mixed Content"),
    UNSUPPORTED("Unsupported Content")
}

enum class MediaAttachmentType {
    IMAGE,
    VIDEO,
    AUDIO,
    DOCUMENT,
    UNSUPPORTED
}

data class SharedMediaItem(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val displayName: String,
    val mimeType: String? = null,
    val attachmentType: MediaAttachmentType,
    val sizeBytes: Long = 0L,
    val durationMs: Long? = null,
    val hasAudioTrack: Boolean = false,
    val hasVideoTrack: Boolean = false,
    val thumbnailUriString: String? = null,
    val loadError: String? = null
)

data class MediaRoutingPlan(
    val detectedKind: IncomingMediaKind,
    val isAccessible: Boolean,
    val hasLocalMedia: Boolean,
    val hasRemoteUrls: Boolean,
    val socialMediaUrls: List<String> = emptyList(),
    val requiresAudioExtraction: Boolean,
    val requiresTranscription: Boolean,
    val requiresOcr: Boolean,
    val requiresFrameSampling: Boolean
)

data class PendingSharePayload(
    val shareId: String = UUID.randomUUID().toString(),
    val text: String = "",
    val manualTranscriptOrContext: String = "",
    val extractedUrls: List<String> = emptyList(),
    val mediaItems: List<SharedMediaItem> = emptyList(),
    val warningMessage: String? = null,
    val isEmptyOrUnsupported: Boolean = false
) {
    val images: List<SharedMediaItem>
        get() = mediaItems.filter { it.attachmentType == MediaAttachmentType.IMAGE }

    val videos: List<SharedMediaItem>
        get() = mediaItems.filter { it.attachmentType == MediaAttachmentType.VIDEO }

    val audios: List<SharedMediaItem>
        get() = mediaItems.filter { it.attachmentType == MediaAttachmentType.AUDIO }

    val hasAnalyzableImages: Boolean
        get() = images.any { it.loadError == null }

    val hasAnalyzableVideos: Boolean
        get() = videos.any { it.loadError == null }

    val hasAnalyzableAudios: Boolean
        get() = audios.any { it.loadError == null }

    val hasAnalyzableContent: Boolean
        get() = text.isNotBlank() ||
            manualTranscriptOrContext.isNotBlank() ||
            extractedUrls.isNotEmpty() ||
            hasAnalyzableImages ||
            hasAnalyzableVideos ||
            hasAnalyzableAudios

    fun buildRoutingPlan(): MediaRoutingPlan {
        val validMedia = mediaItems.filter { it.loadError == null }
        val hasText = text.isNotBlank() || manualTranscriptOrContext.isNotBlank()
        val hasUrls = extractedUrls.isNotEmpty()
        val socialUrls = extractedUrls.filter { ShareContentParser.detectSocialPlatform(it) != null }
        val hasImg = validMedia.any { it.attachmentType == MediaAttachmentType.IMAGE }
        val hasVid = validMedia.any { it.attachmentType == MediaAttachmentType.VIDEO }
        val hasAud = validMedia.any { it.attachmentType == MediaAttachmentType.AUDIO }
        val hasDoc = validMedia.any { it.attachmentType == MediaAttachmentType.DOCUMENT }

        val modalityCount = listOf(hasText || hasUrls, hasImg, hasVid, hasAud, hasDoc).count { it }
        val kind = when {
            isEmptyOrUnsupported || (!hasAnalyzableContent && mediaItems.all { it.attachmentType == MediaAttachmentType.UNSUPPORTED }) ->
                IncomingMediaKind.UNSUPPORTED
            modalityCount > 1 -> IncomingMediaKind.MIXED
            hasVid -> IncomingMediaKind.VIDEO
            hasAud -> IncomingMediaKind.AUDIO
            hasImg -> IncomingMediaKind.IMAGE
            hasDoc -> IncomingMediaKind.DOCUMENT
            hasUrls && text.trim().equals(extractedUrls.first(), ignoreCase = true) && extractedUrls.size == 1 ->
                IncomingMediaKind.URL
            hasText || hasUrls -> IncomingMediaKind.PLAIN_TEXT
            else -> IncomingMediaKind.UNSUPPORTED
        }

        val accessible = hasText || hasUrls || validMedia.isNotEmpty()
        return MediaRoutingPlan(
            detectedKind = kind,
            isAccessible = accessible,
            hasLocalMedia = validMedia.isNotEmpty(),
            hasRemoteUrls = hasUrls,
            socialMediaUrls = socialUrls,
            requiresAudioExtraction = validMedia.any { it.attachmentType == MediaAttachmentType.VIDEO && it.hasAudioTrack },
            requiresTranscription = hasAud || validMedia.any { it.attachmentType == MediaAttachmentType.VIDEO && it.hasAudioTrack },
            requiresOcr = hasImg || hasVid,
            requiresFrameSampling = hasVid
        )
    }
}

/**
 * Pure Kotlin helpers for URL extraction, social platform awareness, text normalization, and MIME detection.
 */
object ShareContentParser {

    const val MAX_SHARED_TEXT_CHARS = 20_000

    private val URL_REGEX = Regex(
        """\b((?:https?://|www\.)[^\s<>"{}|\\^`\[\]]+)""",
        RegexOption.IGNORE_CASE
    )

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif")
    private val VIDEO_EXTENSIONS = setOf("mp4", "m4v", "mov", "3gp", "webm", "mkv", "avi")
    private val AUDIO_EXTENSIONS = setOf("mp3", "wav", "m4a", "aac", "ogg", "opus", "flac", "amr")
    private val DOCUMENT_EXTENSIONS = setOf("pdf", "txt", "csv", "doc", "docx", "rtf")

    private val SOCIAL_HOST_MAP = listOf(
        "youtube.com" to "YouTube",
        "youtu.be" to "YouTube",
        "instagram.com" to "Instagram",
        "facebook.com" to "Facebook",
        "fb.watch" to "Facebook",
        "x.com" to "X (Twitter)",
        "twitter.com" to "X (Twitter)",
        "tiktok.com" to "TikTok",
        "t.me" to "Telegram",
        "telegram.me" to "Telegram",
        "reddit.com" to "Reddit",
        "linkedin.com" to "LinkedIn"
    )

    fun detectSocialPlatform(rawUrl: String): String? {
        val lower = rawUrl.trim().lowercase()
        val afterScheme = lower.substringAfter("://").substringBefore("/").substringBefore("?")
        return SOCIAL_HOST_MAP.firstOrNull { (domain, _) ->
            afterScheme == domain || afterScheme.endsWith(".$domain")
        }?.second
    }

    fun normalizeSharedText(rawText: String?, rawSubject: String? = null): String {
        val main = rawText?.trim().orEmpty()
        val subject = rawSubject?.trim().orEmpty()
        val combined = when {
            main.isEmpty() && subject.isEmpty() -> ""
            subject.isEmpty() -> main
            main.isEmpty() -> subject
            main.contains(subject, ignoreCase = true) -> main
            else -> "$subject\n$main"
        }
        return if (combined.length > MAX_SHARED_TEXT_CHARS) {
            combined.substring(0, MAX_SHARED_TEXT_CHARS)
        } else {
            combined
        }
    }

    fun extractUrls(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return URL_REGEX.findAll(text)
            .map { match ->
                match.value.trimEnd('.', ',', ';', ')', ']', '!', '?')
            }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    fun stripBasicHtml(html: String): String {
        return html
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    fun classifyAttachmentType(mimeType: String?, fileNameOrUri: String? = null): MediaAttachmentType {
        val lowerMime = mimeType?.lowercase()?.trim().orEmpty()
        when {
            lowerMime.startsWith("image/") -> return MediaAttachmentType.IMAGE
            lowerMime.startsWith("video/") -> return MediaAttachmentType.VIDEO
            lowerMime.startsWith("audio/") -> return MediaAttachmentType.AUDIO
            lowerMime == "application/pdf" || lowerMime.startsWith("text/csv") ||
                lowerMime.contains("document") || lowerMime == "text/rtf" -> return MediaAttachmentType.DOCUMENT
        }

        val ext = fileNameOrUri
            ?.substringBefore('?')
            ?.substringBefore('#')
            ?.substringAfterLast('.', "")
            ?.lowercase()
            .orEmpty()

        return when {
            ext in IMAGE_EXTENSIONS -> MediaAttachmentType.IMAGE
            ext in VIDEO_EXTENSIONS -> MediaAttachmentType.VIDEO
            ext in AUDIO_EXTENSIONS -> MediaAttachmentType.AUDIO
            ext in DOCUMENT_EXTENSIONS -> MediaAttachmentType.DOCUMENT
            else -> MediaAttachmentType.UNSUPPORTED
        }
    }

    fun isSupportedImageMime(mimeType: String?, fileNameOrUri: String? = null): Boolean {
        return classifyAttachmentType(mimeType, fileNameOrUri) == MediaAttachmentType.IMAGE
    }
}
