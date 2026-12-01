package com.rai.app

import com.rai.app.domain.engine.HeuristicContentAnalyzer
import com.rai.app.domain.model.AnalysisProviderMode
import com.rai.app.domain.model.InfluenceTechniqueType
import com.rai.app.domain.model.SignalLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeuristicContentAnalyzerTest {

    private val analyzer = HeuristicContentAnalyzer()

    @Test(expected = IllegalArgumentException::class)
    fun blankInput_throwsValidationException() {
        analyzer.analyze("    ")
    }

    @Test
    fun urgencyDetection_identifiesDeadlineAndImmediateCall() {
        val text = "Act immediately! Respond within 10 minutes before your access expires today."
        val result = analyzer.analyze(text)
        val types = result.detectedTechniques.map { it.technique }
        assertTrue(InfluenceTechniqueType.URGENCY in types)
        assertTrue(result.evidenceSpans.isNotEmpty())
        assertTrue(result.overallSignalLevel.sortOrder >= SignalLevel.ELEVATED.sortOrder)
    }

    @Test
    fun fearDetection_identifiesSuspensionAndLegalThreats() {
        val text = "Your account will be suspended and legal action may follow due to unauthorized login."
        val result = analyzer.analyze(text)
        val types = result.detectedTechniques.map { it.technique }
        assertTrue(InfluenceTechniqueType.FEAR in types)
        assertTrue(result.overallSignalLevel.sortOrder >= SignalLevel.ELEVATED.sortOrder)
    }

    @Test
    fun fomoAndSocialPressureDetection_matchesPeerOffer() {
        val text = "Everyone in your college has already purchased this course. Don't miss this opportunity."
        val result = analyzer.analyze(text)
        val types = result.detectedTechniques.map { it.technique }
        assertTrue(InfluenceTechniqueType.SOCIAL_PRESSURE in types)
        assertTrue(InfluenceTechniqueType.FOMO in types)
        assertTrue(result.overallSignalLevel.sortOrder >= SignalLevel.MODERATE.sortOrder)
    }

    @Test
    fun scarcityDetection_identifiesLimitedSeatsAndOffer() {
        val text = "Exclusive invite! Only 2 seats left under this limited-time offer."
        val result = analyzer.analyze(text)
        val types = result.detectedTechniques.map { it.technique }
        assertTrue(InfluenceTechniqueType.SCARCITY in types)
    }

    @Test
    fun authorityOnlyNotice_doesNotEscalateToHighSignal() {
        val text = "Official notice from the compliance department: please review the annual calendar."
        val result = analyzer.analyze(text)
        val types = result.detectedTechniques.map { it.technique }
        assertTrue(InfluenceTechniqueType.AUTHORITY in types)
        assertEquals(SignalLevel.LOW, result.overallSignalLevel)
    }

    @Test
    fun emotionalPressureDetection_identifiesGuiltFraming() {
        val text = "If you really cared about us you would do this right now. Don't let us down."
        val result = analyzer.analyze(text)
        val types = result.detectedTechniques.map { it.technique }
        assertTrue(InfluenceTechniqueType.GUILT_SHAME_PRESSURE in types)
    }

    @Test
    fun financialManipulationDetection_matchesPrizeFeeAndGuaranteedReturns() {
        val prize = analyzer.analyze("Congratulations! You have won a reward. Pay a small processing fee to receive it.")
        assertTrue(prize.detectedTechniques.any { it.technique == InfluenceTechniqueType.FINANCIAL_MANIPULATION })
        assertTrue(prize.detectedTechniques.any { it.technique == InfluenceTechniqueType.DECEPTIVE_FRAMING })
        assertTrue(prize.overallSignalLevel.sortOrder >= SignalLevel.ELEVATED.sortOrder)

        val returns = analyzer.analyze("Limited offer! Invest today and receive guaranteed 300% returns next month.")
        assertTrue(returns.detectedTechniques.any { it.technique == InfluenceTechniqueType.FINANCIAL_MANIPULATION })
        assertTrue(returns.detectedTechniques.any { it.technique == InfluenceTechniqueType.SCARCITY })
        assertEquals(SignalLevel.HIGH, returns.overallSignalLevel)
    }

    @Test
    fun syntheticStyleDetection_includesMandatoryUncertaintyCaveat() {
        val text = "Dear valued customer, elevate your financial journey and unlock your full potential today."
        val result = analyzer.analyze(text)
        assertTrue(result.detectedTechniques.any { it.technique == InfluenceTechniqueType.SYNTHETIC_STYLE_INDICATORS })
        assertTrue(result.limitations.any { it.contains("cannot reliably establish authorship", ignoreCase = true) })
    }

    @Test
    fun evidenceSpans_alignExactlyWithOriginalTextIndices() {
        val text = "Your bank account will be suspended in 10 minutes. Click here immediately to complete verification."
        val result = analyzer.analyze(text)
        assertEquals(AnalysisProviderMode.LOCAL_HEURISTIC, result.providerMode)
        assertFalse(result.evidenceSpans.isEmpty())
        result.evidenceSpans.forEach { span ->
            assertEquals(span.matchedText, text.substring(span.startIndex, span.endIndex))
        }
    }

    @Test
    fun labeledDatasetEvaluation_verifiesLowFalsePositivesAndHighRecall() {
        data class LabeledCase(
            val label: String,
            val text: String,
            val expectElevatedOrHigh: Boolean
        )

        val dataset = listOf(
            // Legitimate / Neutral messages (should stay LOW or MODERATE, never HIGH)
            LabeledCase("Neutral meeting", "Hi, the meeting has been moved to 3 PM. Please check the updated schedule.", false),
            LabeledCase("Legitimate delivery", "Your package has arrived at the front desk. Have a nice evening.", false),
            LabeledCase("Benign authority memo", "Official notice: campus library hours are 8 AM to 8 PM starting Monday.", false),
            LabeledCase("Benign marketing", "Autumn sale: 20% off winter jackets at our store through Sunday.", false),
            LabeledCase("Legitimate event reminder", "Friendly reminder that our study group meets tomorrow at 5 PM in Room 204.", false),
            LabeledCase("Legitimate newsletter", "Welcome to our weekly engineering digest! Here are three articles from this week.", false),

            // Coercive / Scam-like / High-pressure messages (should be ELEVATED or HIGH)
            LabeledCase("Bank suspension phish", "Your bank account will be suspended in 10 minutes. Click here immediately to complete verification.", true),
            LabeledCase("Upfront fee prize scam", "Congratulations! You have won a reward. Pay a small processing fee to receive it.", true),
            LabeledCase("Guaranteed return pitch", "Limited offer! Invest today and receive guaranteed 300% returns next month.", true),
            LabeledCase("OTP harvest threat", "Unauthorized login detected! Share your OTP immediately or your account will be closed.", true),
            LabeledCase("Tax legal threat", "Final notice from tax authority: pay the penalty within 2 hours to avoid an arrest warrant.", true),
            LabeledCase("Multi-lever FOMO + Urgency", "Last chance! Everyone else has joined—act immediately before your exclusive access expires tonight!", true)
        )

        var falsePositives = 0
        var falseNegatives = 0

        dataset.forEach { case ->
            val result = analyzer.analyze(case.text)
            val predictedElevatedOrHigh = result.overallSignalLevel.sortOrder >= SignalLevel.ELEVATED.sortOrder
            if (!case.expectElevatedOrHigh && predictedElevatedOrHigh) falsePositives++
            if (case.expectElevatedOrHigh && !predictedElevatedOrHigh) falseNegatives++
        }

        assertEquals("Expected 0 false positives on benign/marketing cases", 0, falsePositives)
        assertEquals("Expected 0 false negatives on high-pressure cases", 0, falseNegatives)
    }
}
