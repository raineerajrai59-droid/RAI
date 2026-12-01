package com.rai.app.di

import android.content.Context
import com.rai.app.data.ai.AnalysisCoordinator
import com.rai.app.data.ai.ExternalLlmProvider
import com.rai.app.data.ai.RaiBackendClient
import com.rai.app.data.local.AnalysisRepository
import com.rai.app.data.local.RaiDatabase
import com.rai.app.data.media.AudioExtractor
import com.rai.app.data.media.ExternalAudioTranscriptionProvider
import com.rai.app.data.media.MediaMetadataInspector
import com.rai.app.data.media.MultimediaPipelineCoordinator
import com.rai.app.data.media.VideoFrameSampler
import com.rai.app.data.ocr.OcrTextExtractor
import com.rai.app.data.preferences.UserPreferencesRepository
import com.rai.app.data.security.ApiKeyStore
import com.rai.app.data.security.KeystoreApiKeyStore
import com.rai.app.data.share.SharedContentImporter
import com.rai.app.domain.engine.HeuristicContentAnalyzer
import com.rai.app.domain.engine.PatternInsightsEngine
import com.rai.app.domain.engine.UrlAnalyzer
import com.rai.app.domain.model.AnalysisResult
import com.rai.app.domain.model.UrlAnalysisResult
import com.rai.app.domain.share.PendingSharePayload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

class RaiAppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: RaiDatabase by lazy { RaiDatabase.create(appContext) }
    val analysisRepository: AnalysisRepository by lazy { AnalysisRepository(database.analysisDao()) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(appContext) }
    val apiKeyStore: ApiKeyStore by lazy { KeystoreApiKeyStore(appContext) }

    val heuristicAnalyzer: HeuristicContentAnalyzer by lazy { HeuristicContentAnalyzer() }
    val urlAnalyzer: UrlAnalyzer by lazy { UrlAnalyzer() }
    val patternInsightsEngine: PatternInsightsEngine by lazy { PatternInsightsEngine() }
    val ocrTextExtractor: OcrTextExtractor by lazy { OcrTextExtractor(appContext) }

    val mediaMetadataInspector: MediaMetadataInspector by lazy { MediaMetadataInspector(appContext) }
    val videoFrameSampler: VideoFrameSampler by lazy { VideoFrameSampler(appContext, ocrTextExtractor) }
    val audioExtractor: AudioExtractor by lazy { AudioExtractor(appContext) }

    val sharedContentImporter: SharedContentImporter by lazy {
        SharedContentImporter(appContext, mediaMetadataInspector)
    }

    val backendClient: RaiBackendClient by lazy {
        RaiBackendClient(
            preferencesProvider = { preferencesRepository.preferencesFlow.first() }
        )
    }

    val externalLlmProvider: ExternalLlmProvider by lazy {
        ExternalLlmProvider(
            preferencesProvider = { preferencesRepository.preferencesFlow.first() },
            apiKeyStore = apiKeyStore
        )
    }

    val externalAudioTranscriber: ExternalAudioTranscriptionProvider by lazy {
        ExternalAudioTranscriptionProvider(
            context = appContext,
            preferencesProvider = { preferencesRepository.preferencesFlow.first() },
            apiKeyStore = apiKeyStore
        )
    }

    val analysisCoordinator: AnalysisCoordinator by lazy {
        AnalysisCoordinator(
            heuristicAnalyzer = heuristicAnalyzer,
            externalLlmProvider = externalLlmProvider,
            preferencesProvider = { preferencesRepository.preferencesFlow.first() },
            apiKeyStore = apiKeyStore,
            backendClient = backendClient
        )
    }

    val multimediaPipeline: MultimediaPipelineCoordinator by lazy {
        MultimediaPipelineCoordinator(
            mediaMetadataInspector = mediaMetadataInspector,
            videoFrameSampler = videoFrameSampler,
            audioExtractor = audioExtractor,
            audioTranscriber = externalAudioTranscriber,
            ocrTextExtractor = ocrTextExtractor,
            urlAnalyzer = urlAnalyzer,
            analysisCoordinator = analysisCoordinator,
            backendClient = backendClient,
            appContext = appContext
        )
    }

    // Ephemeral session holder for viewing results without forcing persistence when history is disabled
    private val _sessionAnalysisResult = MutableStateFlow<AnalysisResult?>(null)
    val sessionAnalysisResult: StateFlow<AnalysisResult?> = _sessionAnalysisResult.asStateFlow()

    private val _sessionFallbackNotice = MutableStateFlow<String?>(null)
    val sessionFallbackNotice: StateFlow<String?> = _sessionFallbackNotice.asStateFlow()

    private val _sessionUrlResult = MutableStateFlow<UrlAnalysisResult?>(null)
    val sessionUrlResult: StateFlow<UrlAnalysisResult?> = _sessionUrlResult.asStateFlow()

    private val _pendingSharePayload = MutableStateFlow<PendingSharePayload?>(null)
    val pendingSharePayload: StateFlow<PendingSharePayload?> = _pendingSharePayload.asStateFlow()

    fun setSessionResult(result: AnalysisResult, fallbackNotice: String? = null) {
        _sessionAnalysisResult.value = result
        _sessionFallbackNotice.value = fallbackNotice
    }

    fun setSessionUrlResult(result: UrlAnalysisResult) {
        _sessionUrlResult.value = result
    }

    fun setPendingShare(payload: PendingSharePayload?) {
        _pendingSharePayload.value = payload
        if (payload == null) {
            sharedContentImporter.clearCachedImports()
        }
    }

    fun clearEphemeralSession() {
        _sessionAnalysisResult.value = null
        _sessionFallbackNotice.value = null
        _sessionUrlResult.value = null
        setPendingShare(null)
    }
}
