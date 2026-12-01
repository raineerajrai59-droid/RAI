package com.rai.app.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.rai.app.RaiApplication
import com.rai.app.data.ai.RaiBackendClient
import com.rai.app.data.preferences.UserPreferences
import com.rai.app.domain.engine.HeuristicContentAnalyzer
import com.rai.app.domain.model.SignalLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class NotificationSignalAlert(
    val packageName: String,
    val timestampMillis: Long,
    val signalLevel: SignalLevel,
    val detectedCategoryNames: List<String>,
    val riskIndicators: List<String> = emptyList(),
    val suspiciousLinks: List<String> = emptyList(),
    val explanation: String = "",
    val recommendations: List<String> = emptyList(),
    val analyzedByGemini: Boolean = false,
    val analysisNote: String? = null
)

/**
 * Optional, user-controlled Notification Analysis service.
 *
 * Privacy & security safeguards:
 * - Opt-in ONLY: requires BOTH Android OS Notification Access permission AND the in-app toggle.
 * - Never saves raw notification bodies to disk/Room; keeps only transient metadata & risk indicators in memory.
 * - Automatically skips notifications containing OTPs, verification codes, CVVs, or password resets.
 * - Sends non-sensitive text to the RAI Gemini backend ONLY when backend AI is enabled; never holds client-side API keys.
 * - Respects user-configured excluded app packages.
 */
class RaiNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        val pkg = notification.packageName ?: return
        if (pkg == packageName) return

        val app = applicationContext as? RaiApplication ?: return
        val container = app.container

        serviceScope.launch {
            val prefs = container.preferencesRepository.preferencesFlow.first()
            val extras = notification.notification?.extras ?: return@launch
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

            val alert = evaluateNotification(
                prefs = prefs,
                pkg = pkg,
                title = title,
                text = text,
                backendClient = container.backendClient,
                heuristicAnalyzer = container.heuristicAnalyzer
            ) ?: return@launch

            recordEphemeralAlert(alert)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val MAX_EPHEMERAL_ALERTS = 15

        private val SENSITIVE_SKIP_REGEX = Regex(
            """\b(otp|one[- ]time\s+password|verification\s+code|passcode|cvv|pin\s+is|\d{4,8}\s+is\s+your\s+code)\b""",
            RegexOption.IGNORE_CASE
        )

        private val _recentEphemeralAlerts = MutableStateFlow<List<NotificationSignalAlert>>(emptyList())
        val recentEphemeralAlerts: StateFlow<List<NotificationSignalAlert>> = _recentEphemeralAlerts.asStateFlow()

        fun clearEphemeralAlerts() {
            _recentEphemeralAlerts.value = emptyList()
        }

        fun recordEphemeralAlert(alert: NotificationSignalAlert) {
            val updated = (listOf(alert) + _recentEphemeralAlerts.value).take(MAX_EPHEMERAL_ALERTS)
            _recentEphemeralAlerts.value = updated
        }

        suspend fun evaluateNotification(
            prefs: UserPreferences,
            pkg: String,
            title: String,
            text: String,
            backendClient: RaiBackendClient?,
            heuristicAnalyzer: HeuristicContentAnalyzer
        ): NotificationSignalAlert? {
            if (!prefs.notificationAwarenessEnabled) return null
            if (pkg in prefs.excludedNotificationPackages) return null

            val combined = "$title\n$text".trim()
            if (combined.length < 15) return null

            // Intentionally skip sensitive OTP / password / banking PIN notifications
            if (SENSITIVE_SKIP_REGEX.containsMatchIn(combined)) return null

            var geminiUnavailableNote: String? = null
            if (prefs.useGeminiBackend && backendClient != null) {
                val aiAttempt = backendClient.analyzeNotification(
                    appPackage = pkg,
                    title = title,
                    text = text
                )
                if (aiAttempt.isSuccess) {
                    val outcome = aiAttempt.getOrThrow()
                    val hasNotableRisk = outcome.isSuspicious ||
                        outcome.riskLevel == SignalLevel.MODERATE ||
                        outcome.riskLevel == SignalLevel.ELEVATED ||
                        outcome.riskLevel == SignalLevel.HIGH ||
                        outcome.riskIndicators.isNotEmpty()
                    if (!hasNotableRisk) return null

                    return NotificationSignalAlert(
                        packageName = pkg,
                        timestampMillis = System.currentTimeMillis(),
                        signalLevel = outcome.riskLevel,
                        detectedCategoryNames = outcome.detectedTechniques.ifEmpty { outcome.riskIndicators },
                        riskIndicators = outcome.riskIndicators,
                        suspiciousLinks = outcome.suspiciousLinks,
                        explanation = outcome.explanation,
                        recommendations = outcome.recommendations,
                        analyzedByGemini = true,
                        analysisNote = outcome.limitations.takeIf { it.isNotBlank() }
                    )
                }
                geminiUnavailableNote = aiAttempt.exceptionOrNull()?.message
                    ?: "Gemini backend unavailable"
            }

            // Honest on-device pattern fallback (clearly marked as non-AI heuristics)
            val fallback = runCatching { heuristicAnalyzer.analyze(combined) }.getOrNull() ?: return null
            if (fallback.overallSignalLevel != SignalLevel.ELEVATED &&
                fallback.overallSignalLevel != SignalLevel.HIGH
            ) {
                return null
            }

            return NotificationSignalAlert(
                packageName = pkg,
                timestampMillis = System.currentTimeMillis(),
                signalLevel = fallback.overallSignalLevel,
                detectedCategoryNames = fallback.detectedTechniques.map { it.displayName },
                riskIndicators = fallback.detectedTechniques.map { "${it.displayName} (${it.signalStrength.label})" },
                explanation = fallback.summary,
                recommendations = fallback.suggestions.take(2),
                analyzedByGemini = false,
                analysisNote = geminiUnavailableNote?.let {
                    "Gemini AI unavailable ($it). Screened via local pattern rules only."
                } ?: "Screened via local pattern rules (backend AI disabled)."
            )
        }

        fun isSystemPermissionGranted(context: Context): Boolean {
            val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
            if (enabledPackages.contains(context.packageName)) return true

            val flatComponent = ComponentName(context, RaiNotificationListenerService::class.java).flattenToString()
            val enabledListeners = runCatching {
                Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            }.getOrDefault("")
            return enabledListeners.split(":").any { it.equals(flatComponent, ignoreCase = true) }
        }
    }
}
