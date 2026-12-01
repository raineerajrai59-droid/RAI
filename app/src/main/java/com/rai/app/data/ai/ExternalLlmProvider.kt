package com.rai.app.data.ai

import com.rai.app.data.preferences.ExternalAiProviderType
import com.rai.app.data.preferences.UserPreferences
import com.rai.app.data.security.ApiKeyStore
import com.rai.app.domain.model.AnalysisResult
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.MediaProcessingSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Optional HTTPS-only external LLM client supporting OpenAI-compatible and Gemini APIs.
 * - Never sends data unless user explicitly enables & consents.
 * - Never logs raw user content or API keys.
 * - Rejects non-HTTPS endpoints and private/loopback addresses.
 * - Enforces timeouts, handles 401/403/429/5xx, and validates JSON against LlmSchemaValidator.
 */
class ExternalLlmProvider(
    private val preferencesProvider: suspend () -> UserPreferences,
    private val apiKeyStore: ApiKeyStore,
    private val validator: LlmSchemaValidator = LlmSchemaValidator(),
    private val okHttpClient: OkHttpClient = defaultClient()
) : AiAnalysisProvider {

    override val providerId: String = "external_llm"
    override val displayName: String = "External AI Provider"
    override val requiresNetwork: Boolean = true

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun analyze(
        content: String,
        analysisType: AnalysisType,
        sourceLabel: String?,
        mediaSummary: MediaProcessingSummary?
    ): Result<AnalysisResult> = withContext(Dispatchers.IO) {
        val prefs = preferencesProvider()
        if (!prefs.externalAiEnabled || !prefs.externalAiConsentGiven) {
            return@withContext Result.failure(
                IllegalStateException("External AI analysis is disabled or lacks explicit user consent.")
            )
        }

        val apiKey = apiKeyStore.getApiKey()?.trim()
        if (apiKey.isNullOrEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("No external AI API key is configured.")
            )
        }

        val endpointError = validateHttpsEndpoint(prefs.externalAiEndpoint)
        if (endpointError != null) {
            return@withContext Result.failure(IllegalArgumentException(endpointError))
        }

        val trimmedContent = content.trim().take(MAX_EXTERNAL_PAYLOAD_CHARS)
        val request = buildHttpRequest(prefs, apiKey, trimmedContent)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid external API endpoint URL."))

        val response = try {
            okHttpClient.newCall(request).execute()
        } catch (_: SocketTimeoutException) {
            return@withContext Result.failure(IOException("External AI request timed out. Falling back safely."))
        } catch (io: IOException) {
            return@withContext Result.failure(IOException("Network unavailable or request failed: ${io.message}"))
        }

        response.use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            when (resp.code) {
                in 200..299 -> Unit
                401, 403 -> return@withContext Result.failure(SecurityException("External AI authentication failed (HTTP ${resp.code}). Check your API key."))
                429 -> return@withContext Result.failure(IOException("External AI rate limit or quota exceeded (HTTP 429)."))
                else -> return@withContext Result.failure(IOException("External AI returned HTTP ${resp.code}."))
            }

            val assistantText = extractAssistantContent(prefs.externalAiProvider, rawBody)
                ?: return@withContext Result.failure(IllegalStateException("Could not extract structured output from external AI response."))

            validator.parseAndValidate(
                rawJsonText = assistantText,
                originalContent = trimmedContent,
                analysisType = analysisType,
                providerDescription = "${prefs.externalAiProvider.displayName} (${prefs.externalAiModel})",
                sourceLabel = sourceLabel,
                mediaSummary = mediaSummary
            )
        }
    }

    internal fun validateHttpsEndpoint(endpoint: String): String? {
        val uri = runCatching { URI(endpoint.trim()) }.getOrNull()
            ?: return "Malformed external AI endpoint URL."
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return "External AI endpoint must use HTTPS."
        }
        val host = uri.host?.lowercase() ?: return "External AI endpoint is missing a host."
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.endsWith(".local")) {
            return "Local or loopback endpoints are blocked."
        }
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
        if (addr != null && (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress)) {
            return "Private or internal network endpoints are not permitted."
        }
        return null
    }

    private fun buildHttpRequest(
        prefs: UserPreferences,
        apiKey: String,
        content: String
    ): Request? {
        val mediaType = "application/json; charset=utf-8".toMediaType()
        return when (prefs.externalAiProvider) {
            ExternalAiProviderType.OPENAI_COMPATIBLE -> {
                val payload = buildJsonObject {
                    put("model", JsonPrimitive(prefs.externalAiModel))
                    put("temperature", JsonPrimitive(0.1))
                    put("max_tokens", JsonPrimitive(900))
                    put("response_format", buildJsonObject { put("type", JsonPrimitive("json_object")) })
                    put("messages", buildJsonArray {
                        add(buildJsonObject {
                            put("role", JsonPrimitive("system"))
                            put("content", JsonPrimitive(SYSTEM_PROMPT))
                        })
                        add(buildJsonObject {
                            put("role", JsonPrimitive("user"))
                            put("content", JsonPrimitive("Analyze this text for potential influence signals:\n\n$content"))
                        })
                    })
                }.toString()

                runCatching {
                    Request.Builder()
                        .url(prefs.externalAiEndpoint)
                        .addHeader("Authorization", "Bearer $apiKey")
                        .addHeader("Content-Type", "application/json")
                        .post(payload.toRequestBody(mediaType))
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

                val payload = buildJsonObject {
                    put("systemInstruction", buildJsonObject {
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", JsonPrimitive(SYSTEM_PROMPT)) })
                        })
                    })
                    put("contents", buildJsonArray {
                        add(buildJsonObject {
                            put("parts", buildJsonArray {
                                add(buildJsonObject {
                                    put("text", JsonPrimitive("Analyze this text for potential influence signals:\n\n$content"))
                                })
                            })
                        })
                    })
                    put("generationConfig", buildJsonObject {
                        put("temperature", JsonPrimitive(0.1))
                        put("maxOutputTokens", JsonPrimitive(900))
                        put("responseMimeType", JsonPrimitive("application/json"))
                    })
                }.toString()

                runCatching {
                    Request.Builder()
                        .url(url)
                        .addHeader("x-goog-api-key", apiKey)
                        .addHeader("Content-Type", "application/json")
                        .post(payload.toRequestBody(mediaType))
                        .build()
                }.getOrNull()
            }
        }
    }

    private fun extractAssistantContent(provider: ExternalAiProviderType, rawBody: String): String? {
        return runCatching {
            val root: JsonObject = json.parseToJsonElement(rawBody).jsonObject
            when (provider) {
                ExternalAiProviderType.OPENAI_COMPATIBLE -> {
                    val choices: JsonArray = root["choices"]?.jsonArray ?: return null
                    choices.firstOrNull()?.jsonObject
                        ?.get("message")?.jsonObject
                        ?.get("content")?.jsonPrimitive?.content
                }
                ExternalAiProviderType.GEMINI -> {
                    val candidates = root["candidates"]?.jsonArray ?: return null
                    candidates.firstOrNull()?.jsonObject
                        ?.get("content")?.jsonObject
                        ?.get("parts")?.jsonArray
                        ?.firstOrNull()?.jsonObject
                        ?.get("text")?.jsonPrimitive?.content
                }
            }
        }.getOrNull()
    }

    companion object {
        private const val MAX_EXTERNAL_PAYLOAD_CHARS = 6_000

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()

        private val SYSTEM_PROMPT = """
            You are RAI (Recognizing Artificial Influence), an educational digital awareness assistant.
            Do NOT diagnose psychological states or claim definitive fraud/safety or intent.
            Identify linguistic influence signals objectively and express uncertainty.
            Return ONLY valid JSON matching this exact schema (no extra keys):
            {
              "overall_signal_level": "LOW|MODERATE|ELEVATED|HIGH",
              "signal_score": 0-100,
              "summary": "concise neutral explanation",
              "what_content_is_saying": "plain-language core message",
              "primary_direction": "apparent persuasive direction or 'Direction unclear'",
              "secondary_directions": ["optional additional direction"],
              "alternative_interpretations": ["balanced non-manipulative interpretation"],
              "emotional_signals": ["Fear", "Urgency", "Hope", "Anger", "Guilt"],
              "persuasive_stages": ["Hook", "Fear or Claim", "Call to Action"],
              "detected_techniques": [
                {
                  "technique": "URGENCY|FEAR|FOMO|SCARCITY|SOCIAL_PRESSURE|AUTHORITY|EMOTIONAL_PRESSURE|GUILT_SHAME_PRESSURE|FINANCIAL_MANIPULATION|IDEOLOGICAL_PERSUASION|SELECTIVE_FRAMING|UNSUPPORTED_CLAIMS|FALSE_CERTAINTY|REPEATED_NARRATIVE|CALL_TO_ACTION_PRESSURE|PERSUASIVE_STORYTELLING|US_VERSUS_THEM|DECEPTIVE_FRAMING|SYNTHETIC_STYLE_INDICATORS",
                  "evidence_quotes": ["exact substring from input"],
                  "signal_strength": "SUBTLE|MODERATE|STRONG",
                  "reason": "short explanation of why it may influence decisions"
                }
              ],
              "suggestions": ["actionable decision-protection step"],
              "reflection_questions": ["calm question for user reflection"]
            }
        """.trimIndent()
    }
}
