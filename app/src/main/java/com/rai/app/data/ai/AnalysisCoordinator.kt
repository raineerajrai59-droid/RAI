package com.rai.app.data.ai

import com.rai.app.data.preferences.UserPreferences
import com.rai.app.data.security.ApiKeyStore
import com.rai.app.domain.engine.HeuristicContentAnalyzer
import com.rai.app.domain.model.AnalysisResult
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.MediaProcessingSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CoordinatedAnalysisOutcome(
    val result: AnalysisResult,
    val fallbackNotice: String? = null
)

/**
 * Coordinates local heuristic analysis and optional user-consented external AI analysis.
 * Guarantees RAI always produces a reliable result even offline or without an API key.
 */
class AnalysisCoordinator(
    private val heuristicAnalyzer: HeuristicContentAnalyzer,
    private val externalLlmProvider: ExternalLlmProvider,
    private val preferencesProvider: suspend () -> UserPreferences,
    private val apiKeyStore: ApiKeyStore,
    private val backendClient: RaiBackendClient? = null
) {

    suspend fun analyzeContent(
        content: String,
        analysisType: AnalysisType = AnalysisType.TEXT,
        useExternalAiIfReady: Boolean = true,
        sourceLabel: String? = null,
        mediaSummary: MediaProcessingSummary? = null
    ): Result<CoordinatedAnalysisOutcome> = withContext(Dispatchers.Default) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter or paste text to analyze."))
        }

        val prefs = preferencesProvider()
        var backendFailureReason: String? = null

        if (useExternalAiIfReady && prefs.useGeminiBackend && backendClient != null) {
            val backendAttempt = backendClient.analyzeText(
                content = trimmed,
                analysisType = analysisType,
                sourceLabel = sourceLabel,
                mediaSummary = mediaSummary
            )
            if (backendAttempt.isSuccess) {
                return@withContext Result.success(
                    CoordinatedAnalysisOutcome(result = backendAttempt.getOrThrow())
                )
            }
            backendFailureReason = backendAttempt.exceptionOrNull()?.message ?: "Gemini backend unavailable"
        }

        val externalReady = useExternalAiIfReady &&
            prefs.externalAiEnabled &&
            prefs.externalAiConsentGiven &&
            apiKeyStore.hasApiKey()

        if (externalReady) {
            val externalAttempt = externalLlmProvider.analyze(
                content = trimmed,
                analysisType = analysisType,
                sourceLabel = sourceLabel,
                mediaSummary = mediaSummary
            )
            if (externalAttempt.isSuccess) {
                return@withContext Result.success(
                    CoordinatedAnalysisOutcome(result = externalAttempt.getOrThrow())
                )
            }

            // Graceful fallback to transparent local heuristic analysis
            val errorReason = externalAttempt.exceptionOrNull()?.message ?: "External AI unavailable"
            val fallback = heuristicAnalyzer.analyze(
                content = trimmed,
                analysisType = analysisType,
                sourceLabel = sourceLabel,
                mediaSummary = mediaSummary
            )
            return@withContext Result.success(
                CoordinatedAnalysisOutcome(
                    result = fallback,
                    fallbackNotice = "External AI could not complete ($errorReason). Showing on-device heuristic analysis instead."
                )
            )
        }

        val localResult = runCatching {
            heuristicAnalyzer.analyze(
                content = trimmed,
                analysisType = analysisType,
                sourceLabel = sourceLabel,
                mediaSummary = mediaSummary
            )
        }
        val notice = backendFailureReason?.let {
            "Gemini AI backend could not complete ($it). Showing transparent on-device pattern screening instead (not Gemini AI)."
        }
        localResult.map { CoordinatedAnalysisOutcome(result = it, fallbackNotice = notice) }
    }
}
