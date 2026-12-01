package com.rai.app.domain.engine

import com.rai.app.domain.model.AnalysisResult
import com.rai.app.domain.model.PatternInsightSummary
import com.rai.app.domain.model.SignalLevel
import com.rai.app.domain.model.SignalTrendPoint
import com.rai.app.domain.model.TechniqueFrequency
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Computes longitudinal pattern insights strictly from locally saved user analyses.
 * Never infers psychological vulnerabilities, personality, or personal traits.
 */
class PatternInsightsEngine {

    fun summarize(savedAnalyses: List<AnalysisResult>): PatternInsightSummary {
        if (savedAnalyses.isEmpty()) {
            return PatternInsightSummary(
                totalSavedAnalyses = 0,
                topTechniques = emptyList(),
                recurringCallsToAction = emptyList(),
                signalLevelCounts = SignalLevel.entries.associateWith { 0 },
                trendPoints = emptyList(),
                summaryStatement = "No saved analyses yet. Insights appear only from analyses you choose to save.",
                ethicsDisclaimer = ETHICS_DISCLAIMER
            )
        }

        val total = savedAnalyses.size
        val techniqueCounts = savedAnalyses
            .flatMap { result -> result.detectedTechniques.map { it.technique }.distinct() }
            .groupingBy { it }
            .eachCount()

        val topTechniques = techniqueCounts.entries
            .sortedByDescending { it.value }
            .map { (technique, count) ->
                TechniqueFrequency(
                    technique = technique,
                    count = count,
                    percentageOfAnalyses = (count.toFloat() / total.toFloat()) * 100f
                )
            }

        val signalCounts = SignalLevel.entries.associateWith { level ->
            savedAnalyses.count { it.overallSignalLevel == level }
        }

        val recurringCtas = detectRecurringCallsToAction(savedAnalyses)

        val dateFormat = SimpleDateFormat("MMM d", Locale.US)
        val trendPoints = savedAnalyses
            .sortedBy { it.timestampMillis }
            .takeLast(14)
            .map { result ->
                SignalTrendPoint(
                    timestampMillis = result.timestampMillis,
                    signalLevel = result.overallSignalLevel,
                    score = result.totalSignalScore,
                    label = dateFormat.format(Date(result.timestampMillis))
                )
            }

        val summaryStatement = if (topTechniques.isEmpty()) {
            "Recurring signals observed in your saved analyses: $total saved record(s) reviewed, with minimal influence cues detected."
        } else {
            val top = topTechniques.first()
            "Recurring signals observed in your saved analyses: '${top.technique.displayName}' appeared in ${top.count} of $total saved record(s) (${top.percentageOfAnalyses.toInt()}%)."
        }

        return PatternInsightSummary(
            totalSavedAnalyses = total,
            topTechniques = topTechniques,
            recurringCallsToAction = recurringCtas,
            signalLevelCounts = signalCounts,
            trendPoints = trendPoints,
            summaryStatement = summaryStatement,
            ethicsDisclaimer = ETHICS_DISCLAIMER
        )
    }

    private fun detectRecurringCallsToAction(analyses: List<AnalysisResult>): List<String> {
        val ctaPatterns = listOf(
            "Verification / account check prompts" to Regex("""\b(verify|verification|kyc|confirm\s+account)\b""", RegexOption.IGNORE_CASE),
            "Immediate click or tap directives" to Regex("""\b(click\s+here|tap\s+the\s+link|open\s+link)\b""", RegexOption.IGNORE_CASE),
            "Payment, fee, or investment prompts" to Regex("""\b(pay|fee|invest|transfer|send\s+money|otp)\b""", RegexOption.IGNORE_CASE),
            "Time-bounded reply demands" to Regex("""\b(act\s+now|immediately|within\s+\d+\s*(min|minute|hour)|today\s+only)\b""", RegexOption.IGNORE_CASE)
        )

        return ctaPatterns.mapNotNull { (label, regex) ->
            val count = analyses.count { regex.containsMatchIn(it.originalContent) }
            if (count > 0) "$label ($count saved item${if (count == 1) "" else "s"})" else null
        }
    }

    companion object {
        const val ETHICS_DISCLAIMER =
            "Insights summarize recurring linguistic signals across content you saved. They do not infer psychological traits, vulnerabilities, or coordinated authorship."
    }
}
