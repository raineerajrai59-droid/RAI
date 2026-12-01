package com.rai.app.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rai.app.data.ai.BackendHealthStatus
import com.rai.app.data.local.SavedAnalysisRecord
import com.rai.app.data.media.MediaMetadataInspector
import com.rai.app.data.media.MultimediaExecutionResult
import com.rai.app.data.media.PipelineStageItem
import com.rai.app.data.media.StageExecutionStatus
import com.rai.app.data.preferences.ExternalAiProviderType
import com.rai.app.data.preferences.ThemePreference
import com.rai.app.data.preferences.UserPreferences
import com.rai.app.data.preferences.UserPreferencesRepository
import com.rai.app.di.RaiAppContainer
import com.rai.app.domain.model.AnalysisResult
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.PatternInsightSummary
import com.rai.app.domain.model.SignalLevel
import com.rai.app.domain.model.UrlAnalysisResult
import com.rai.app.domain.share.PendingSharePayload
import com.rai.app.domain.share.ShareContentParser
import com.rai.app.service.NotificationSignalAlert
import com.rai.app.service.RaiNotificationListenerService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RaiViewModelFactory<T : ViewModel>(private val creator: () -> T) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
}

class MainViewModel(private val container: RaiAppContainer) : ViewModel() {

    val preferences: StateFlow<UserPreferences?> = container.preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val pendingShare: StateFlow<PendingSharePayload?> = container.pendingSharePayload

    fun completeOnboarding() {
        viewModelScope.launch {
            container.preferencesRepository.setOnboardingCompleted(true)
        }
    }

    fun setPendingShare(payload: PendingSharePayload?) {
        container.setPendingShare(payload)
    }
}

data class HomeUiState(
    val inputText: String = "",
    val recentRecords: List<SavedAnalysisRecord> = emptyList(),
    val savedCount: Int = 0,
    val topInsightHeadline: String? = null,
    val historyEnabled: Boolean = true,
    val externalAiConfigured: Boolean = false,
    val isAnalyzing: Boolean = false,
    val errorMessage: String? = null
)

class HomeViewModel(private val container: RaiAppContainer) : ViewModel() {

    private val _inputText = MutableStateFlow("")
    private val _isAnalyzing = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        _inputText,
        container.analysisRepository.observeRecentAnalyses(4),
        container.analysisRepository.observeAllAnalyses(),
        container.preferencesRepository.preferencesFlow,
        combine(_isAnalyzing, _errorMessage) { loading, err -> loading to err }
    ) { text, recent, allSaved, prefs, (loading, err) ->
        val insights = container.patternInsightsEngine.summarize(allSaved)
        val topTech = insights.topTechniques.firstOrNull()
        val topLine = if (topTech != null) {
            "${topTech.technique.displayName} (${topTech.count} saved)"
        } else null

        HomeUiState(
            inputText = text,
            recentRecords = recent,
            savedCount = allSaved.size,
            topInsightHeadline = topLine,
            historyEnabled = prefs.historyStorageEnabled,
            externalAiConfigured = prefs.useGeminiBackend,
            isAnalyzing = loading,
            errorMessage = err
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun updateInput(text: String) {
        _inputText.value = text
        _errorMessage.value = null
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun analyzeQuickText(onResultReady: () -> Unit) {
        val text = _inputText.value.trim()
        if (text.isEmpty()) {
            _errorMessage.value = "Paste or type a message first to analyze."
            return
        }
        runAnalysis(text = text, sourceLabel = null, onResultReady = onResultReady)
    }

    private fun runAnalysis(
        text: String,
        sourceLabel: String?,
        onResultReady: () -> Unit
    ) {
        viewModelScope.launch {
            _isAnalyzing.value = true
            _errorMessage.value = null
            val outcome = container.analysisCoordinator.analyzeContent(
                content = text,
                analysisType = AnalysisType.TEXT,
                useExternalAiIfReady = true,
                sourceLabel = sourceLabel
            )
            _isAnalyzing.value = false
            outcome.onSuccess { coordinated ->
                var finalResult = coordinated.result
                val prefs = container.preferencesRepository.preferencesFlow.first()
                if (prefs.historyStorageEnabled) {
                    container.analysisRepository.saveAnalysis(finalResult)
                    finalResult = finalResult.copy(isSavedToHistory = true)
                }
                container.setSessionResult(finalResult, coordinated.fallbackNotice)
                onResultReady()
            }.onFailure { err ->
                _errorMessage.value = err.message ?: "Unable to complete analysis."
            }
        }
    }
}

data class ContentAnalysisUiState(
    val inputText: String = "",
    val useExternalAi: Boolean = false,
    val externalAiAvailable: Boolean = false,
    val externalAiProviderLabel: String = "Not configured",
    val isAnalyzing: Boolean = false,
    val errorMessage: String? = null
)

class ContentAnalysisViewModel(private val container: RaiAppContainer) : ViewModel() {

    private val _state = MutableStateFlow(ContentAnalysisUiState())
    val uiState: StateFlow<ContentAnalysisUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            container.preferencesRepository.preferencesFlow.collect { prefs ->
                val ready = prefs.useGeminiBackend
                _state.update {
                    it.copy(
                        externalAiAvailable = ready,
                        useExternalAi = ready,
                        externalAiProviderLabel = if (ready) {
                            "Google Gemini AI (Secure Backend)"
                        } else {
                            "On-Device Heuristic Engine"
                        }
                    )
                }
            }
        }
    }

    fun updateText(text: String) {
        _state.update {
            it.copy(
                inputText = text,
                errorMessage = null
            )
        }
    }

    fun setUseExternalAi(enabled: Boolean) {
        _state.update { it.copy(useExternalAi = enabled) }
    }

    fun clearInput() {
        _state.update {
            it.copy(
                inputText = "",
                errorMessage = null
            )
        }
    }

    fun analyze(onResultReady: () -> Unit) {
        val current = _state.value
        val trimmed = current.inputText.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(errorMessage = "Please enter or paste content to analyze.") }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isAnalyzing = true, errorMessage = null) }
            val outcome = container.analysisCoordinator.analyzeContent(
                content = trimmed,
                analysisType = AnalysisType.TEXT,
                useExternalAiIfReady = current.useExternalAi,
                sourceLabel = null
            )
            _state.update { it.copy(isAnalyzing = false) }
            outcome.onSuccess { coordinated ->
                var result = coordinated.result
                val prefs = container.preferencesRepository.preferencesFlow.first()
                if (prefs.historyStorageEnabled) {
                    container.analysisRepository.saveAnalysis(result)
                    result = result.copy(isSavedToHistory = true)
                }
                container.setSessionResult(result, coordinated.fallbackNotice)
                onResultReady()
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.message ?: "Analysis failed.") }
            }
        }
    }
}

data class ResultScreenUiState(
    val result: AnalysisResult? = null,
    val fallbackNotice: String? = null,
    val isLoading: Boolean = false,
    val statusBanner: String? = null
)

class AnalysisResultViewModel(private val container: RaiAppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(ResultScreenUiState())
    val uiState: StateFlow<ResultScreenUiState> = _uiState.asStateFlow()

    fun loadResult(recordId: String?) {
        if (recordId.isNullOrBlank()) {
            _uiState.value = ResultScreenUiState(
                result = container.sessionAnalysisResult.value,
                fallbackNotice = container.sessionFallbackNotice.value,
                isLoading = false
            )
            return
        }

        viewModelScope.launch {
            _uiState.value = ResultScreenUiState(isLoading = true)
            val record = container.analysisRepository.getRecordById(recordId)
            _uiState.value = ResultScreenUiState(
                result = record?.analysisResult ?: container.sessionAnalysisResult.value,
                fallbackNotice = null,
                isLoading = false
            )
        }
    }

    fun saveCurrentToHistory() {
        val current = _uiState.value.result ?: return
        viewModelScope.launch {
            container.analysisRepository.saveAnalysis(current)
            val saved = current.copy(isSavedToHistory = true)
            container.setSessionResult(saved, _uiState.value.fallbackNotice)
            _uiState.update {
                it.copy(
                    result = saved,
                    statusBanner = "Saved to local analysis history."
                )
            }
        }
    }

    fun buildShareSummaryText(result: AnalysisResult): String = buildString {
        appendLine("RAI — Influence Signal Summary")
        appendLine("Overall Signal Level: ${result.overallSignalLevel.label}")
        appendLine("Analysis Method: ${result.providerMode.label}")
        result.reportDetails?.directionOfInfluence?.let { dir ->
            appendLine("Direction of Influence: ${dir.primaryDirection}")
        }
        appendLine()
        appendLine("Summary: ${result.summary}")
        if (result.detectedTechniques.isNotEmpty()) {
            appendLine()
            appendLine("Observed Signals:")
            result.detectedTechniques.forEach { t ->
                appendLine("- ${t.displayName} (${t.signalStrength.label})")
            }
        }
        appendLine()
        appendLine("Note: Automated awareness signals only—not a definitive judgment of intent or safety.")
    }
}

data class LinkAnalysisUiState(
    val urlInput: String = "",
    val result: UrlAnalysisResult? = null,
    val isInspecting: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

class LinkAnalysisViewModel(private val container: RaiAppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LinkAnalysisUiState(
            urlInput = container.sessionUrlResult.value?.originalUrl.orEmpty(),
            result = container.sessionUrlResult.value
        )
    )
    val uiState: StateFlow<LinkAnalysisUiState> = _uiState.asStateFlow()

    fun updateUrl(url: String) {
        _uiState.update { it.copy(urlInput = url, errorMessage = null, statusMessage = null) }
    }

    fun loadFromRecordId(recordId: String?) {
        if (recordId.isNullOrBlank()) return
        viewModelScope.launch {
            val record = container.analysisRepository.getRecordById(recordId)
            val urlRes = record?.urlAnalysisResult
            if (urlRes != null) {
                _uiState.update {
                    it.copy(urlInput = urlRes.originalUrl, result = urlRes, errorMessage = null)
                }
            }
        }
    }

    fun inspectUrl() {
        val raw = _uiState.value.urlInput.trim()
        if (_uiState.value.isInspecting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isInspecting = true, errorMessage = null, statusMessage = null) }
            val inspected = container.urlAnalyzer.analyze(raw)
            if (inspected.isFailure) {
                _uiState.update {
                    it.copy(
                        isInspecting = false,
                        errorMessage = inspected.exceptionOrNull()?.message ?: "Unable to parse URL."
                    )
                }
                return@launch
            }

            var finalRes = inspected.getOrThrow()
            var backendStatusMsg: String? = null
            val prefs = container.preferencesRepository.preferencesFlow.first()

            if (prefs.useGeminiBackend) {
                val backendRes = container.backendClient.analyzeLink(finalRes.normalizedUrl)
                backendRes.onSuccess { outcome ->
                    val bannerNote = when (outcome.accessMode) {
                        "full_video" -> "Full Video Analysis: Gemini analyzed the retrieved public video stream."
                        "transcript_based" -> "Transcript-Based Analysis: Based on public captions/transcript only (video frames were not processed)."
                        else -> "Public Metadata Only: Actual video stream was not accessible."
                    }
                    finalRes = finalRes.copy(
                        platformName = outcome.platform.takeIf { it.isNotBlank() } ?: finalRes.platformName,
                        backendAccessible = outcome.accessible,
                        accessMode = outcome.accessMode,
                        fullVideoAnalyzed = outcome.fullVideoAnalyzed,
                        restrictedReason = outcome.reason,
                        suggestedAlternatives = outcome.alternatives,
                        comprehensiveReport = outcome.report,
                        explanation = if (outcome.accessible && outcome.report != null) {
                            outcome.report.contentOverview.contentSummary.ifBlank { finalRes.explanation }
                        } else if (!outcome.accessible && !outcome.reason.isNullOrBlank()) {
                            "${finalRes.explanation} ${outcome.reason}"
                        } else {
                            finalRes.explanation
                        }
                    )
                    backendStatusMsg = if (outcome.accessible) bannerNote else "Restricted link (${outcome.platform}): upload media or paste text instead."
                }.onFailure { err ->
                    backendStatusMsg = "Gemini backend link check unavailable (${err.message}). Showing offline URL structure inspection."
                }
            }

            if (prefs.historyStorageEnabled) {
                container.analysisRepository.saveUrlAnalysis(finalRes)
                finalRes = finalRes.copy(isSavedToHistory = true)
            }
            container.setSessionUrlResult(finalRes)
            _uiState.update {
                it.copy(
                    isInspecting = false,
                    result = finalRes,
                    statusMessage = backendStatusMsg
                )
            }
        }
    }

    fun openComprehensiveReport(onOpenResult: () -> Unit) {
        val urlRes = _uiState.value.result ?: return
        val comp = urlRes.comprehensiveReport ?: return
        val outcome = com.rai.app.data.ai.BackendLinkOutcome(
            accessible = urlRes.backendAccessible ?: true,
            accessMode = urlRes.accessMode ?: "metadata_only",
            fullVideoAnalyzed = urlRes.fullVideoAnalyzed,
            url = urlRes.normalizedUrl,
            platform = urlRes.platformName ?: urlRes.host,
            contentType = urlRes.accessMode ?: "link",
            limitationNote = _uiState.value.statusMessage,
            model = comp.modelName,
            cached = comp.cached,
            report = comp,
            overallSignalLevel = urlRes.overallSignalLevel,
            signalScore = 50
        )
        val full = container.backendClient.buildAnalysisResultFromLinkOutcome(outcome) ?: return
        container.setSessionResult(full, _uiState.value.statusMessage)
        onOpenResult()
    }

    fun saveToHistory() {
        val res = _uiState.value.result ?: return
        viewModelScope.launch {
            container.analysisRepository.saveUrlAnalysis(res)
            val saved = res.copy(isSavedToHistory = true)
            container.setSessionUrlResult(saved)
            _uiState.update {
                it.copy(result = saved, statusMessage = "Link inspection saved to local history.")
            }
        }
    }
}

data class ImageAnalysisUiState(
    val selectedImageUri: Uri? = null,
    val extractedText: String = "",
    val analysisResult: AnalysisResult? = null,
    val isProcessing: Boolean = false,
    val errorMessage: String? = null
)

class ImageAnalysisViewModel(private val container: RaiAppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(ImageAnalysisUiState())
    val uiState: StateFlow<ImageAnalysisUiState> = _uiState.asStateFlow()

    fun selectImage(uri: Uri?) {
        _uiState.value = ImageAnalysisUiState(selectedImageUri = uri)
    }

    fun removeImage() {
        _uiState.value = ImageAnalysisUiState()
    }

    fun updateExtractedText(text: String) {
        _uiState.update { it.copy(extractedText = text, errorMessage = null) }
    }

    fun extractAndAnalyze() {
        val uri = _uiState.value.selectedImageUri ?: run {
            _uiState.update { it.copy(errorMessage = "Please select a screenshot or image first.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val ocrOutcome = container.ocrTextExtractor.extractText(uri)
            if (ocrOutcome.isFailure) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = ocrOutcome.exceptionOrNull()?.message
                            ?: "OCR could not extract text from this image."
                    )
                }
                return@launch
            }

            val text = ocrOutcome.getOrThrow()
            _uiState.update { it.copy(extractedText = text) }

            val analysisOutcome = container.analysisCoordinator.analyzeContent(
                content = text,
                analysisType = AnalysisType.IMAGE,
                useExternalAiIfReady = false, // Keep image OCR analysis strictly local unless user sends text manually
                sourceLabel = "On-Device Image OCR"
            )
            _uiState.update { it.copy(isProcessing = false) }
            analysisOutcome.onSuccess { coordinated ->
                var result = coordinated.result
                val prefs = container.preferencesRepository.preferencesFlow.first()
                if (prefs.historyStorageEnabled) {
                    container.analysisRepository.saveAnalysis(result)
                    result = result.copy(isSavedToHistory = true)
                }
                container.setSessionResult(result, coordinated.fallbackNotice)
                _uiState.update { it.copy(analysisResult = result) }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Analysis failed.") }
            }
        }
    }

    fun reAnalyzeEditedText() {
        val text = _uiState.value.extractedText.trim()
        if (text.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Extracted text is empty.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val outcome = container.analysisCoordinator.analyzeContent(
                content = text,
                analysisType = AnalysisType.IMAGE,
                useExternalAiIfReady = false,
                sourceLabel = "On-Device Image OCR"
            )
            _uiState.update { it.copy(isProcessing = false) }
            outcome.onSuccess { coordinated ->
                var result = coordinated.result
                val prefs = container.preferencesRepository.preferencesFlow.first()
                if (prefs.historyStorageEnabled) {
                    container.analysisRepository.saveAnalysis(result)
                    result = result.copy(isSavedToHistory = true)
                }
                container.setSessionResult(result, coordinated.fallbackNotice)
                _uiState.update { it.copy(analysisResult = result) }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Analysis failed.") }
            }
        }
    }
}

data class HistoryUiState(
    val records: List<SavedAnalysisRecord> = emptyList(),
    val searchQuery: String = "",
    val selectedSignalFilter: SignalLevel? = null,
    val selectedTypeFilter: AnalysisType? = null,
    val historyStorageEnabled: Boolean = true
)

class HistoryViewModel(private val container: RaiAppContainer) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _signalFilter = MutableStateFlow<SignalLevel?>(null)
    private val _typeFilter = MutableStateFlow<AnalysisType?>(null)

    val uiState: StateFlow<HistoryUiState> = combine(
        container.analysisRepository.observeAllRecords(),
        _searchQuery,
        _signalFilter,
        _typeFilter,
        container.preferencesRepository.preferencesFlow
    ) { allRecords, query, signalFilter, typeFilter, prefs ->
        val filtered = allRecords.filter { record ->
            val r = record.analysisResult
            val matchesQuery = query.isBlank() ||
                r.originalContent.contains(query, ignoreCase = true) ||
                r.summary.contains(query, ignoreCase = true) ||
                r.detectedTechniques.any { it.displayName.contains(query, ignoreCase = true) }
            val matchesSignal = signalFilter == null || r.overallSignalLevel == signalFilter
            val matchesType = typeFilter == null || r.analysisType == typeFilter
            matchesQuery && matchesSignal && matchesType
        }

        HistoryUiState(
            records = filtered,
            searchQuery = query,
            selectedSignalFilter = signalFilter,
            selectedTypeFilter = typeFilter,
            historyStorageEnabled = prefs.historyStorageEnabled
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun updateSearch(query: String) {
        _searchQuery.value = query
    }

    fun selectSignalFilter(level: SignalLevel?) {
        _signalFilter.value = if (_signalFilter.value == level) null else level
    }

    fun selectTypeFilter(type: AnalysisType?) {
        _typeFilter.value = if (_typeFilter.value == type) null else type
    }

    fun deleteRecord(id: String) {
        viewModelScope.launch {
            container.analysisRepository.deleteById(id)
        }
    }

    fun deleteAll() {
        viewModelScope.launch {
            container.analysisRepository.deleteAll()
        }
    }
}

class InsightsViewModel(private val container: RaiAppContainer) : ViewModel() {
    val insightSummary: StateFlow<PatternInsightSummary> = container.analysisRepository
        .observeAllAnalyses()
        .map { analyses -> container.patternInsightsEngine.summarize(analyses) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            container.patternInsightsEngine.summarize(emptyList())
        )
}

data class PrivacyUiState(
    val historyStorageEnabled: Boolean = true,
    val externalAiConfigured: Boolean = false,
    val externalAiEnabled: Boolean = false,
    val externalAiProviderName: String = "",
    val notificationPermissionGranted: Boolean = false,
    val notificationAwarenessEnabled: Boolean = false,
    val savedAnalysesCount: Int = 0,
    val statusMessage: String? = null
)

class PrivacyViewModel(
    private val container: RaiAppContainer,
    private val appContext: Context
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _systemPermissionGranted = MutableStateFlow(
        RaiNotificationListenerService.isSystemPermissionGranted(appContext)
    )

    val uiState: StateFlow<PrivacyUiState> = combine(
        container.preferencesRepository.preferencesFlow,
        container.analysisRepository.observeCount(),
        _systemPermissionGranted,
        _statusMessage
    ) { prefs, count, notifPerm, msg ->
        PrivacyUiState(
            historyStorageEnabled = prefs.historyStorageEnabled,
            externalAiConfigured = container.apiKeyStore.hasApiKey(),
            externalAiEnabled = prefs.externalAiEnabled && prefs.externalAiConsentGiven,
            externalAiProviderName = prefs.externalAiProvider.displayName,
            notificationPermissionGranted = notifPerm,
            notificationAwarenessEnabled = prefs.notificationAwarenessEnabled && notifPerm,
            savedAnalysesCount = count,
            statusMessage = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrivacyUiState())

    fun refreshSystemPermissionStatus() {
        _systemPermissionGranted.value = RaiNotificationListenerService.isSystemPermissionGranted(appContext)
    }

    fun toggleHistoryStorage(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setHistoryStorageEnabled(enabled)
            _statusMessage.value = if (enabled) {
                "Local history storage enabled."
            } else {
                "Local history storage disabled. New analyses will stay ephemeral unless saved manually."
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            container.analysisRepository.deleteAll()
            _statusMessage.value = "All saved analysis records cleared."
        }
    }

    fun deleteAllLocalData() {
        viewModelScope.launch {
            container.analysisRepository.deleteAll()
            container.apiKeyStore.clearApiKey()
            container.preferencesRepository.resetPrivacySensitiveSettings()
            RaiNotificationListenerService.clearEphemeralAlerts()
            container.clearEphemeralSession()
            _statusMessage.value = "All saved analyses, API keys, and optional integrations have been deleted."
        }
    }

    fun exportSavedAnalyses(onExportReady: (String) -> Unit) {
        viewModelScope.launch {
            val json = container.analysisRepository.exportSavedAnalysesJson()
            onExportReady(json)
        }
    }
}

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val backendUrlInput: String = UserPreferencesRepository.DEFAULT_BACKEND_URL,
    val useGeminiBackend: Boolean = true,
    val backendHealth: BackendHealthStatus? = null,
    val isCheckingBackend: Boolean = false,
    val notificationSystemGranted: Boolean = false,
    val ephemeralAlerts: List<NotificationSignalAlert> = emptyList(),
    val excludedPackageInput: String = "",
    val feedbackMessage: String? = null
)

class SettingsViewModel(
    private val container: RaiAppContainer,
    private val appContext: Context
) : ViewModel() {

    private val _localEdits = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _localEdits.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                container.preferencesRepository.preferencesFlow,
                RaiNotificationListenerService.recentEphemeralAlerts
            ) { prefs, alerts -> prefs to alerts }
                .collect { (prefs, alerts) ->
                    _localEdits.update { current ->
                        current.copy(
                            preferences = prefs,
                            backendUrlInput = if (current.backendUrlInput == UserPreferencesRepository.DEFAULT_BACKEND_URL || current.feedbackMessage == null) {
                                prefs.backendUrl
                            } else current.backendUrlInput,
                            useGeminiBackend = prefs.useGeminiBackend,
                            notificationSystemGranted = RaiNotificationListenerService.isSystemPermissionGranted(appContext),
                            ephemeralAlerts = alerts
                        )
                    }
                }
        }
        checkBackendHealth()
    }

    fun refreshNotificationPermission() {
        _localEdits.update {
            it.copy(
                notificationSystemGranted = RaiNotificationListenerService.isSystemPermissionGranted(appContext)
            )
        }
    }

    fun setTheme(theme: ThemePreference) {
        viewModelScope.launch {
            container.preferencesRepository.setThemePreference(theme)
        }
    }

    fun setHistoryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setHistoryStorageEnabled(enabled)
        }
    }

    fun updateBackendUrlInput(value: String) {
        _localEdits.update { it.copy(backendUrlInput = value, feedbackMessage = null) }
    }

    fun updateUseGeminiBackend(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setBackendConfig(
                enabled = enabled,
                backendUrl = _localEdits.value.backendUrlInput
            )
            _localEdits.update {
                it.copy(
                    useGeminiBackend = enabled,
                    feedbackMessage = if (enabled) "Gemini AI backend enabled." else "Gemini AI backend paused; local screening active."
                )
            }
        }
    }

    fun saveAndTestBackendConfig() {
        val current = _localEdits.value
        if (!container.backendClient.isValidBackendUrl(current.backendUrlInput)) {
            _localEdits.update {
                it.copy(feedbackMessage = "Enter a valid HTTP or HTTPS RAI backend URL (e.g. http://192.168.1.48:8787).")
            }
            return
        }
        viewModelScope.launch {
            container.preferencesRepository.setBackendConfig(
                enabled = current.useGeminiBackend,
                backendUrl = current.backendUrlInput
            )
            checkBackendHealth(overrideUrl = current.backendUrlInput.trim().trimEnd('/'))
        }
    }

    fun checkBackendHealth(overrideUrl: String? = null) {
        viewModelScope.launch {
            _localEdits.update { it.copy(isCheckingBackend = true) }
            val health = container.backendClient.checkHealth(overrideUrl)
            _localEdits.update {
                it.copy(
                    isCheckingBackend = false,
                    backendHealth = health,
                    feedbackMessage = when {
                        !health.reachable -> "Backend unreachable: ${health.errorMessage ?: "check server"}"
                        !health.geminiConfigured -> "Backend reached, but GEMINI_API_KEY is not set on server."
                        else -> "Connected to Gemini backend (${health.model})."
                    }
                )
            }
        }
    }

    fun setNotificationAwarenessEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setNotificationAwarenessEnabled(enabled)
        }
    }

    fun updateExcludedPackageInput(pkg: String) {
        _localEdits.update { it.copy(excludedPackageInput = pkg) }
    }

    fun addExcludedPackage() {
        val pkg = _localEdits.value.excludedPackageInput.trim()
        if (pkg.isEmpty()) return
        viewModelScope.launch {
            val updated = _localEdits.value.preferences.excludedNotificationPackages + pkg
            container.preferencesRepository.setExcludedNotificationPackages(updated)
            _localEdits.update { it.copy(excludedPackageInput = "") }
        }
    }

    fun removeExcludedPackage(pkg: String) {
        viewModelScope.launch {
            val updated = _localEdits.value.preferences.excludedNotificationPackages - pkg
            container.preferencesRepository.setExcludedNotificationPackages(updated)
        }
    }

    fun clearEphemeralNotificationAlerts() {
        RaiNotificationListenerService.clearEphemeralAlerts()
    }
}

data class SharePreviewUiState(
    val payload: PendingSharePayload? = null,
    val isEditingText: Boolean = false,
    val isProcessing: Boolean = false,
    val pipelineStages: List<PipelineStageItem> = emptyList(),
    val externalAiAvailable: Boolean = false,
    val allowExternalProcessingForShare: Boolean = false,
    val errorMessage: String? = null,
    val statusNotice: String? = null
)

class SharePreviewViewModel(private val container: RaiAppContainer) : ViewModel() {

    private val _isEditingText = MutableStateFlow(false)
    private val _isProcessing = MutableStateFlow(false)
    private val _pipelineStages = MutableStateFlow<List<PipelineStageItem>>(emptyList())
    private val _externalAvailable = MutableStateFlow(false)
    private val _allowExternalForShare = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _statusNotice = MutableStateFlow<String?>(null)
    private var activeJob: Job? = null

    init {
        viewModelScope.launch {
            container.preferencesRepository.preferencesFlow.collect { prefs ->
                val ready = prefs.useGeminiBackend
                _externalAvailable.value = ready
                _allowExternalForShare.value = ready
            }
        }
    }

    val uiState: StateFlow<SharePreviewUiState> = combine(
        container.pendingSharePayload,
        _isEditingText,
        _isProcessing,
        _pipelineStages,
        combine(_externalAvailable, _allowExternalForShare, _errorMessage, _statusNotice) { extAvail, allowExt, err, notice ->
            Quadruple(extAvail, allowExt, err, notice)
        }
    ) { payload, editing, loading, stages, extra ->
        val displayStages = if (stages.isNotEmpty()) {
            stages
        } else if (payload != null && payload.hasAnalyzableContent) {
            container.multimediaPipeline.buildInitialStages(payload)
        } else {
            emptyList()
        }
        SharePreviewUiState(
            payload = payload,
            isEditingText = editing,
            isProcessing = loading,
            pipelineStages = displayStages,
            externalAiAvailable = extra.first,
            allowExternalProcessingForShare = extra.second,
            errorMessage = extra.third,
            statusNotice = extra.fourth
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SharePreviewUiState())

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    fun toggleEditText() {
        _isEditingText.update { !it }
    }

    fun setAllowExternalForShare(allowed: Boolean) {
        _allowExternalForShare.value = allowed
    }

    fun updateSharedText(newText: String) {
        val current = container.pendingSharePayload.value ?: PendingSharePayload()
        val bounded = newText.take(ShareContentParser.MAX_SHARED_TEXT_CHARS)
        val urls = ShareContentParser.extractUrls(bounded)
        container.setPendingShare(
            current.copy(
                text = bounded,
                extractedUrls = urls,
                isEmptyOrUnsupported = false
            )
        )
        _pipelineStages.value = emptyList()
        _errorMessage.value = null
    }

    fun updateManualTranscript(transcript: String) {
        val current = container.pendingSharePayload.value ?: PendingSharePayload()
        container.setPendingShare(
            current.copy(
                manualTranscriptOrContext = transcript.take(ShareContentParser.MAX_SHARED_TEXT_CHARS),
                isEmptyOrUnsupported = false
            )
        )
        _pipelineStages.value = emptyList()
        _errorMessage.value = null
    }

    fun removeSharedText() {
        val current = container.pendingSharePayload.value ?: return
        container.setPendingShare(
            current.copy(
                text = "",
                extractedUrls = emptyList()
            )
        )
        _isEditingText.value = false
        _pipelineStages.value = emptyList()
        _errorMessage.value = null
    }

    fun removeUrl(url: String) {
        val current = container.pendingSharePayload.value ?: return
        val updatedText = current.text.replace(url, "").replace(Regex("\\s{2,}"), " ").trim()
        val updatedUrls = current.extractedUrls.filterNot { it == url }
        container.setPendingShare(
            current.copy(
                text = updatedText,
                extractedUrls = updatedUrls
            )
        )
        _pipelineStages.value = emptyList()
        _errorMessage.value = null
    }

    fun removeMedia(mediaId: String) {
        val current = container.pendingSharePayload.value ?: return
        val target = current.mediaItems.firstOrNull { it.id == mediaId }
        if (target != null) {
            container.sharedContentImporter.deleteCachedMedia(target)
        }
        container.setPendingShare(
            current.copy(
                mediaItems = current.mediaItems.filterNot { it.id == mediaId }
            )
        )
        _pipelineStages.value = emptyList()
        _errorMessage.value = null
    }

    fun clearAll() {
        activeJob?.cancel()
        activeJob = null
        container.sharedContentImporter.clearCachedImports()
        container.setPendingShare(PendingSharePayload())
        _isEditingText.value = false
        _isProcessing.value = false
        _pipelineStages.value = emptyList()
        _errorMessage.value = null
        _statusNotice.value = null
    }

    fun cancelProcessing() {
        val job = activeJob ?: return
        job.cancel()
        activeJob = null
        _isProcessing.value = false
        _pipelineStages.update { current ->
            current.map { stage ->
                if (stage.status == StageExecutionStatus.IN_PROGRESS) {
                    stage.copy(status = StageExecutionStatus.SKIPPED, detail = "Cancelled by user")
                } else {
                    stage
                }
            }
        }
        _statusNotice.value = "Media processing was cancelled."
    }

    fun analyzeContent(
        onOpenTextResult: () -> Unit,
        onOpenLinkResult: () -> Unit
    ) {
        val payload = container.pendingSharePayload.value
        if (payload == null || !payload.hasAnalyzableContent) {
            _errorMessage.value = "There is no analyzable text, link, image, audio, or video remaining."
            return
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _isProcessing.value = true
            _errorMessage.value = null
            _statusNotice.value = null

            val allowExternal = _externalAvailable.value && _allowExternalForShare.value

            try {
                val execution = container.multimediaPipeline.execute(
                    payload = payload,
                    allowExternalAiForContent = allowExternal,
                    allowExternalAudioTranscription = allowExternal,
                    onStagesUpdated = { updated -> _pipelineStages.value = updated }
                )

                _isProcessing.value = false
                val prefs = container.preferencesRepository.preferencesFlow.first()

                when (execution) {
                    is MultimediaExecutionResult.StandaloneUrlReport -> {
                        var finalUrlRes = execution.urlResult
                        if (prefs.historyStorageEnabled) {
                            container.analysisRepository.saveUrlAnalysis(finalUrlRes)
                            finalUrlRes = finalUrlRes.copy(isSavedToHistory = true)
                        }
                        container.setSessionUrlResult(finalUrlRes)
                        onOpenLinkResult()
                    }

                    is MultimediaExecutionResult.ContentReport -> {
                        var result = execution.result
                        if (prefs.historyStorageEnabled) {
                            container.analysisRepository.saveAnalysis(result)
                            result = result.copy(isSavedToHistory = true)
                        }
                        container.setSessionResult(result, execution.notice)
                        onOpenTextResult()
                    }

                    is MultimediaExecutionResult.Error -> {
                        _errorMessage.value = execution.message
                    }
                }
            } catch (_: CancellationException) {
                _isProcessing.value = false
            } catch (ex: Exception) {
                _isProcessing.value = false
                _errorMessage.value = ex.message ?: "Unexpected error while processing shared content."
            }
        }
    }

    fun inspectSpecificUrl(url: String, onOpenLinkResult: () -> Unit) {
        viewModelScope.launch {
            _isProcessing.value = true
            _errorMessage.value = null
            val res = container.urlAnalyzer.analyze(url)
            _isProcessing.value = false
            res.onSuccess { inspected ->
                val prefs = container.preferencesRepository.preferencesFlow.first()
                var finalUrlRes = inspected
                if (prefs.historyStorageEnabled) {
                    container.analysisRepository.saveUrlAnalysis(finalUrlRes)
                    finalUrlRes = finalUrlRes.copy(isSavedToHistory = true)
                }
                container.setSessionUrlResult(finalUrlRes)
                onOpenLinkResult()
            }.onFailure { err ->
                _errorMessage.value = err.message ?: "Could not inspect URL."
            }
        }
    }

    fun dismissShare() {
        activeJob?.cancel()
        activeJob = null
        container.setPendingShare(null)
    }
}

enum class VideoAnalysisStage(val label: String) {
    IDLE("Ready"),
    UPLOADING("Uploading"),
    PROCESSING_VIDEO("Processing Video"),
    GEMINI_ANALYSIS("Gemini Analysis"),
    GENERATING_REPORT("Generating Report"),
    COMPLETED("Completed")
}

data class VideoUploadUiState(
    val selectedVideoUri: Uri? = null,
    val displayName: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val formattedSize: String = "",
    val durationMs: Long? = null,
    val formattedDuration: String = "",
    val userNotes: String = "",
    val stage: VideoAnalysisStage = VideoAnalysisStage.IDLE,
    val stageDetail: String = "",
    val progressPercent: Int = 0,
    val activeJobId: String? = null,
    val canResumeWithoutReupload: Boolean = false,
    val isProcessing: Boolean = false,
    val validationError: String? = null,
    val errorMessage: String? = null
)

class VideoUploadViewModel(
    private val container: RaiAppContainer,
    private val appContext: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(VideoUploadUiState())
    val uiState: StateFlow<VideoUploadUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun onVideoSelected(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val resolvedMime = appContext.contentResolver.getType(uri).orEmpty().lowercase()
            var displayName = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "video"
            var sizeBytes = 0L

            if (uri.scheme == "file") {
                uri.path?.let { p ->
                    val f = java.io.File(p)
                    if (f.exists()) sizeBytes = f.length()
                }
            }

            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            val ext = displayName.substringAfterLast('.', "").lowercase()
            val supportedExt = ext in setOf("mp4", "mov", "webm")
            val supportedMime = resolvedMime in setOf("video/mp4", "video/quicktime", "video/webm")

            if (!supportedExt && !supportedMime) {
                _uiState.update {
                    VideoUploadUiState(
                        validationError = "Unsupported video format ($displayName). Please choose MP4, MOV, or WEBM."
                    )
                }
                return@launch
            }

            if (sizeBytes > MAX_VIDEO_BYTES) {
                _uiState.update {
                    VideoUploadUiState(
                        validationError = "Video exceeds the 100 MB upload limit (${formatBytes(sizeBytes)}). Please select a shorter clip."
                    )
                }
                return@launch
            }

            val meta = container.mediaMetadataInspector.inspect(uri, isVideo = true, saveThumbnail = false).getOrNull()
            val durationMs = meta?.durationMs
            val effectiveSize = sizeBytes.takeIf { it > 0L }
                ?: runCatching {
                    appContext.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize.takeIf { s -> s > 0L } }
                }.getOrNull()
                ?: 0L

            if (effectiveSize > MAX_VIDEO_BYTES) {
                _uiState.update {
                    VideoUploadUiState(
                        validationError = "Video exceeds the 100 MB upload limit (${formatBytes(effectiveSize)})."
                    )
                }
                return@launch
            }

            val finalMime = when {
                supportedMime -> resolvedMime
                ext == "mov" -> "video/quicktime"
                ext == "webm" -> "video/webm"
                else -> "video/mp4"
            }

            _uiState.value = VideoUploadUiState(
                selectedVideoUri = uri,
                displayName = displayName,
                mimeType = finalMime,
                sizeBytes = effectiveSize,
                formattedSize = formatBytes(effectiveSize),
                durationMs = durationMs,
                formattedDuration = MediaMetadataInspector.formatDuration(durationMs).orEmpty(),
                userNotes = _uiState.value.userNotes
            )
        }
    }

    fun removeVideo() {
        activeJob?.cancel()
        activeJob = null
        _uiState.value = VideoUploadUiState(userNotes = _uiState.value.userNotes)
    }

    fun updateUserNotes(notes: String) {
        _uiState.update { it.copy(userNotes = notes, errorMessage = null) }
    }

    fun analyzeVideo(onResultReady: () -> Unit) {
        val current = _uiState.value
        if (current.isProcessing) return // Duplicate-request guard
        val uri = current.selectedVideoUri ?: run {
            _uiState.update { it.copy(errorMessage = "Please select an MP4, MOV, or WEBM video first.") }
            return
        }
        if (current.validationError != null) return

        activeJob = viewModelScope.launch {
            val resumeId = if (current.canResumeWithoutReupload) current.activeJobId else null
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    errorMessage = null,
                    stage = if (resumeId != null) VideoAnalysisStage.PROCESSING_VIDEO else VideoAnalysisStage.UPLOADING,
                    stageDetail = if (resumeId != null) "Resuming backend status check..." else "Uploading video to RAI backend...",
                    progressPercent = if (resumeId != null) 40 else 10
                )
            }

            var stagedFile: java.io.File? = null
            try {
                if (resumeId == null) {
                    stagedFile = stageVideoToTempFile(uri, current.displayName)
                        ?: throw IllegalStateException("Could not read selected video from device storage.")

                    if (stagedFile.length() > MAX_VIDEO_BYTES) {
                        throw IllegalArgumentException("Video exceeds the 100 MB upload limit.")
                    }
                }

                val outcome = container.backendClient.analyzeVideoWithJobPolling(
                    videoFile = stagedFile,
                    mimeType = current.mimeType.ifBlank { "video/mp4" },
                    originalName = current.displayName,
                    userNotes = current.userNotes,
                    sourceLabel = "Direct Video Upload (${current.displayName})",
                    existingJobId = resumeId,
                    onJobCreated = { jobId ->
                        _uiState.update { it.copy(activeJobId = jobId) }
                    },
                    onStageUpdate = { backendStage, progress, msg ->
                        val mappedStage = when (backendStage) {
                            "UPLOADING", "UPLOADING_TO_GEMINI" -> VideoAnalysisStage.UPLOADING
                            "PROCESSING_VIDEO" -> VideoAnalysisStage.PROCESSING_VIDEO
                            "GEMINI_ANALYSIS" -> VideoAnalysisStage.GEMINI_ANALYSIS
                            "GENERATING_REPORT" -> VideoAnalysisStage.GENERATING_REPORT
                            "COMPLETED" -> VideoAnalysisStage.COMPLETED
                            else -> VideoAnalysisStage.PROCESSING_VIDEO
                        }
                        _uiState.update {
                            it.copy(
                                stage = mappedStage,
                                progressPercent = progress,
                                stageDetail = msg
                            )
                        }
                    }
                )

                outcome.onSuccess { result ->
                    _uiState.update {
                        it.copy(
                            stage = VideoAnalysisStage.COMPLETED,
                            progressPercent = 100,
                            stageDetail = "Completed! Opening report..."
                        )
                    }
                    var finalResult = result
                    val prefs = container.preferencesRepository.preferencesFlow.first()
                    if (prefs.historyStorageEnabled) {
                        container.analysisRepository.saveAnalysis(finalResult)
                        finalResult = finalResult.copy(isSavedToHistory = true)
                    }
                    container.setSessionResult(finalResult, null)
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            stage = VideoAnalysisStage.IDLE,
                            activeJobId = null,
                            canResumeWithoutReupload = false,
                            stageDetail = ""
                        )
                    }
                    onResultReady()
                }.onFailure { err ->
                    val apiErr = err as? com.rai.app.data.ai.BackendApiException
                    val resumable = apiErr?.code == "POLL_TIMEOUT" || apiErr?.code == "POLL_FAILED"
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            stage = VideoAnalysisStage.IDLE,
                            stageDetail = "",
                            activeJobId = if (resumable) it.activeJobId else null,
                            canResumeWithoutReupload = resumable,
                            errorMessage = err.message
                                ?: "Gemini video analysis failed. Please verify the RAI backend is running."
                        )
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isProcessing = false, stage = VideoAnalysisStage.IDLE, stageDetail = "") }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        stage = VideoAnalysisStage.IDLE,
                        stageDetail = "",
                        activeJobId = null,
                        canResumeWithoutReupload = false,
                        errorMessage = ex.message ?: "Unable to process selected video."
                    )
                }
            } finally {
                stagedFile?.let { runCatching { it.delete() } }
            }
        }
    }

    fun cancelUpload() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update {
            it.copy(
                isProcessing = false,
                stage = VideoAnalysisStage.IDLE,
                errorMessage = "Video analysis cancelled."
            )
        }
    }

    private fun stageVideoToTempFile(uri: Uri, displayName: String): java.io.File? {
        return runCatching {
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "upload.mp4" }
            val dir = java.io.File(appContext.cacheDir, "rai_video_uploads").apply { mkdirs() }
            val out = java.io.File(dir, "video_${System.currentTimeMillis()}_$safeName")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (out.length() > 0L) out else null
        }.getOrNull()
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Size unknown"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB", mb)
        else String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
    }

    companion object {
        const val MAX_VIDEO_BYTES = 100L * 1024L * 1024L
    }
}
