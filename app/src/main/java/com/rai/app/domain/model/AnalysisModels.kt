package com.rai.app.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class SignalLevel(val label: String, val sortOrder: Int) {
    LOW("Low Signal", 0),
    MODERATE("Moderate Signal", 1),
    ELEVATED("Elevated Signal", 2),
    HIGH("High Signal", 3)
}

@Serializable
enum class AnalysisType(val label: String) {
    TEXT("Text Analysis"),
    LINK("Link Analysis"),
    IMAGE("Image OCR"),
    VIDEO("Video Analysis"),
    AUDIO("Audio Analysis"),
    SHARED("Shared Content")
}

@Serializable
enum class SignalStrength(val label: String) {
    SUBTLE("Subtle Signal"),
    MODERATE("Moderate Signal"),
    STRONG("Strong Signal")
}

@Serializable
enum class InfluenceTechniqueType(
    val displayName: String,
    val shortDescription: String,
    val whyItInfluences: String,
    val uncertaintyExplanation: String
) {
    URGENCY(
        displayName = "Urgency & Time Pressure",
        shortDescription = "Language emphasizing tight deadlines or immediate action.",
        whyItInfluences = "Time pressure narrows attention and makes people act before pausing to verify details.",
        uncertaintyExplanation = "Legitimate alerts (such as event reminders or real security notices) can also mention deadlines."
    ),
    FEAR(
        displayName = "Fear-Based Framing",
        shortDescription = "References to penalties, account suspension, threats, or severe loss.",
        whyItInfluences = "Fear of negative consequences can trigger defensive compliance without independent verification.",
        uncertaintyExplanation = "Genuine policy notices or warnings may describe real consequences; context and sender identity matter."
    ),
    FOMO(
        displayName = "Fear of Missing Out (FOMO)",
        shortDescription = "Framing an opportunity as fleeting or something you will regret skipping.",
        whyItInfluences = "Anticipated regret encourages hasty decisions to avoid feeling left behind.",
        uncertaintyExplanation = "Standard promotional messaging frequently uses FOMO-style framing without malicious intent."
    ),
    SCARCITY(
        displayName = "Scarcity & Exclusivity Claims",
        shortDescription = "Claims of very limited stock, seats, slots, or exclusive eligibility.",
        whyItInfluences = "Perceived scarcity increases subjective value and discourages comparison shopping or second opinions.",
        uncertaintyExplanation = "Inventory or seat limits can be factual in real sales, events, or admissions."
    ),
    SOCIAL_PRESSURE(
        displayName = "Social Proof & Peer Pressure",
        shortDescription = "Appeals suggesting peers, friends, or large crowds have already acted.",
        whyItInfluences = "Humans rely on social consensus as a mental shortcut when evaluating unfamiliar choices.",
        uncertaintyExplanation = "Community adoption statements can be ordinary marketing or factual reporting."
    ),
    AUTHORITY(
        displayName = "Authority-Referenced Framing",
        shortDescription = "Mentions of banks, government agencies, compliance teams, or official mandates.",
        whyItInfluences = "People tend to defer quickly to institutional or official-sounding sources.",
        uncertaintyExplanation = "Real institutions also send official notices. Authority wording alone never proves fraud or authenticity."
    ),
    EMOTIONAL_PRESSURE(
        displayName = "Appeal to Emotion & Manipulation Cues",
        shortDescription = "Emotionally charged appeals designed to elicit strong sympathy, outrage, or anxiety.",
        whyItInfluences = "Strong emotional framing can bypass analytical evaluation and push toward reactive action.",
        uncertaintyExplanation = "Personal stories, advocacy, and expressive media naturally use emotional language."
    ),
    GUILT_SHAME_PRESSURE(
        displayName = "Guilt or Shame Pressure",
        shortDescription = "Framing that implies moral failure, disloyalty, or shame if the audience does not comply.",
        whyItInfluences = "Guilt and shame motivate compliance to relieve discomfort or preserve self-image.",
        uncertaintyExplanation = "Interpersonal disagreements or charitable appeals may use strong moral phrasing without deceptive intent."
    ),
    FINANCIAL_MANIPULATION(
        displayName = "Financial Persuasion & Risk Signals",
        shortDescription = "Unrealistic returns, upfront fees for prizes, or urgent payment/credential requests.",
        whyItInfluences = "Outsized reward promises or fear of financial loss distort normal risk assessment.",
        uncertaintyExplanation = "Financial terms may appear in legitimate discussions, news, or educational content."
    ),
    IDEOLOGICAL_PERSUASION(
        displayName = "Political or Ideological Framing",
        shortDescription = "Sweeping ideological slogans, partisan framing, or calls to adopt a political stance.",
        whyItInfluences = "Identity-aligned framing encourages viewers to accept claims based on group alignment rather than evidence.",
        uncertaintyExplanation = "Political speech, civic commentary, and opinion pieces legitimately express viewpoints and persuasion."
    ),
    SELECTIVE_FRAMING(
        displayName = "Selective Presentation",
        shortDescription = "Highlighting one-sided benefits or anecdotes while omitting trade-offs or counter-evidence.",
        whyItInfluences = "Presenting only one side creates an impression of consensus or zero downside.",
        uncertaintyExplanation = "Short-form videos and summaries naturally omit nuance due to time limits."
    ),
    UNSUPPORTED_CLAIMS(
        displayName = "Unsupported Claims",
        shortDescription = "Strong factual or causal assertions stated without verifiable sources or data.",
        whyItInfluences = "Confident assertions without citations can be mistaken for established fact.",
        uncertaintyExplanation = "Casual speech and brief clips often omit citations even when the speaker believes a claim is true."
    ),
    FALSE_CERTAINTY(
        displayName = "False Certainty & Absolutes",
        shortDescription = "Absolute guarantees ('100% proven', 'always', 'never fails') on uncertain outcomes.",
        whyItInfluences = "Certainty language suppresses skepticism and reduces perceived risk.",
        uncertaintyExplanation = "Conversational exaggeration and hyperbole are common in everyday speech."
    ),
    REPEATED_NARRATIVE(
        displayName = "Repeated Narrative Patterns",
        shortDescription = "Repetitive slogans or recurring talking points reinforced within the message.",
        whyItInfluences = "Repetition increases familiarity, which can increase perceived truthfulness (illusory truth effect).",
        uncertaintyExplanation = "Speakers frequently repeat key points for clarity or emphasis in speeches and tutorials."
    ),
    CALL_TO_ACTION_PRESSURE(
        displayName = "Call-to-Action Pressure",
        shortDescription = "Directives urging viewers to buy, subscribe, share, click, or follow immediately.",
        whyItInfluences = "Clear, repeated directives lower friction and guide audience behavior directly.",
        uncertaintyExplanation = "Creators and businesses routinely include calls to action without malicious intent."
    ),
    PERSUASIVE_STORYTELLING(
        displayName = "Persuasive Storytelling",
        shortDescription = "Personal transformation or cautionary anecdotes used to steer conclusions.",
        whyItInfluences = "Vivid personal stories feel relatable and carry more emotional weight than statistics.",
        uncertaintyExplanation = "Genuine personal experiences and testimonials naturally follow narrative arcs."
    ),
    US_VERSUS_THEM(
        displayName = "Us-Versus-Them Framing",
        shortDescription = "Dividing audiences into an in-group ('we/truth-seekers') against an adversarial out-group.",
        whyItInfluences = "In-group polarization fosters solidarity and discourages listening to outside perspectives.",
        uncertaintyExplanation = "Debates, sports, and social commentary often contrast groups rhetorically."
    ),
    DECEPTIVE_FRAMING(
        displayName = "Misleading Framing & Deceptive Marketing",
        shortDescription = "Clickbait hooks, hidden-secret claims, prize lures, or misleading calls to action.",
        whyItInfluences = "Ambiguous hooks and hidden conditions steer users toward unverified decisions.",
        uncertaintyExplanation = "Marketing hooks and attention-grabbing titles can sound sensational without fraudulent intent."
    ),
    SYNTHETIC_STYLE_INDICATORS(
        displayName = "Synthetic / Template Style Cues",
        shortDescription = "Stylistic markers sometimes seen in templated or AI-assisted persuasive writing.",
        whyItInfluences = "Polished, repetitive persuasive structures can make fabricated messages appear credible.",
        uncertaintyExplanation = "Uncertain indicator: AI-generated or synthetic authorship CANNOT be reliably determined from text alone."
    )
}

@Serializable
enum class AnalysisProviderMode(val label: String) {
    LOCAL_HEURISTIC("On-Device Heuristic Engine"),
    EXTERNAL_AI("External AI Provider (Schema-Validated)"),
    GEMINI_BACKEND("Google Gemini AI (Secure Backend)")
}

@Serializable
data class EvidenceSpan(
    val startIndex: Int,
    val endIndex: Int,
    val matchedText: String,
    val technique: InfluenceTechniqueType,
    val ruleReason: String
)

@Serializable
data class DetectedTechnique(
    val technique: InfluenceTechniqueType,
    val displayName: String,
    val shortDescription: String,
    val evidence: List<String>,
    val whyItInfluences: String,
    val signalStrength: SignalStrength,
    val uncertaintyExplanation: String,
    val weightScore: Int,
    val contextNote: String = ""
)

@Serializable
data class DirectionOfInfluence(
    val primaryDirection: String,
    val secondaryDirections: List<String> = emptyList(),
    val supportingEvidence: List<String> = emptyList(),
    val alternativeInterpretations: List<String> = emptyList(),
    val isUnclear: Boolean = false
)

@Serializable
data class EmotionalSignalItem(
    val emotion: String,
    val evidence: List<String> = emptyList(),
    val framingNote: String
)

@Serializable
enum class ClaimCategory(val label: String) {
    DIRECT_STATEMENT("Direct Statement"),
    OPINION("Opinion / Value Judgment"),
    PREDICTION("Prediction"),
    UNVERIFIED_CLAIM("Unverified Claim"),
    REQUIRES_VERIFICATION("Requires External Verification")
}

@Serializable
data class ClaimAnalysisItem(
    val statement: String,
    val category: ClaimCategory,
    val note: String
)

@Serializable
data class PersuasiveStructureInfo(
    val stages: List<String> = emptyList(),
    val explanation: String = ""
)

@Serializable
data class MediaProcessingSummary(
    val mediaTypeLabel: String,
    val durationFormatted: String? = null,
    val mediaProcessingStatus: String,
    val transcriptionStatus: String,
    val visualAnalysisStatus: String,
    val transcriptText: String? = null,
    val visualOcrText: String? = null,
    val sampledFrameCount: Int = 0,
    val analyzedModalities: List<String> = emptyList(),
    val unavailableModalities: List<String> = emptyList()
)

@Serializable
data class UserImpactInfo(
    val emotionalEffect: String = "",
    val decisionInfluence: String = "",
    val manipulationTrigger: String = "",
    val safeAction: String = ""
)

@Serializable
data class InfluenceReportDetails(
    val whatContentIsSaying: String,
    val directionOfInfluence: DirectionOfInfluence,
    val emotionalSignals: List<EmotionalSignalItem> = emptyList(),
    val claimsAndEvidence: List<ClaimAnalysisItem> = emptyList(),
    val persuasiveStructure: PersuasiveStructureInfo? = null,
    val mediaSummary: MediaProcessingSummary? = null,
    val userImpact: UserImpactInfo? = null
)

@Serializable
data class ContentOverviewInfo(
    val contentType: String = "Text",
    val platform: String = "Direct Input",
    val contentSummary: String = "",
    val mainMessage: String = "",
    val keyPoints: List<String> = emptyList()
)

@Serializable
data class IntentAndInfluenceInfo(
    val communicationObjective: String = "",
    val primaryInfluenceDirection: String = "",
    val secondaryDirections: List<String> = emptyList(),
    val intendedAudience: String = "",
    val emotionalTriggers: List<String> = emptyList(),
    val psychologicalPressureIndicators: List<String> = emptyList(),
    val alternativeInterpretations: List<String> = emptyList()
)

@Serializable
data class ManipulationIndicatorItem(
    val indicator: String,
    val severity: String = "MODERATE",
    val evidence: String = "",
    val explanation: String = ""
)

@Serializable
data class FactClaimItem(
    val statement: String,
    val category: String = "UNVERIFIED",
    val verificationGuidance: String = ""
)

@Serializable
data class FactAndClaimAnalysisInfo(
    val verifiableClaims: List<FactClaimItem> = emptyList(),
    val missingContext: List<String> = emptyList(),
    val canAndCannotVerifyNote: String = "",
    val externalReferences: List<String> = emptyList()
)

@Serializable
data class VisualAnalysisInfo(
    val isAvailable: Boolean = false,
    val importantScenes: List<String> = emptyList(),
    val visualContext: String = "Not applicable for text-only content.",
    val visibleText: List<String> = emptyList(),
    val relevantElements: List<String> = emptyList()
)

@Serializable
data class AudioAnalysisInfo(
    val isAvailable: Boolean = false,
    val spokenSummary: String = "Not applicable for content without audio.",
    val importantStatements: List<String> = emptyList(),
    val audioVisualRelationship: String = "",
    val vocalOrEmotionalCues: String = ""
)

@Serializable
data class FinalAssessmentInfo(
    val overallAssessment: String = "",
    val keyWarningSigns: List<String> = emptyList(),
    val whatToVerify: List<String> = emptyList(),
    val recommendedActions: List<String> = emptyList(),
    val reflectionQuestions: List<String> = emptyList(),
    val confidenceAndLimitations: List<String> = emptyList()
)

@Serializable
data class ComprehensiveAnalysisReport(
    val contentOverview: ContentOverviewInfo,
    val intentAndInfluence: IntentAndInfluenceInfo,
    val manipulationIndicators: List<ManipulationIndicatorItem> = emptyList(),
    val factAndClaimAnalysis: FactAndClaimAnalysisInfo = FactAndClaimAnalysisInfo(),
    val visualAnalysis: VisualAnalysisInfo = VisualAnalysisInfo(),
    val audioAnalysis: AudioAnalysisInfo = AudioAnalysisInfo(),
    val finalAssessment: FinalAssessmentInfo = FinalAssessmentInfo(),
    val userImpact: UserImpactInfo? = null,
    val modelName: String? = null,
    val cached: Boolean = false
)

@Serializable
data class AnalysisResult(
    val id: String = UUID.randomUUID().toString(),
    val originalContent: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val analysisType: AnalysisType = AnalysisType.TEXT,
    val overallSignalLevel: SignalLevel,
    val totalSignalScore: Int,
    val summary: String,
    val detectedTechniques: List<DetectedTechnique>,
    val evidenceSpans: List<EvidenceSpan>,
    val suggestions: List<String>,
    val reflectionQuestions: List<String>,
    val providerMode: AnalysisProviderMode,
    val providerDescription: String,
    val signalStrengthDescription: String,
    val limitations: List<String> = DEFAULT_LIMITATIONS,
    val isSavedToHistory: Boolean = false,
    val sourceLabel: String? = null,
    val reportDetails: InfluenceReportDetails? = null,
    val comprehensiveReport: ComprehensiveAnalysisReport? = null,
    val isAiGenerated: Boolean = false
) {
    companion object {
        val DEFAULT_LIMITATIONS = listOf(
            "This is an automated, AI/heuristic-assisted analysis for awareness only.",
            "Signal strength indicates detected linguistic patterns, NOT certainty or probability of fraud.",
            "The analysis may produce false positives or miss subtle context.",
            "Sender identity, relationship, and surrounding context can completely change interpretation.",
            "RAI cannot evaluate psychological states, intent, or diagnose manipulation definitively."
        )
    }
}

@Serializable
enum class IndicatorSeverity(val label: String) {
    INFO("Informational"),
    NOTICE("Notable Pattern"),
    CAUTION("Elevated Caution")
}

@Serializable
data class UrlIndicator(
    val title: String,
    val description: String,
    val severity: IndicatorSeverity,
    val matchedSegment: String? = null
)

@Serializable
data class UrlAnalysisResult(
    val id: String = UUID.randomUUID().toString(),
    val originalUrl: String,
    val normalizedUrl: String,
    val scheme: String,
    val isHttps: Boolean,
    val host: String,
    val registeredDomainGuess: String,
    val subdomainCount: Int,
    val port: Int?,
    val pathAndQuery: String,
    val hasPunycode: Boolean,
    val isIpAddressHost: Boolean,
    val isShortenedUrl: Boolean,
    val isSocialMediaLink: Boolean = false,
    val platformName: String? = null,
    val indicators: List<UrlIndicator>,
    val overallSignalLevel: SignalLevel,
    val explanation: String,
    val recommendations: List<String>,
    val limitations: List<String>,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isSavedToHistory: Boolean = false,
    val backendAccessible: Boolean? = null,
    val accessMode: String? = null,
    val fullVideoAnalyzed: Boolean = false,
    val restrictedReason: String? = null,
    val suggestedAlternatives: List<String> = emptyList(),
    val comprehensiveReport: ComprehensiveAnalysisReport? = null
)

@Serializable
data class TechniqueFrequency(
    val technique: InfluenceTechniqueType,
    val count: Int,
    val percentageOfAnalyses: Float
)

@Serializable
data class SignalTrendPoint(
    val timestampMillis: Long,
    val signalLevel: SignalLevel,
    val score: Int,
    val label: String
)

@Serializable
data class PatternInsightSummary(
    val totalSavedAnalyses: Int,
    val topTechniques: List<TechniqueFrequency>,
    val recurringCallsToAction: List<String>,
    val signalLevelCounts: Map<SignalLevel, Int>,
    val trendPoints: List<SignalTrendPoint>,
    val summaryStatement: String,
    val ethicsDisclaimer: String
)
