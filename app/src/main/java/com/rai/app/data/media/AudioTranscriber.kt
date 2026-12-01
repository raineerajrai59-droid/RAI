package com.rai.app.data.media

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.rai.app.data.ai.ExternalLlmProvider
import com.rai.app.data.preferences.ExternalAiProviderType
import com.rai.app.data.preferences.UserPreferences
import com.rai.app.data.security.ApiKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume

sealed class TranscriptionOutcome {
    data class Success(
        val transcript: String,
        val providerLabel: String
    ) : TranscriptionOutcome()

    data class Unavailable(val reason: String) : TranscriptionOutcome()
    data class Failed(val reason: String) : TranscriptionOutcome()
}

interface AudioTranscriptionProvider {
    suspend fun transcribe(
        audioUri: Uri?,
        audioFile: File?,
        mimeType: String,
        allowExternalUpload: Boolean
    ): TranscriptionOutcome
}

/**
 * Transcribes imported audio files or extracted video audio tracks using an optional
 * user-consented external AI transcription endpoint (OpenAI Whisper or Google Gemini).
 *
 * Privacy & honesty guarantees:
 * - Never pretends Android's live-mic SpeechRecognizer can transcribe arbitrary audio files.
 * - Never invents transcripts when transcription is unavailable offline.
 * - Never uploads audio without explicit user opt-in & consent.
 * - Never logs raw audio bytes or API keys.
 */
class ExternalAudioTranscriptionProvider(
    private val context: Context,
    private val preferencesProvider: suspend () -> UserPreferences,
    private val apiKeyStore: ApiKeyStore,
    private val okHttpClient: OkHttpClient = ExternalLlmProvider.defaultClient()
) : AudioTranscriptionProvider {

    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun transcribe(
        audioUri: Uri?,
        audioFile: File?,
        mimeType: String,
        allowExternalUpload: Boolean
    ): TranscriptionOutcome = withContext(Dispatchers.IO) {
        if (!allowExternalUpload) {
            return@withContext TranscriptionOutcome.Unavailable(
                "On-device arbitrary audio-file transcription is not bundled offline. Enable External AI consent to transcribe audio, or paste/edit captions manually."
            )
        }

        val prefs = preferencesProvider()
        if (!prefs.externalAiEnabled || !prefs.externalAiConsentGiven) {
            return@withContext TranscriptionOutcome.Unavailable(
                "External AI transcription requires enabling External AI with consent in Settings."
            )
        }

        val apiKey = apiKeyStore.getApiKey()?.trim()
        if (apiKey.isNullOrEmpty()) {
            return@withContext TranscriptionOutcome.Unavailable(
                "No external AI API key is configured for audio transcription."
            )
        }

        val bytes = readAudioBytesBounded(audioUri, audioFile)
            ?: return@withContext TranscriptionOutcome.Failed("Could not read audio bytes or file exceeds 18 MB limit.")

        if (bytes.isEmpty()) {
            return@withContext TranscriptionOutcome.Failed("Audio file was empty.")
        }

        val cleanMime = normalizeAudioMime(mimeType, audioFile?.name)
        val request = buildTranscriptionRequest(prefs, apiKey, bytes, cleanMime, audioFile?.name ?: "audio.m4a")
            ?: return@withContext TranscriptionOutcome.Failed("Invalid external transcription endpoint URL.")

        val call = okHttpClient.newCall(request)
        val responseResult = executeCancellable(call)
        val response = responseResult.getOrElse { err ->
            return@withContext TranscriptionOutcome.Failed(err.message ?: "Network error during audio transcription.")
        }

        response.use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            when (resp.code) {
                in 200..299 -> Unit
                401, 403 -> return@withContext TranscriptionOutcome.Failed("Transcription authentication failed (HTTP ${resp.code}).")
                429 -> return@withContext TranscriptionOutcome.Failed("Transcription quota or rate limit exceeded (HTTP 429).")
                else -> return@withContext TranscriptionOutcome.Failed("Transcription provider returned HTTP ${resp.code}.")
            }

            val transcript = parseTranscript(prefs.externalAiProvider, rawBody)?.trim()
            if (transcript.isNullOrEmpty()) {
                TranscriptionOutcome.Unavailable("No spoken words were detected in the audio.")
            } else {
                TranscriptionOutcome.Success(
                    transcript = transcript,
                    providerLabel = "${prefs.externalAiProvider.displayName} Audio Transcription"
                )
            }
        }
    }

    private suspend fun executeCancellable(call: Call): Result<Response> =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resume(Result.failure(e))
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    if (continuation.isActive) {
                        continuation.resume(Result.success(response))
                    } else {
                        response.close()
                    }
                }
            })
        }

    private fun readAudioBytesBounded(audioUri: Uri?, audioFile: File?): ByteArray? {
        return runCatching {
            val stream = when {
                audioFile != null && audioFile.exists() -> audioFile.inputStream()
                audioUri != null -> appContext.contentResolver.openInputStream(audioUri)
                else -> null
            } ?: return null

            stream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_AUDIO_UPLOAD_BYTES) return null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

    private fun buildTranscriptionRequest(
        prefs: UserPreferences,
        apiKey: String,
        bytes: ByteArray,
        mimeType: String,
        fileName: String
    ): Request? {
        return when (prefs.externalAiProvider) {
            ExternalAiProviderType.OPENAI_COMPATIBLE -> {
                val base = prefs.externalAiEndpoint
                    .replace("/chat/completions", "/audio/transcriptions")
                val url = if (base.endsWith("/audio/transcriptions")) {
                    base
                } else {
                    "https://api.openai.com/v1/audio/transcriptions"
                }

                val multipart = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart(
                        "file",
                        fileName,
                        bytes.toRequestBody(mimeType.toMediaType())
                    )
                    .addFormDataPart("model", "whisper-1")
                    .build()

                runCatching {
                    Request.Builder()
                        .url(url)
                        .addHeader("Authorization", "Bearer $apiKey")
                        .post(multipart)
                        .build()
                }.getOrNull()
            }

            ExternalAiProviderType.GEMINI -> {
                val base = prefs.externalAiEndpoint.trimEnd('/')
                val url = if (base.contains(":generateContent")) {
                    base
                } else {
                    "$base/${prefs.externalAiModel}:generateContent"
                }
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val payload = buildJsonObject {
                    put("contents", buildJsonArray {
                        add(buildJsonObject {
                            put("parts", buildJsonArray {
                                add(buildJsonObject {
                                    put("text", JsonPrimitive("Transcribe the spoken audio accurately word-for-word. Return only the plain transcript text with no commentary."))
                                })
                                add(buildJsonObject {
                                    put("inline_data", buildJsonObject {
                                        put("mime_type", JsonPrimitive(mimeType))
                                        put("data", JsonPrimitive(encoded))
                                    })
                                })
                            })
                        })
                    })
                }.toString()

                runCatching {
                    Request.Builder()
                        .url(url)
                        .addHeader("x-goog-api-key", apiKey)
                        .addHeader("Content-Type", "application/json")
                        .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build()
                }.getOrNull()
            }
        }
    }

    private fun parseTranscript(provider: ExternalAiProviderType, rawBody: String): String? {
        return runCatching {
            val root = json.parseToJsonElement(rawBody).jsonObject
            when (provider) {
                ExternalAiProviderType.OPENAI_COMPATIBLE ->
                    root["text"]?.jsonPrimitive?.content
                ExternalAiProviderType.GEMINI ->
                    root["candidates"]?.jsonArray
                        ?.firstOrNull()?.jsonObject
                        ?.get("content")?.jsonObject
                        ?.get("parts")?.jsonArray
                        ?.firstOrNull()?.jsonObject
                        ?.get("text")?.jsonPrimitive?.content
            }
        }.getOrNull()
    }

    private fun normalizeAudioMime(rawMime: String, fileName: String?): String {
        val lower = rawMime.lowercase()
        if (lower.startsWith("audio/") && !lower.contains("mp4a")) return lower
        val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return when (ext) {
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "ogg", "opus" -> "audio/ogg"
            "aac" -> "audio/aac"
            else -> "audio/mp4"
        }
    }

    companion object {
        private const val MAX_AUDIO_UPLOAD_BYTES = 18 * 1024 * 1024
    }
}
