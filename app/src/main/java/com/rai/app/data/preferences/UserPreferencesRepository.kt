package com.rai.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.raiDataStore: DataStore<Preferences> by preferencesDataStore(name = "rai_user_preferences")

enum class ThemePreference(val label: String) {
    SYSTEM_LIGHT("Clean Light (Default)"),
    CRISP_WHITE("Crisp High-Contrast Light"),
    SOFT_BLUE("Soft Mist Light")
}

enum class ExternalAiProviderType(
    val displayName: String,
    val defaultEndpoint: String,
    val defaultModel: String
) {
    OPENAI_COMPATIBLE(
        displayName = "OpenAI-Compatible API",
        defaultEndpoint = "https://api.openai.com/v1/chat/completions",
        defaultModel = "gpt-4o-mini"
    ),
    GEMINI(
        displayName = "Google Gemini API",
        defaultEndpoint = "https://generativelanguage.googleapis.com/v1beta/models",
        defaultModel = "gemini-2.0-flash"
    )
}

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val historyStorageEnabled: Boolean = true,
    val externalAiEnabled: Boolean = false,
    val externalAiConsentGiven: Boolean = false,
    val externalAiProvider: ExternalAiProviderType = ExternalAiProviderType.OPENAI_COMPATIBLE,
    val externalAiEndpoint: String = ExternalAiProviderType.OPENAI_COMPATIBLE.defaultEndpoint,
    val externalAiModel: String = ExternalAiProviderType.OPENAI_COMPATIBLE.defaultModel,
    val themePreference: ThemePreference = ThemePreference.SYSTEM_LIGHT,
    val notificationAwarenessEnabled: Boolean = false,
    val excludedNotificationPackages: Set<String> = emptySet(),
    val useGeminiBackend: Boolean = true,
    val backendUrl: String = UserPreferencesRepository.DEFAULT_BACKEND_URL
)

class UserPreferencesRepository(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.raiDataStore)

    val preferencesFlow: Flow<UserPreferences> = dataStore.data.map { prefs ->
        val providerName = prefs[KEY_EXTERNAL_PROVIDER]
        val provider = ExternalAiProviderType.entries.firstOrNull { it.name == providerName }
            ?: ExternalAiProviderType.OPENAI_COMPATIBLE
        val themeName = prefs[KEY_THEME_PREFERENCE]
        val theme = ThemePreference.entries.firstOrNull { it.name == themeName }
            ?: ThemePreference.SYSTEM_LIGHT

        UserPreferences(
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
            historyStorageEnabled = prefs[KEY_HISTORY_STORAGE_ENABLED] ?: true,
            externalAiEnabled = prefs[KEY_EXTERNAL_AI_ENABLED] ?: false,
            externalAiConsentGiven = prefs[KEY_EXTERNAL_AI_CONSENT] ?: false,
            externalAiProvider = provider,
            externalAiEndpoint = prefs[KEY_EXTERNAL_ENDPOINT]?.takeIf { it.isNotBlank() }
                ?: provider.defaultEndpoint,
            externalAiModel = prefs[KEY_EXTERNAL_MODEL]?.takeIf { it.isNotBlank() }
                ?: provider.defaultModel,
            themePreference = theme,
            notificationAwarenessEnabled = prefs[KEY_NOTIFICATION_ENABLED] ?: false,
            excludedNotificationPackages = prefs[KEY_EXCLUDED_PACKAGES] ?: emptySet(),
            useGeminiBackend = prefs[KEY_USE_GEMINI_BACKEND] ?: true,
            backendUrl = prefs[KEY_BACKEND_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_BACKEND_URL
        )
    }

    suspend fun setBackendConfig(enabled: Boolean, backendUrl: String) {
        dataStore.edit { prefs ->
            prefs[KEY_USE_GEMINI_BACKEND] = enabled
            prefs[KEY_BACKEND_URL] = backendUrl.trim().trimEnd('/').ifBlank { DEFAULT_BACKEND_URL }
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setHistoryStorageEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_HISTORY_STORAGE_ENABLED] = enabled }
    }

    suspend fun setExternalAiConfig(
        enabled: Boolean,
        consentGiven: Boolean,
        provider: ExternalAiProviderType,
        endpoint: String,
        model: String
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_EXTERNAL_AI_ENABLED] = enabled
            prefs[KEY_EXTERNAL_AI_CONSENT] = consentGiven
            prefs[KEY_EXTERNAL_PROVIDER] = provider.name
            prefs[KEY_EXTERNAL_ENDPOINT] = endpoint.trim()
            prefs[KEY_EXTERNAL_MODEL] = model.trim()
        }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        dataStore.edit { it[KEY_THEME_PREFERENCE] = theme.name }
    }

    suspend fun setNotificationAwarenessEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTIFICATION_ENABLED] = enabled }
    }

    suspend fun setExcludedNotificationPackages(packages: Set<String>) {
        dataStore.edit { it[KEY_EXCLUDED_PACKAGES] = packages }
    }

    suspend fun resetPrivacySensitiveSettings() {
        dataStore.edit { prefs ->
            prefs[KEY_EXTERNAL_AI_ENABLED] = false
            prefs[KEY_EXTERNAL_AI_CONSENT] = false
            prefs[KEY_NOTIFICATION_ENABLED] = false
            prefs[KEY_EXCLUDED_PACKAGES] = emptySet()
        }
    }

    companion object {
        const val DEFAULT_BACKEND_URL = "http://192.168.1.48:8787"

        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_HISTORY_STORAGE_ENABLED = booleanPreferencesKey("history_storage_enabled")
        private val KEY_EXTERNAL_AI_ENABLED = booleanPreferencesKey("external_ai_enabled")
        private val KEY_EXTERNAL_AI_CONSENT = booleanPreferencesKey("external_ai_consent")
        private val KEY_EXTERNAL_PROVIDER = stringPreferencesKey("external_ai_provider")
        private val KEY_EXTERNAL_ENDPOINT = stringPreferencesKey("external_ai_endpoint")
        private val KEY_EXTERNAL_MODEL = stringPreferencesKey("external_ai_model")
        private val KEY_THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        private val KEY_NOTIFICATION_ENABLED = booleanPreferencesKey("notification_awareness_enabled")
        private val KEY_EXCLUDED_PACKAGES = stringSetPreferencesKey("excluded_notification_packages")
        private val KEY_USE_GEMINI_BACKEND = booleanPreferencesKey("use_gemini_backend")
        private val KEY_BACKEND_URL = stringPreferencesKey("backend_url")
    }
}
