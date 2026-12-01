package com.rai.app.data.ai

import com.rai.app.domain.model.AnalysisProviderMode
import com.rai.app.domain.model.AnalysisResult
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.DetectedTechnique
import com.rai.app.domain.model.DirectionOfInfluence
import com.rai.app.domain.model.EmotionalSignalItem
import com.rai.app.domain.model.EvidenceSpan
import com.rai.app.domain.model.InfluenceReportDetails
import com.rai.app.domain.model.InfluenceTechniqueType
import com.rai.app.domain.model.MediaProcessingSummary
import com.rai.app.domain.model.PersuasiveStructureInfo
import com.rai.app.domain.model.SignalLevel
import com.rai.app.domain.model.SignalStrength
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class LlmStructuredOutput(
    @SerialName("overall_signal_level") val overallSignalLevel: String,
    @SerialName("signal_score") val signalScore: Int,
    @SerialName("summary") val summary: String,
    @SerialName("what_content_is_saying") val whatContentIsSaying: String? = null,
    @SerialName("primary_direction") val primaryDirection: String? = null,
    @SerialName("secondary_directions") val secondaryDirections: List<String> = emptyList(),
    @SerialName("alternative_interpretations") val alternativeInterpretations: List<String> = emptyList(),
    @SerialName("emotional_signals") val emotionalSignals: List<String> = emptyList(),
    @SerialName("persuasive_stages") val persuasiveStages: List<String> = emptyList(),
    @SerialName("detected_techniques") val detectedTechniques: List<LlmTechniqueItem> = emptyList(),
    @SerialName("suggestions") val suggestions: List<String> = emptyList(),
    @SerialName("reflection_questions") val reflectionQuestions: List<String> = emptyList()
)

@Serializable
data class LlmTechniqueItem(
    @SerialName("technique") val technique: String,
    @SerialName("evidence_quotes") val evidenceQuotes: List<String> = emptyList(),
    @SerialName("signal_strength") val signalStrength: String = "MODERATE",
    @SerialName("reason") val reason: String = ""
)

/**
 * Validates external LLM JSON responses against a strict schema before mapping into domain models.
 * Rejects malformed payloads, invalid enum values, out-of-range scores, or empty summaries.
 */
class LlmSchemaValidator {

    private val strictJson = Json {
        ignoreUnknownKeys = false
        isLenient = false
    }

    fun parseAndValidate(
        rawJsonText: String,
        originalContent: String,
        analysisType: AnalysisType,
        providerDescription: String,
        sourceLabel: String?,
        mediaSummary: MediaProcessingSummary? = null
    ): Result<AnalysisResult> {
        val cleaned = stripMarkdownCodeFences(rawJsonText.trim())
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("External AI returned an empty response."))
        }

        val parsed = runCatching {
            strictJson.decodeFromString(LlmStructuredOutput.serializer(), cleaned)
        }.getOrElse { error ->
            return Result.failure(
                IllegalArgumentException("External AI response did not match required JSON schema: ${error.message}")
            )
        }

        val level = parseSignalLevel(parsed.overallSignalLevel)
            ?: return Result.failure(IllegalArgumentException("Invalid overall_signal_level '${parsed.overallSignalLevel}'."))

        if (parsed.signalScore !in 0..100) {
            return Result.failure(IllegalArgumentException("signal_score must be between 0 and 100."))
        }
        if (parsed.summary.isBlank()) {
            return Result.failure(IllegalArgumentException("External AI summary must not be blank."))
        }

        val mappedTechniques = mutableListOf<DetectedTechnique>()
        val mappedSpans = mutableListOf<EvidenceSpan>()

        for (item in parsed.detectedTechniques) {
            val type = parseTechnique(item.technique)
                ?: return Result.failure(IllegalArgumentException("Unknown technique '${item.technique}'."))
            val strength = parseStrength(item.signalStrength) ?: SignalStrength.MODERATE

            // Ground evidence quotes against actual user text to prevent fabricated quotes
            val groundedQuotes = item.evidenceQuotes.filter { quote ->
                quote.isNotBlank() && originalContent.contains(quote, ignoreCase = true)
            }.distinct()

            groundedQuotes.forEach { quote ->
                val idx = originalContent.indexOf(quote, ignoreCase = true)
                if (idx >= 0) {
                    val candidateEnd = idx + quote.length
                    val overlaps = mappedSpans.any { idx < it.endIndex && candidateEnd > it.startIndex }
                    if (!overlaps) {
                        mappedSpans += EvidenceSpan(
                            startIndex = idx,
                            endIndex = candidateEnd,
                            matchedText = originalContent.substring(idx, candidateEnd),
                            technique = type,
                            ruleReason = item.reason.ifBlank { type.shortDescription }
                        )
                    }
                }
            }

            val weight = when (strength) {
                SignalStrength.SUBTLE -> 10
                SignalStrength.MODERATE -> 18
                SignalStrength.STRONG -> 26
            }

            mappedTechniques += DetectedTechnique(
                technique = type,
                displayName = type.displayName,
                shortDescription = type.shortDescription,
                evidence = groundedQuotes,
                whyItInfluences = item.reason.ifBlank { type.whyItInfluences },
                signalStrength = strength,
                uncertaintyExplanation = type.uncertaintyExplanation,
                weightScore = weight
            )
        }

        val suggestions = parsed.suggestions.filter { it.isNotBlank() }.ifEmpty {
            listOf(
                "Pause before acting on urgent or emotional requests.",
                "Verify claims independently through an official channel."
            )
        }
        val questions = parsed.reflectionQuestions.filter { it.isNotBlank() }.ifEmpty {
            listOf(
                "Is this message pressuring me to decide immediately?",
                "Can I verify this claim independently?"
            )
        }

        val limitations = buildList {
            addAll(AnalysisResult.DEFAULT_LIMITATIONS)
            add("Content was analyzed by your configured external AI provider and validated against RAI's output schema.")
            if (mediaSummary?.unavailableModalities?.isNotEmpty() == true) {
                add("Not analyzed: ${mediaSummary.unavailableModalities.joinToString("; ")}.")
            }
        }

        val directionText = parsed.primaryDirection?.trim().orEmpty()
        val direction = DirectionOfInfluence(
            primaryDirection = directionText.ifEmpty { "Direction unclear — review context carefully" },
            secondaryDirections = parsed.secondaryDirections.filter { it.isNotBlank() },
            supportingEvidence = mappedSpans.map { it.matchedText }.distinct().take(5),
            alternativeInterpretations = parsed.alternativeInterpretations.filter { it.isNotBlank() }.ifEmpty {
                listOf("Automated framing observations do not establish speaker intent.")
            },
            isUnclear = directionText.isEmpty() || directionText.contains("unclear", ignoreCase = true)
        )

        val emotions = parsed.emotionalSignals.filter { it.isNotBlank() }.map { emotionName ->
            EmotionalSignalItem(
                emotion = emotionName.trim(),
                framingNote = "Observed in external AI language-framing review."
            )
        }

        val reportDetails = InfluenceReportDetails(
            whatContentIsSaying = parsed.whatContentIsSaying?.takeIf { it.isNotBlank() } ?: parsed.summary.trim(),
            directionOfInfluence = direction,
            emotionalSignals = emotions,
            persuasiveStructure = parsed.persuasiveStages.filter { it.isNotBlank() }.takeIf { it.size >= 2 }?.let { stages ->
                PersuasiveStructureInfo(stages = stages, explanation = "Sequence identified in content structure.")
            },
            mediaSummary = mediaSummary
        )

        return Result.success(
            AnalysisResult(
                originalContent = originalContent,
                analysisType = analysisType,
                overallSignalLevel = level,
                totalSignalScore = parsed.signalScore,
                summary = parsed.summary.trim(),
                detectedTechniques = mappedTechniques,
                evidenceSpans = mappedSpans.sortedBy { it.startIndex },
                suggestions = suggestions,
                reflectionQuestions = questions,
                providerMode = AnalysisProviderMode.EXTERNAL_AI,
                providerDescription = providerDescription,
                signalStrengthDescription = "${level.label} (Score ${parsed.signalScore}/100 • External AI)",
                limitations = limitations,
                sourceLabel = sourceLabel,
                reportDetails = reportDetails
            )
        )
    }

    private fun stripMarkdownCodeFences(raw: String): String {
        if (!raw.startsWith("```")) return raw
        return raw.removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    private fun parseSignalLevel(value: String): SignalLevel? {
        return when (value.trim().uppercase()) {
            "LOW", "LOW SIGNAL" -> SignalLevel.LOW
            "MODERATE", "MODERATE SIGNAL" -> SignalLevel.MODERATE
            "ELEVATED", "ELEVATED SIGNAL" -> SignalLevel.ELEVATED
            "HIGH", "HIGH SIGNAL" -> SignalLevel.HIGH
            else -> null
        }
    }

    private fun parseStrength(value: String): SignalStrength? {
        return when (value.trim().uppercase()) {
            "SUBTLE", "LOW" -> SignalStrength.SUBTLE
            "MODERATE", "MEDIUM" -> SignalStrength.MODERATE
            "STRONG", "HIGH" -> SignalStrength.STRONG
            else -> null
        }
    }

    private fun parseTechnique(value: String): InfluenceTechniqueType? {
        return InfluenceTechniqueType.entries.firstOrNull {
            it.name.equals(value.trim(), ignoreCase = true)
        }
    }
}
