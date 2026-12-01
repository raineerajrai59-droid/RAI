package com.rai.app

import com.rai.app.data.ai.AnalysisCoordinator
import com.rai.app.data.ai.ExternalLlmProvider
import com.rai.app.data.ai.LlmSchemaValidator
import com.rai.app.data.preferences.UserPreferences
import com.rai.app.data.security.ApiKeyStore
import com.rai.app.domain.engine.HeuristicContentAnalyzer
import com.rai.app.domain.model.AnalysisProviderMode
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.SignalLevel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalLlmAndSchemaTest {

    private val validator = LlmSchemaValidator()

    @Test
    fun validSchemaJson_parsesAndGroundsRealQuotesOnly() {
        val original = "Act immediately! Your account will be suspended."
        val json = """
            {
              "overall_signal_level": "HIGH",
              "signal_score": 78,
              "summary": "Combines immediate action pressure with account suspension framing.",
              "detected_techniques": [
                {
                  "technique": "URGENCY",
                  "evidence_quotes": ["Act immediately", "fabricated quote not in text"],
                  "signal_strength": "STRONG",
                  "reason": "Pushes rapid response"
                }
              ],
              "suggestions": ["Verify directly via official app"],
              "reflection_questions": ["Can I pause for 10 minutes?"]
            }
        """.trimIndent()

        val result = validator.parseAndValidate(
            rawJsonText = json,
            originalContent = original,
            analysisType = AnalysisType.TEXT,
            providerDescription = "Test LLM",
            sourceLabel = null
        ).getOrThrow()

        assertEquals(SignalLevel.HIGH, result.overallSignalLevel)
        assertEquals(AnalysisProviderMode.EXTERNAL_AI, result.providerMode)
        assertEquals(listOf("Act immediately"), result.detectedTechniques.first().evidence)
        assertEquals(1, result.evidenceSpans.size)
    }

    @Test
    fun malformedOrOutOfRangeSchemaJson_isRejected() {
        val badScoreJson = """
            {
              "overall_signal_level": "HIGH",
              "signal_score": 150,
              "summary": "Invalid score"
            }
        """.trimIndent()
        assertTrue(
            validator.parseAndValidate(
                rawJsonText = badScoreJson,
                originalContent = "Test",
                analysisType = AnalysisType.TEXT,
                providerDescription = "Test",
                sourceLabel = null
            ).isFailure
        )

        val unknownKeyJson = """
            {
              "overall_signal_level": "LOW",
              "signal_score": 10,
              "summary": "ok",
              "unexpected_field": true
            }
        """.trimIndent()
        assertTrue(
            validator.parseAndValidate(
                rawJsonText = unknownKeyJson,
                originalContent = "Test",
                analysisType = AnalysisType.TEXT,
                providerDescription = "Test",
                sourceLabel = null
            ).isFailure
        )
    }

    @Test
    fun coordinator_fallsBackToLocalHeuristicsWhenExternalFailsOrIsUnconfigured() = runTest {
        val fakeKeyStore = object : ApiKeyStore {
            override fun saveApiKey(apiKey: String) {}
            override fun getApiKey(): String = "test-key"
            override fun clearApiKey() {}
            override fun hasApiKey(): Boolean = true
        }
        val prefs = UserPreferences(
            externalAiEnabled = true,
            externalAiConsentGiven = true,
            externalAiEndpoint = "http://localhost:8080/insecure" // Should be rejected by HTTPS/private-IP guard
        )
        val externalProvider = ExternalLlmProvider(
            preferencesProvider = { prefs },
            apiKeyStore = fakeKeyStore
        )
        val coordinator = AnalysisCoordinator(
            heuristicAnalyzer = HeuristicContentAnalyzer(),
            externalLlmProvider = externalProvider,
            preferencesProvider = { prefs },
            apiKeyStore = fakeKeyStore
        )

        val outcome = coordinator.analyzeContent(
            content = "Your bank account will be suspended in 10 minutes. Click here immediately to complete verification."
        ).getOrThrow()

        assertEquals(AnalysisProviderMode.LOCAL_HEURISTIC, outcome.result.providerMode)
        assertNotNull(outcome.fallbackNotice)
        assertTrue(outcome.result.overallSignalLevel == SignalLevel.HIGH)
    }
}
