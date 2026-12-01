package com.rai.app.domain.engine

import com.rai.app.domain.model.AnalysisProviderMode
import com.rai.app.domain.model.AnalysisResult
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.ClaimAnalysisItem
import com.rai.app.domain.model.ClaimCategory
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
import com.rai.app.domain.model.UserImpactInfo

/**
 * Deterministic, transparent, on-device heuristic analysis engine.
 * Identifies linguistic influence techniques, Direction of Influence, emotional framing,
 * claims/evidence distinctions, and persuasive structure without acting as a psychological evaluator.
 */
class HeuristicContentAnalyzer(
    private val rules: List<HeuristicRule> = InfluenceRuleCatalog.rules
) {

    fun analyze(
        content: String,
        analysisType: AnalysisType = AnalysisType.TEXT,
        sourceLabel: String? = null,
        mediaSummary: MediaProcessingSummary? = null
    ): AnalysisResult {
        val trimmed = content.trim()
        require(trimmed.isNotEmpty()) { "Content must not be empty." }

        val boundedText = if (trimmed.length > MAX_CONTENT_LENGTH) {
            trimmed.substring(0, MAX_CONTENT_LENGTH)
        } else {
            trimmed
        }

        val rawMatches = mutableListOf<RuleMatch>()
        for (rule in rules) {
            rule.pattern.findAll(boundedText).forEach { matchResult ->
                rawMatches += RuleMatch(
                    rule = rule,
                    start = matchResult.range.first,
                    end = matchResult.range.last + 1,
                    matchedText = matchResult.value
                )
            }
        }

        // Dynamic P. Repeated Narrative Pattern check (repeated 3+ word n-grams across long text/transcripts)
        detectRepeatedPhraseMatches(boundedText).forEach { repeated ->
            rawMatches += repeated
        }

        val uniqueMatches = rawMatches
            .distinctBy { Triple(it.rule.technique, it.start, it.end) }
            .sortedBy { it.start }

        val evidenceSpans = buildNonOverlappingDisplaySpans(uniqueMatches)

        val groupedByTechnique = uniqueMatches.groupBy { it.rule.technique }
        val detectedTechniques = groupedByTechnique.map { (technique, matches) ->
            val distinctRuleWeights = matches.distinctBy { it.rule.id }.sumOf { it.rule.weight }
            val extraOccurrences = (matches.size - matches.distinctBy { it.rule.id }.size).coerceAtLeast(0)
            val techniqueScore = (distinctRuleWeights + extraOccurrences * 3).coerceAtMost(35)

            val strength = when {
                techniqueScore >= 20 -> SignalStrength.STRONG
                techniqueScore >= 12 -> SignalStrength.MODERATE
                else -> SignalStrength.SUBTLE
            }

            DetectedTechnique(
                technique = technique,
                displayName = technique.displayName,
                shortDescription = technique.shortDescription,
                evidence = matches.map { it.matchedText }.distinct(),
                whyItInfluences = technique.whyItInfluences,
                signalStrength = strength,
                uncertaintyExplanation = technique.uncertaintyExplanation,
                weightScore = techniqueScore,
                contextNote = matches.first().rule.reason
            )
        }.sortedByDescending { it.weightScore }

        val baseScore = detectedTechniques.sumOf { it.weightScore }
        val punctuationBonus = computePunctuationIntensityBonus(boundedText, detectedTechniques)
        val totalScore = (baseScore + punctuationBonus).coerceIn(0, 100)

        val overallLevel = scoreToSignalLevel(totalScore, detectedTechniques.size)
        val summary = buildSummary(overallLevel, detectedTechniques, punctuationBonus > 0)
        val suggestions = buildSuggestions(detectedTechniques, overallLevel)
        val reflectionQuestions = buildReflectionQuestions(detectedTechniques)

        val directionOfInfluence = inferDirectionOfInfluence(boundedText, detectedTechniques)
        val whatContentIsSaying = summarizeCoreMessage(boundedText)
        val emotionalSignals = detectEmotionalSignals(boundedText, detectedTechniques)
        val claimsAndEvidence = extractClaimsAndStatements(boundedText)
        val persuasiveStructure = inferPersuasiveStructure(detectedTechniques, boundedText)
        val userImpact = buildUserImpact(
            text = boundedText,
            techniques = detectedTechniques,
            emotionalSignals = emotionalSignals,
            direction = directionOfInfluence,
            suggestions = suggestions
        )

        val reportDetails = InfluenceReportDetails(
            whatContentIsSaying = whatContentIsSaying,
            directionOfInfluence = directionOfInfluence,
            emotionalSignals = emotionalSignals,
            claimsAndEvidence = claimsAndEvidence,
            persuasiveStructure = persuasiveStructure,
            mediaSummary = mediaSummary,
            userImpact = userImpact
        )

        val limitations = buildList {
            addAll(AnalysisResult.DEFAULT_LIMITATIONS)
            add("Analysis performed locally via transparent rule-based heuristics (no external LLM used).")
            if (detectedTechniques.any { it.technique == InfluenceTechniqueType.SYNTHETIC_STYLE_INDICATORS }) {
                add("AI-generated or synthetic text indicators are strictly stylistic and cannot reliably establish authorship from text alone.")
            }
            if (mediaSummary != null) {
                if (mediaSummary.unavailableModalities.isNotEmpty()) {
                    add("Not analyzed: ${mediaSummary.unavailableModalities.joinToString("; ")}.")
                }
                if (mediaSummary.sampledFrameCount > 0) {
                    add("Visual analysis inspected ${mediaSummary.sampledFrameCount} sampled video keyframe(s) via on-device OCR rather than every frame.")
                }
            }
        }

        return AnalysisResult(
            originalContent = boundedText,
            analysisType = analysisType,
            overallSignalLevel = overallLevel,
            totalSignalScore = totalScore,
            summary = summary,
            detectedTechniques = detectedTechniques,
            evidenceSpans = evidenceSpans,
            suggestions = suggestions,
            reflectionQuestions = reflectionQuestions,
            providerMode = AnalysisProviderMode.LOCAL_HEURISTIC,
            providerDescription = "On-Device Heuristic Engine (v2.0 • ${rules.size} transparent rules)",
            signalStrengthDescription = describeSignalLevel(overallLevel, totalScore),
            limitations = limitations,
            sourceLabel = sourceLabel,
            reportDetails = reportDetails
        )
    }

    private fun detectRepeatedPhraseMatches(text: String): List<RuleMatch> {
        val words = Regex("""[a-zA-Z0-9']+""").findAll(text).toList()
        if (words.size < 18) return emptyList()

        val trigramCounts = mutableMapOf<String, MutableList<Pair<Int, Int>>>()
        for (i in 0..(words.size - 3)) {
            val w1 = words[i].value.lowercase()
            val w2 = words[i + 1].value.lowercase()
            val w3 = words[i + 2].value.lowercase()
            if (w1.length < 3 && w2.length < 3 && w3.length < 3) continue
            val key = "$w1 $w2 $w3"
            trigramCounts.getOrPut(key) { mutableListOf() }
                .add(words[i].range.first to (words[i + 2].range.last + 1))
        }

        val topRepeated = trigramCounts.entries
            .filter { it.value.size >= 3 }
            .maxByOrNull { it.value.size } ?: return emptyList()

        val rule = HeuristicRule(
            id = "rep_phrase",
            technique = InfluenceTechniqueType.REPEATED_NARRATIVE,
            pattern = Regex("."),
            weight = 7,
            reason = "Repeats the phrase '${topRepeated.key}' ${topRepeated.value.size} times"
        )
        return topRepeated.value.take(3).map { (start, end) ->
            RuleMatch(
                rule = rule,
                start = start,
                end = end,
                matchedText = text.substring(start, end)
            )
        }
    }

    internal fun inferDirectionOfInfluence(
        text: String,
        techniques: List<DetectedTechnique>
    ): DirectionOfInfluence {
        val types = techniques.map { it.technique }.toSet()
        val directions = linkedSetOf<String>()
        val evidence = linkedSetOf<String>()
        techniques.flatMap { it.evidence }.take(5).forEach { evidence += it }

        val lower = text.lowercase()

        if (Regex("""\b(buy|purchase|order|shop|discount|deal|offer|course|product|promo)\b""").containsMatchIn(lower) &&
            (InfluenceTechniqueType.SCARCITY in types || InfluenceTechniqueType.FOMO in types || InfluenceTechniqueType.CALL_TO_ACTION_PRESSURE in types || InfluenceTechniqueType.SOCIAL_PRESSURE in types)
        ) {
            directions += "Encouraging a purchase or consumer decision"
        }

        if (Regex("""\b(invest|returns?|profit|crypto|stock|trading|bitcoin|fee|pay|deposit)\b""").containsMatchIn(lower) &&
            InfluenceTechniqueType.FINANCIAL_MANIPULATION in types
        ) {
            directions += "Encouraging an investment or financial transaction"
        }

        if (InfluenceTechniqueType.FEAR in types) {
            directions += "Encouraging fear, alarm, or defensive caution"
        }

        if (InfluenceTechniqueType.URGENCY in types || InfluenceTechniqueType.CALL_TO_ACTION_PRESSURE in types) {
            directions += "Encouraging rapid action without pausing to verify"
        }

        if (InfluenceTechniqueType.AUTHORITY in types) {
            directions += "Encouraging deference or compliance toward an authoritative claim"
        }

        if (InfluenceTechniqueType.IDEOLOGICAL_PERSUASION in types || InfluenceTechniqueType.US_VERSUS_THEM in types) {
            directions += "Encouraging a political, social, or group-aligned viewpoint"
        }

        if (Regex("""\b(don'?t\s+trust|they\s+lie|scam\s+system|mainstream\s+lies|corrupt)\b""").containsMatchIn(lower)) {
            directions += "Encouraging distrust of an institution, media source, or group"
        }

        if (Regex("""\b(share\s+this|repost|subscribe|follow|comment|tag\s+your)\b""").containsMatchIn(lower)) {
            directions += "Encouraging audience engagement, sharing, or amplification"
        }

        if (InfluenceTechniqueType.SOCIAL_PRESSURE in types || InfluenceTechniqueType.GUILT_SHAME_PRESSURE in types) {
            directions += "Encouraging social conformity or a specific behavior"
        }

        if (Regex("""\b(learn\s+how|tutorial|guide|reminder|meeting|schedule|documentation|update)\b""").containsMatchIn(lower) &&
            directions.isEmpty()
        ) {
            directions += "Neutral or informational communication"
        }

        if (directions.isEmpty()) {
            return if (techniques.isEmpty()) {
                DirectionOfInfluence(
                    primaryDirection = "Neutral or informational communication (or direction unclear)",
                    secondaryDirections = emptyList(),
                    supportingEvidence = emptyList(),
                    alternativeInterpretations = listOf(
                        "The message appears conversational, factual, or lacks strong persuasive markers.",
                        "Surrounding context (who sent it and why) could still introduce unstated intent."
                    ),
                    isUnclear = true
                )
            } else {
                DirectionOfInfluence(
                    primaryDirection = "Direction unclear — mixed or mild framing cues observed",
                    secondaryDirections = listOf("Encouraging attention or emotional engagement"),
                    supportingEvidence = evidence.toList(),
                    alternativeInterpretations = listOf(
                        "Language cues may reflect ordinary emphasis, promotion, or personal expression rather than coordinated persuasion."
                    ),
                    isUnclear = true
                )
            }
        }

        val ordered = directions.toList()
        val alternatives = buildList {
            add("This framing could reflect ordinary marketing, creator engagement style, or genuine urgency rather than deceptive intent.")
            if (InfluenceTechniqueType.AUTHORITY in types) {
                add("Official-sounding language may come from a legitimate organization or from an impersonator—verify via an independent channel.")
            }
            if (InfluenceTechniqueType.IDEOLOGICAL_PERSUASION in types) {
                add("Strong viewpoint framing may represent sincere civic opinion or advocacy.")
            }
        }

        return DirectionOfInfluence(
            primaryDirection = ordered.first(),
            secondaryDirections = ordered.drop(1),
            supportingEvidence = evidence.toList(),
            alternativeInterpretations = alternatives,
            isUnclear = false
        )
    }

    private fun summarizeCoreMessage(text: String): String {
        val cleaned = text.replace(Regex("\\s+"), " ").trim()
        val sentences = cleaned.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }
        val snippet = sentences.take(2).joinToString(" ").take(240)
        return if (cleaned.length > snippet.length) {
            "Core message states: \"$snippet...\""
        } else {
            "Core message states: \"$snippet\""
        }
    }

    private fun detectEmotionalSignals(
        text: String,
        techniques: List<DetectedTechnique>
    ): List<EmotionalSignalItem> {
        val signals = mutableListOf<EmotionalSignalItem>()
        val checks = listOf(
            Triple("Fear / Threat", Regex("""\b(suspended|blocked|arrest|penalty|lawsuit|breach|compromised|lose\s+access|danger|terrifying)\b""", RegexOption.IGNORE_CASE),
                "Language references penalties, loss, or threat."),
            Triple("Urgency / Anxiety", Regex("""\b(immediately|within\s+\d+\s*(min|minute|hour)|time\s+is\s+running\s+out|hurry|last\s+chance|urgent)\b""", RegexOption.IGNORE_CASE),
                "Time-sensitive wording creates pressure to react quickly."),
            Triple("Hope / Excitement", Regex("""\b(congratulations|won|reward|bonus|dream|overnight|guaranteed\s+(\d+%?\s*)?returns?|miracle)\b""", RegexOption.IGNORE_CASE),
                "Reward or transformation wording appeals to excitement or optimism."),
            Triple("Guilt / Shame", Regex("""\b(really\s+cared|owe\s+(it|me|us)|ashamed|shame\s+on\s+you|let\s+(me|us)\s+down)\b""", RegexOption.IGNORE_CASE),
                "Moral or relational obligation wording leverages guilt."),
            Triple("Belonging / Social Conformity", Regex("""\b(everyone\s+(is|has)|your\s+friends|join\s+(millions|thousands)|our\s+community|us\s+vs)\b""", RegexOption.IGNORE_CASE),
                "Appeals to group belonging or fear of standing apart."),
            Triple("Anger / Outrage", Regex("""\b(lies|corrupt|outrageous|betrayed|destroy|wake\s+up|scandal)\b""", RegexOption.IGNORE_CASE),
                "Adversarial language signals outrage or conflict framing.")
        )

        for ((emotion, regex, note) in checks) {
            val matches = regex.findAll(text).map { it.value }.distinct().toList()
            if (matches.isNotEmpty()) {
                signals += EmotionalSignalItem(
                    emotion = emotion,
                    evidence = matches.take(4),
                    framingNote = "$note (Reflects language framing only, not viewer state.)"
                )
            }
        }

        if (signals.isEmpty() && techniques.any { it.technique == InfluenceTechniqueType.EMOTIONAL_PRESSURE }) {
            signals += EmotionalSignalItem(
                emotion = "Emotional Appeal",
                evidence = techniques.first { it.technique == InfluenceTechniqueType.EMOTIONAL_PRESSURE }.evidence,
                framingNote = "Emotionally expressive phrasing detected in text."
            )
        }
        return signals
    }

    private fun extractClaimsAndStatements(text: String): List<ClaimAnalysisItem> {
        val sentences = text.split(Regex("(?<=[.!?\\n])\\s+"))
            .map { it.trim() }
            .filter { it.length >= 12 }
            .take(5)

        return sentences.map { sentence ->
            val lower = sentence.lowercase()
            val category = when {
                Regex("""\b(\d+%\s*(returns?|profit|off|proven)|guaranteed|scientifically\s+proven|miracle|won\s+a\s+reward)\b""").containsMatchIn(lower) ->
                    ClaimCategory.UNVERIFIED_CLAIM
                Regex("""\b(will\s+(be|definitely|soon)|next\s+(month|week|year)|going\s+to\s+happen|expires?)\b""").containsMatchIn(lower) ->
                    ClaimCategory.PREDICTION
                Regex("""\b(suspended|blocked|unauthorized|official\s+notice|government|bank|millions\s+of\s+people)\b""").containsMatchIn(lower) ->
                    ClaimCategory.REQUIRES_VERIFICATION
                Regex("""\b(best|worst|amazing|terrible|should|must|believe|think)\b""").containsMatchIn(lower) ->
                    ClaimCategory.OPINION
                else -> ClaimCategory.DIRECT_STATEMENT
            }

            val note = when (category) {
                ClaimCategory.UNVERIFIED_CLAIM -> "Strong factual/outcome claim without independent source citation."
                ClaimCategory.PREDICTION -> "States a future outcome or consequence that has not been verified."
                ClaimCategory.REQUIRES_VERIFICATION -> "Institutional or factual claim that should be checked directly with an official source."
                ClaimCategory.OPINION -> "Reflects a subjective evaluation or recommendation."
                ClaimCategory.DIRECT_STATEMENT -> "Presented as a straightforward statement or instruction."
            }

            ClaimAnalysisItem(
                statement = sentence.take(180),
                category = category,
                note = note
            )
        }
    }

    private fun inferPersuasiveStructure(
        techniques: List<DetectedTechnique>,
        text: String
    ): PersuasiveStructureInfo? {
        if (techniques.isEmpty()) return null
        val types = techniques.map { it.technique }.toSet()
        val stages = mutableListOf<String>()

        if (InfluenceTechniqueType.AUTHORITY in types) stages += "Authority / Official Hook"
        if (InfluenceTechniqueType.PERSUASIVE_STORYTELLING in types) stages += "Personal Story / Relatable Hook"
        if (InfluenceTechniqueType.US_VERSUS_THEM in types || InfluenceTechniqueType.IDEOLOGICAL_PERSUASION in types) {
            stages += "In-Group vs Out-Group Framing"
        }
        if (InfluenceTechniqueType.FEAR in types) stages += "Fear / Negative Consequence"
        if (InfluenceTechniqueType.SOCIAL_PRESSURE in types) stages += "Social Proof"
        if (InfluenceTechniqueType.FOMO in types || InfluenceTechniqueType.SCARCITY in types) stages += "Scarcity / FOMO"
        if (InfluenceTechniqueType.FINANCIAL_MANIPULATION in types) stages += "Financial Reward or Request"
        if (InfluenceTechniqueType.URGENCY in types) stages += "Time Pressure"
        if (InfluenceTechniqueType.DECEPTIVE_FRAMING in types || InfluenceTechniqueType.CALL_TO_ACTION_PRESSURE in types ||
            Regex("""\b(click|verify|pay|buy|invest|share|subscribe)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
        ) {
            stages += "Call to Action"
        }

        if (stages.size < 2) return null
        return PersuasiveStructureInfo(
            stages = stages,
            explanation = "Observed progression across ${stages.size} framing stages rather than a single isolated statement."
        )
    }

    private fun buildNonOverlappingDisplaySpans(matches: List<RuleMatch>): List<EvidenceSpan> {
        val result = mutableListOf<EvidenceSpan>()
        for (candidate in matches.sortedWith(compareBy<RuleMatch> { it.start }.thenByDescending { it.rule.weight })) {
            val overlaps = result.any { existing ->
                candidate.start < existing.endIndex && candidate.end > existing.startIndex
            }
            if (!overlaps) {
                result += EvidenceSpan(
                    startIndex = candidate.start,
                    endIndex = candidate.end,
                    matchedText = candidate.matchedText,
                    technique = candidate.rule.technique,
                    ruleReason = candidate.rule.reason
                )
            }
        }
        return result
    }

    private fun computePunctuationIntensityBonus(
        text: String,
        techniques: List<DetectedTechnique>
    ): Int {
        if (techniques.isEmpty()) return 0
        val hasMultiExclamation = text.contains("!!")
        val uppercaseWords = Regex("""\b[A-Z]{4,}\b""").findAll(text).count()
        return if (hasMultiExclamation || uppercaseWords >= 2) 4 else 0
    }

    fun scoreToSignalLevel(score: Int, techniqueCount: Int): SignalLevel {
        return when {
            score >= 45 || (score >= 38 && techniqueCount >= 3) -> SignalLevel.HIGH
            score >= 28 -> SignalLevel.ELEVATED
            score >= 14 -> SignalLevel.MODERATE
            else -> SignalLevel.LOW
        }
    }

    private fun describeSignalLevel(level: SignalLevel, score: Int): String {
        return when (level) {
            SignalLevel.LOW -> "Low Signal (Score $score/100): Minimal or no persuasion-pressure cues matched."
            SignalLevel.MODERATE -> "Moderate Signal (Score $score/100): Noticeable framing cues were detected; review context carefully."
            SignalLevel.ELEVATED -> "Elevated Signal (Score $score/100): Multiple influence cues appear together, encouraging quick action."
            SignalLevel.HIGH -> "High Signal (Score $score/100): Strong combination of pressure, urgency, or high-risk request patterns detected."
        }
    }

    private fun buildSummary(
        level: SignalLevel,
        techniques: List<DetectedTechnique>,
        hasIntensityCues: Boolean
    ): String {
        if (techniques.isEmpty()) {
            return "No prominent urgency, fear, scarcity, or financial-pressure patterns were detected by local heuristic rules. Context and sender verification still matter."
        }
        val names = techniques.take(3).joinToString(", ") { it.displayName }
        val intensityNote = if (hasIntensityCues) " Emphatic capitalization or punctuation also adds pressure." else ""
        return when (level) {
            SignalLevel.LOW ->
                "This content contains minor framing cues ($names), which often appear in everyday or informational communications.$intensityNote"
            SignalLevel.MODERATE ->
                "This content shows moderate influence cues related to $names. Consider pausing to check whether the framing is ordinary promotion or undue pressure.$intensityNote"
            SignalLevel.ELEVATED ->
                "This content combines multiple persuasion signals ($names) that can encourage fast decisions before independent verification.$intensityNote"
            SignalLevel.HIGH ->
                "This content exhibits a high concentration of pressure and risk signals ($names). Treat urgent action demands or payment/credential requests with caution until independently verified.$intensityNote"
        }
    }

    private fun buildSuggestions(
        techniques: List<DetectedTechnique>,
        level: SignalLevel
    ): List<String> {
        val suggestions = linkedSetOf<String>()
        val types = techniques.map { it.technique }.toSet()

        if (level != SignalLevel.LOW) {
            suggestions += "Pause for a few minutes before replying, clicking, sharing, or making a decision."
        }
        if (InfluenceTechniqueType.AUTHORITY in types || InfluenceTechniqueType.FEAR in types) {
            suggestions += "Verify the claim independently through an official website, app, or known phone number—never via links inside the message."
        }
        if (InfluenceTechniqueType.FINANCIAL_MANIPULATION in types) {
            suggestions += "Do not share OTPs, PINs, passwords, or pay upfront fees to unlock rewards or avoid penalties."
            suggestions += "Treat guaranteed high returns or 'risk-free' profit claims with skepticism."
        }
        if (InfluenceTechniqueType.DECEPTIVE_FRAMING in types || InfluenceTechniqueType.UNSUPPORTED_CLAIMS in types) {
            suggestions += "Cross-check headline claims against at least two independent, primary sources."
        }
        if (InfluenceTechniqueType.SOCIAL_PRESSURE in types || InfluenceTechniqueType.FOMO in types || InfluenceTechniqueType.SCARCITY in types) {
            suggestions += "Compare the offer with independent sources and check if the deadline or scarcity is genuine."
        }
        if (InfluenceTechniqueType.EMOTIONAL_PRESSURE in types || InfluenceTechniqueType.GUILT_SHAME_PRESSURE in types) {
            suggestions += "Check whether the sender's identity can be confirmed through a second trusted channel before acting on emotional urgency."
        }
        if (suggestions.isEmpty()) {
            suggestions += "Even when signals are low, confirm unfamiliar senders and links before sharing personal information."
            suggestions += "Keep decision context in mind—short messages or clips can omit important details."
        }
        return suggestions.toList()
    }

    private fun buildReflectionQuestions(techniques: List<DetectedTechnique>): List<String> {
        val questions = linkedSetOf<String>()
        val types = techniques.map { it.technique }.toSet()

        questions += "What is this content trying to make me believe or feel?"
        questions += "What action is it encouraging right now?"
        if (InfluenceTechniqueType.URGENCY in types || InfluenceTechniqueType.FOMO in types || InfluenceTechniqueType.SCARCITY in types) {
            questions += "Is it using urgency to influence my decision before I can verify?"
            questions += "Would I make the same decision after taking time to verify the information?"
        }
        questions += "What evidence supports its claims, and what information might be missing?"
        questions += "Is it presenting alternative perspectives fairly?"
        return questions.take(7)
    }

    private fun buildUserImpact(
        text: String,
        techniques: List<DetectedTechnique>,
        emotionalSignals: List<EmotionalSignalItem>,
        direction: DirectionOfInfluence,
        suggestions: List<String>
    ): UserImpactInfo {
        val types = techniques.map { it.technique }.toSet()

        val emotionalEffect = when {
            emotionalSignals.isNotEmpty() ->
                "On-device screening noticed framing linked to ${emotionalSignals.joinToString(", ") { it.emotion }}, which may make readers feel pressured or reactive."
            InfluenceTechniqueType.URGENCY in types || InfluenceTechniqueType.FEAR in types ->
                "May evoke a sense of alarm or pressure to react before thinking through details."
            InfluenceTechniqueType.FOMO in types || InfluenceTechniqueType.SCARCITY in types ->
                "May spark fear of missing out or impatience to grab an offer."
            else ->
                "No strong emotional pressure cues detected by local rules, though tone and sender context can still shape how it feels."
        }

        val lower = text.lowercase()
        val decisionInfluence = when {
            InfluenceTechniqueType.FINANCIAL_MANIPULATION in types ->
                "Could push you toward sending money, paying an upfront fee, sharing banking credentials, or making an impulsive investment."
            Regex("""\b(https?://|bit\.ly|tinyurl|click|tap\s+the\s+link|verify)\b""").containsMatchIn(lower) ->
                "Could push you to tap an unverified link or enter login/verification details before checking the official site."
            !direction.isUnclear ->
                "Could nudge you toward ${direction.primaryDirection.removePrefix("Encouraging ").replaceFirstChar { it.lowercase() }}."
            else ->
                "No clear impulsive decision push identified locally; still verify before acting on or resharing claims."
        }

        val manipulationTrigger = if (techniques.isEmpty()) {
            "None clearly identified by local pattern rules."
        } else {
            techniques.take(2).joinToString(" + ") { it.displayName }
        }

        val safeAction = suggestions.firstOrNull()
            ?: "Pause, verify the claim or sender through an independent trusted source, and avoid acting under time pressure."

        return UserImpactInfo(
            emotionalEffect = emotionalEffect,
            decisionInfluence = decisionInfluence,
            manipulationTrigger = manipulationTrigger,
            safeAction = safeAction
        )
    }

    private data class RuleMatch(
        val rule: HeuristicRule,
        val start: Int,
        val end: Int,
        val matchedText: String
    )

    companion object {
        const val MAX_CONTENT_LENGTH = 10_000
    }
}
