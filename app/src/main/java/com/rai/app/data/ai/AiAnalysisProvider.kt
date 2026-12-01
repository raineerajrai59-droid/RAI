package com.rai.app.data.ai

import com.rai.app.domain.model.AnalysisResult
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.MediaProcessingSummary

/**
 * Modular provider abstraction so AI engines (local heuristics, OpenAI-compatible, Gemini, etc.)
 * can be swapped without rewriting application logic.
 */
interface AiAnalysisProvider {
    val providerId: String
    val displayName: String
    val requiresNetwork: Boolean

    suspend fun analyze(
        content: String,
        analysisType: AnalysisType,
        sourceLabel: String? = null,
        mediaSummary: MediaProcessingSummary? = null
    ): Result<AnalysisResult>
}
