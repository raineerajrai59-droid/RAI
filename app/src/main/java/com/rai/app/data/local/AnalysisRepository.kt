package com.rai.app.data.local

import com.rai.app.domain.model.AnalysisProviderMode
import com.rai.app.domain.model.AnalysisResult
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.IndicatorSeverity
import com.rai.app.domain.model.SignalLevel
import com.rai.app.domain.model.UrlAnalysisResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class SavedAnalysisRecord(
    val analysisResult: AnalysisResult,
    val urlAnalysisResult: UrlAnalysisResult? = null
)

class AnalysisRepository(
    private val dao: AnalysisDao
) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun observeAllRecords(): Flow<List<SavedAnalysisRecord>> {
        return dao.observeAll().map { entities ->
            entities.mapNotNull { decodeEntity(it) }
        }
    }

    fun observeAllAnalyses(): Flow<List<AnalysisResult>> {
        return observeAllRecords().map { list -> list.map { it.analysisResult } }
    }

    fun observeRecentAnalyses(limit: Int = 5): Flow<List<SavedAnalysisRecord>> {
        return dao.observeRecent(limit).map { entities ->
            entities.mapNotNull { decodeEntity(it) }
        }
    }

    fun observeCount(): Flow<Int> = dao.observeCount()

    suspend fun getRecordById(id: String): SavedAnalysisRecord? = withContext(Dispatchers.IO) {
        dao.getById(id)?.let { decodeEntity(it) }
    }

    suspend fun saveAnalysis(result: AnalysisResult) = withContext(Dispatchers.IO) {
        val saved = result.copy(isSavedToHistory = true)
        val preview = saved.originalContent
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(140)
        val primaryCategory = saved.detectedTechniques.firstOrNull()?.displayName ?: "General / Low Signal"

        val entity = AnalysisEntity(
            id = saved.id,
            timestampMillis = saved.timestampMillis,
            contentPreview = preview,
            originalContent = saved.originalContent,
            analysisType = saved.analysisType.name,
            overallSignalLevel = saved.overallSignalLevel.name,
            totalSignalScore = saved.totalSignalScore,
            primaryCategory = primaryCategory,
            providerMode = saved.providerMode.name,
            payloadJson = json.encodeToString(saved),
            urlDetailJson = null
        )
        dao.insert(entity)
    }

    suspend fun saveUrlAnalysis(urlResult: UrlAnalysisResult) = withContext(Dispatchers.IO) {
        val savedUrl = urlResult.copy(isSavedToHistory = true)
        val score = when (savedUrl.overallSignalLevel) {
            SignalLevel.LOW -> 8
            SignalLevel.MODERATE -> 20
            SignalLevel.ELEVATED -> 36
            SignalLevel.HIGH -> 58
        }
        val mappedAnalysis = AnalysisResult(
            id = savedUrl.id,
            originalContent = savedUrl.originalUrl,
            timestampMillis = savedUrl.timestampMillis,
            analysisType = AnalysisType.LINK,
            overallSignalLevel = savedUrl.overallSignalLevel,
            totalSignalScore = score,
            summary = savedUrl.explanation,
            detectedTechniques = emptyList(),
            evidenceSpans = emptyList(),
            suggestions = savedUrl.recommendations,
            reflectionQuestions = listOf(
                "Do I recognize the rightmost registered domain (${savedUrl.registeredDomainGuess})?",
                "Did I expect to receive this link right now?"
            ),
            providerMode = AnalysisProviderMode.LOCAL_HEURISTIC,
            providerDescription = "On-Device Local URL Inspector",
            signalStrengthDescription = "${savedUrl.overallSignalLevel.label} (${savedUrl.indicators.count { it.severity == IndicatorSeverity.CAUTION }} caution cues)",
            limitations = savedUrl.limitations,
            isSavedToHistory = true
        )

        val entity = AnalysisEntity(
            id = savedUrl.id,
            timestampMillis = savedUrl.timestampMillis,
            contentPreview = savedUrl.originalUrl.take(140),
            originalContent = savedUrl.originalUrl,
            analysisType = AnalysisType.LINK.name,
            overallSignalLevel = savedUrl.overallSignalLevel.name,
            totalSignalScore = score,
            primaryCategory = "Link Structure (${savedUrl.registeredDomainGuess})",
            providerMode = AnalysisProviderMode.LOCAL_HEURISTIC.name,
            payloadJson = json.encodeToString(mappedAnalysis),
            urlDetailJson = json.encodeToString(savedUrl)
        )
        dao.insert(entity)
    }

    suspend fun deleteById(id: String) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        dao.deleteAll()
    }

    suspend fun exportSavedAnalysesJson(): String = withContext(Dispatchers.IO) {
        val records = dao.getAllSnapshot().mapNotNull { decodeEntity(it) }
        serializeRecordsForExport(records)
    }

    fun serializeRecordsForExport(records: List<SavedAnalysisRecord>): String {
        val exportPayload = records.map { it.analysisResult }
        return json.encodeToString(exportPayload)
    }

    private fun decodeEntity(entity: AnalysisEntity): SavedAnalysisRecord? {
        val analysis = runCatching {
            json.decodeFromString<AnalysisResult>(entity.payloadJson).copy(isSavedToHistory = true)
        }.getOrNull() ?: return null

        val urlDetail = entity.urlDetailJson?.let { raw ->
            runCatching { json.decodeFromString<UrlAnalysisResult>(raw).copy(isSavedToHistory = true) }.getOrNull()
        }

        return SavedAnalysisRecord(
            analysisResult = analysis,
            urlAnalysisResult = urlDetail
        )
    }
}
