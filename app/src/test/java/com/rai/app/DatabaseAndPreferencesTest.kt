package com.rai.app

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.rai.app.data.local.AnalysisRepository
import com.rai.app.data.local.RaiDatabase
import com.rai.app.data.preferences.ExternalAiProviderType
import com.rai.app.data.preferences.ThemePreference
import com.rai.app.data.preferences.UserPreferencesRepository
import com.rai.app.domain.engine.HeuristicContentAnalyzer
import com.rai.app.domain.engine.PatternInsightsEngine
import com.rai.app.domain.engine.UrlAnalyzer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DatabaseAndPreferencesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: RaiDatabase
    private lateinit var repository: AnalysisRepository
    private val analyzer = HeuristicContentAnalyzer()
    private val urlAnalyzer = UrlAnalyzer()
    private val insightsEngine = PatternInsightsEngine()

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, RaiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = AnalysisRepository(database.analysisDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun roomHistoryCrudAndExport_workEndToEnd() = runTest {
        val res1 = analyzer.analyze("Your bank account will be suspended in 10 minutes. Click here immediately.")
        val res2 = analyzer.analyze("Everyone in your college has already purchased this course. Don't miss this opportunity.")
        val urlRes = urlAnalyzer.analyze("http://192.168.1.1/login").getOrThrow()

        repository.saveAnalysis(res1)
        repository.saveAnalysis(res2)
        repository.saveUrlAnalysis(urlRes)

        val allRecords = repository.observeAllRecords().first()
        assertEquals(3, allRecords.size)

        val loadedUrl = repository.getRecordById(urlRes.id)
        assertNotNull(loadedUrl)
        assertNotNull(loadedUrl?.urlAnalysisResult)

        val exportedJson = repository.exportSavedAnalysesJson()
        assertTrue(exportedJson.contains("suspended in 10 minutes"))

        // Pattern Insights computed purely from saved analyses
        val insights = insightsEngine.summarize(allRecords.map { it.analysisResult })
        assertEquals(3, insights.totalSavedAnalyses)
        assertTrue(insights.topTechniques.isNotEmpty())
        assertTrue(insights.summaryStatement.startsWith("Recurring signals observed in your saved analyses"))

        // Delete single record
        repository.deleteById(res1.id)
        assertNull(repository.getRecordById(res1.id))
        assertEquals(2, repository.observeCount().first())

        // Delete all records
        repository.deleteAll()
        assertEquals(0, repository.observeCount().first())
    }

    @Test
    fun preferencesRepository_persistsPrivacyAndAiControls() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { tempFolder.newFile("test_prefs.preferences_pb") }
        )
        val prefsRepo = UserPreferencesRepository(dataStore)

        val initial = prefsRepo.preferencesFlow.first()
        assertFalse(initial.onboardingCompleted)
        assertTrue(initial.historyStorageEnabled)
        assertFalse(initial.externalAiEnabled)

        prefsRepo.setOnboardingCompleted(true)
        prefsRepo.setHistoryStorageEnabled(false)
        prefsRepo.setThemePreference(ThemePreference.CRISP_WHITE)
        prefsRepo.setExternalAiConfig(
            enabled = true,
            consentGiven = true,
            provider = ExternalAiProviderType.GEMINI,
            endpoint = ExternalAiProviderType.GEMINI.defaultEndpoint,
            model = "gemini-2.0-flash"
        )

        val updated = prefsRepo.preferencesFlow.first()
        assertTrue(updated.onboardingCompleted)
        assertFalse(updated.historyStorageEnabled)
        assertEquals(ThemePreference.CRISP_WHITE, updated.themePreference)
        assertTrue(updated.externalAiEnabled)
        assertTrue(updated.externalAiConsentGiven)
        assertEquals(ExternalAiProviderType.GEMINI, updated.externalAiProvider)

        prefsRepo.resetPrivacySensitiveSettings()
        val reset = prefsRepo.preferencesFlow.first()
        assertFalse(reset.externalAiEnabled)
        assertFalse(reset.externalAiConsentGiven)
        assertFalse(reset.notificationAwarenessEnabled)
    }
}
