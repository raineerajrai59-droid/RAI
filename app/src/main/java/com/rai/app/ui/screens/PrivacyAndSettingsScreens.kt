package com.rai.app.ui.screens

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.provider.Settings
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.rai.app.BuildConfig
import com.rai.app.data.media.MediaMetadataInspector
import com.rai.app.data.media.StageExecutionStatus
import com.rai.app.data.preferences.ThemePreference
import com.rai.app.domain.share.ShareContentParser
import com.rai.app.ui.components.RaiCard
import com.rai.app.ui.components.RaiConfirmDialog
import com.rai.app.ui.components.RaiLogo
import com.rai.app.ui.components.RaiTopBar
import com.rai.app.ui.components.SectionHeader
import com.rai.app.ui.components.SignalLevelBadge
import com.rai.app.ui.theme.RaiBlue
import com.rai.app.ui.theme.RaiBlueBorder
import com.rai.app.ui.theme.RaiBlueSoft
import com.rai.app.ui.theme.RaiBorder
import com.rai.app.ui.theme.RaiSurfaceSubtle
import com.rai.app.ui.theme.RaiTextMuted
import com.rai.app.ui.theme.RaiTextPrimary
import com.rai.app.ui.theme.RaiTextSecondary
import com.rai.app.ui.theme.RaiViolet
import com.rai.app.ui.theme.SignalElevatedBg
import com.rai.app.ui.theme.SignalElevatedBorder
import com.rai.app.ui.theme.SignalElevatedFg
import com.rai.app.ui.theme.SignalHighFg
import com.rai.app.ui.theme.SignalLowBg
import com.rai.app.ui.theme.SignalLowBorder
import com.rai.app.ui.theme.SignalLowFg
import com.rai.app.ui.viewmodel.PrivacyUiState
import com.rai.app.ui.viewmodel.SettingsUiState
import com.rai.app.ui.viewmodel.SharePreviewUiState

@Composable
fun PrivacyDashboardScreen(
    uiState: PrivacyUiState,
    onRefreshPermissions: () -> Unit,
    onToggleHistory: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onExportAnalyses: () -> Unit,
    onDeleteAllData: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotificationAwareness: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onRefreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var confirmClearHistory by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }

    if (confirmClearHistory) {
        RaiConfirmDialog(
            title = "Clear Saved History?",
            message = "Delete all ${uiState.savedAnalysesCount} saved analysis record(s) from local Room storage?",
            confirmText = "Clear History",
            isDestructive = true,
            onConfirm = {
                confirmClearHistory = false
                onClearHistory()
            },
            onDismiss = { confirmClearHistory = false }
        )
    }

    if (confirmDeleteAll) {
        RaiConfirmDialog(
            title = "Delete All Local Data?",
            message = "This clears all saved analyses, removes any encrypted external AI API key, disables external AI, and resets notification awareness settings.",
            confirmText = "Delete Everything",
            isDestructive = true,
            onConfirm = {
                confirmDeleteAll = false
                onDeleteAllData()
            },
            onDismiss = { confirmDeleteAll = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Privacy Dashboard", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Transparent control over your local data, optional AI connections, and permissions.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = RaiTextSecondary
                )
            }
        }

        if (!uiState.statusMessage.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RaiBlueSoft,
                    border = BorderStroke(1.dp, RaiBlueBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.statusMessage,
                        style = MaterialTheme.typography.labelLarge,
                        color = RaiBlue,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Honest processing status
        item {
            RaiCard(
                containerColor = if (uiState.externalAiEnabled) RaiBlueSoft else SignalLowBg,
                borderColor = if (uiState.externalAiEnabled) RaiBlueBorder else SignalLowBorder
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (uiState.externalAiEnabled) Icons.Outlined.Shield else Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = if (uiState.externalAiEnabled) RaiBlue else SignalLowFg
                    )
                    Column {
                        Text(
                            text = if (uiState.externalAiEnabled) {
                                "External AI Transmission Enabled"
                            } else {
                                "100% On-Device Processing Active"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (uiState.externalAiEnabled) RaiBlue else SignalLowFg
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (uiState.externalAiEnabled) {
                                "Text you explicitly submit for content analysis may be sent over HTTPS to ${uiState.externalAiProviderName}. Link inspection and image OCR remain strictly local."
                            } else {
                                "Content heuristics, link inspection, and ML Kit OCR run locally on your device. No text or images leave your device."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = RaiTextPrimary
                        )
                    }
                }
            }
        }

        // Live Status Breakdown
        item {
            RaiCard {
                Text("Current Privacy Status", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                StatusLine("History Storage", if (uiState.historyStorageEnabled) "Enabled (${uiState.savedAnalysesCount} saved)" else "Disabled (${uiState.savedAnalysesCount} saved)")
                StatusLine("External AI API Key", if (uiState.externalAiConfigured) "Stored (AndroidKeyStore AES-256-GCM)" else "Not configured")
                StatusLine("External AI Analysis", if (uiState.externalAiEnabled) "Enabled with consent" else "Disabled (local heuristics used)")
                StatusLine("Notification Access", if (uiState.notificationPermissionGranted) "OS Granted • ${if (uiState.notificationAwarenessEnabled) "Active" else "Paused"}" else "Disabled")
            }
        }

        // History Storage Toggle
        item {
            RaiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Save Analysis History Locally", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "When disabled, analyses stay in memory for the current session only unless you tap Save.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RaiTextSecondary
                        )
                    }
                    Switch(
                        checked = uiState.historyStorageEnabled,
                        onCheckedChange = onToggleHistory
                    )
                }
            }
        }

        // Data Management Controls
        item {
            RaiCard {
                Text("Data Management Controls", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onExportAnalyses,
                        enabled = uiState.savedAnalysesCount > 0,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RaiBorder)
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Export Saved Analyses (JSON)")
                    }

                    OutlinedButton(
                        onClick = { confirmClearHistory = true },
                        enabled = uiState.savedAnalysesCount > 0,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RaiBorder)
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp), tint = SignalHighFg)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear All Saved History", color = SignalHighFg)
                    }

                    OutlinedButton(
                        onClick = { confirmDeleteAll = true },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SignalHighFg.copy(alpha = 0.4f))
                    ) {
                        Icon(Icons.Outlined.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp), tint = SignalHighFg)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete All Local Data & Keys", color = SignalHighFg)
                    }
                }
            }
        }

        // Navigation links
        item {
            RaiCard {
                NavigationRowItem(
                    icon = Icons.Outlined.Policy,
                    title = "Privacy Policy",
                    subtitle = "How RAI handles content, keys, OCR, and links",
                    onClick = onOpenPrivacyPolicy
                )
                Spacer(modifier = Modifier.height(8.dp))
                NavigationRowItem(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "Notification Awareness",
                    subtitle = "Manage optional user-controlled notification signals",
                    onClick = onOpenNotificationAwareness
                )
                Spacer(modifier = Modifier.height(8.dp))
                NavigationRowItem(
                    icon = Icons.Outlined.Settings,
                    title = "Settings & External AI Setup",
                    subtitle = "Configure optional API provider, theme, and preferences",
                    onClick = onOpenSettings
                )
            }
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = RaiTextSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = RaiTextPrimary,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
private fun NavigationRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = RaiSurfaceSubtle,
        border = BorderStroke(1.dp, RaiBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = RaiBlue, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.labelLarge)
                Text(text = subtitle, style = MaterialTheme.typography.labelMedium, color = RaiTextMuted)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = RaiTextMuted)
        }
    }
}

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onSelectTheme: (ThemePreference) -> Unit,
    onToggleHistory: (Boolean) -> Unit,
    onBackendUrlChange: (String) -> Unit,
    onToggleGeminiBackend: (Boolean) -> Unit,
    onSaveAndTestBackend: () -> Unit,
    onToggleNotificationAnalysis: (Boolean) -> Unit,
    onRefreshNotificationPermission: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenNotificationAwareness: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onRefreshNotificationPermission()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RaiTopBar(title = "Settings", onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Theme Preference
            item {
                RaiCard {
                    Text("Theme Preference", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Light-themed accessible surface presets.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThemePreference.entries.forEach { preset ->
                            FilterChip(
                                selected = uiState.preferences.themePreference == preset,
                                onClick = { onSelectTheme(preset) },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                }
            }

            // History Toggle
            item {
                RaiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Analysis History Storage", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Store analyzed text and link inspections locally in Room.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = RaiTextSecondary
                            )
                        }
                        Switch(
                            checked = uiState.preferences.historyStorageEnabled,
                            onCheckedChange = onToggleHistory
                        )
                    }
                }
            }

            // Notification Analysis (Opt-In, Clearly Visible)
            item {
                RaiCard(
                    containerColor = if (uiState.notificationSystemGranted && uiState.preferences.notificationAwarenessEnabled) {
                        SignalLowBg
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    borderColor = if (uiState.notificationSystemGranted && uiState.preferences.notificationAwarenessEnabled) {
                        SignalLowBorder
                    } else {
                        RaiBorder
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (uiState.notificationSystemGranted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            tint = if (uiState.notificationSystemGranted) RaiBlue else RaiTextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notification Analysis (Opt-In)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = when {
                                    uiState.notificationSystemGranted && uiState.preferences.notificationAwarenessEnabled ->
                                        "Active • Permission Granted"
                                    uiState.notificationSystemGranted ->
                                        "Permission Granted • Toggle Below to Enable"
                                    else ->
                                        "Requires Android Notification Access Permission"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (uiState.notificationSystemGranted) SignalLowFg else RaiTextMuted
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Analyze incoming message and alert notifications for phishing links, urgency pressure, and scams. OTPs/passwords are always skipped and raw notification bodies are never stored.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable Notification Analysis", style = MaterialTheme.typography.labelLarge)
                        Switch(
                            checked = uiState.preferences.notificationAwarenessEnabled,
                            onCheckedChange = onToggleNotificationAnalysis
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                        ) {
                            Text(if (uiState.notificationSystemGranted) "OS Permission" else "Grant Access")
                        }
                        OutlinedButton(
                            onClick = onOpenNotificationAwareness,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RaiBorder)
                        ) {
                            Text("Alerts & Filters")
                        }
                    }
                }
            }

            // Secure Google Gemini Backend Configuration (no API keys stored on client)
            item {
                RaiCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Psychology, contentDescription = null, tint = RaiViolet, modifier = Modifier.size(20.dp))
                        Text("Google Gemini AI Backend", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val health = uiState.backendHealth
                    val statusText = when {
                        health == null -> "Checking RAI backend connection..."
                        !health.reachable -> "Offline: ${health.errorMessage ?: "RAI backend unreachable"}"
                        !health.geminiConfigured -> "Backend Online • Server GEMINI_API_KEY not configured (503)"
                        else -> "Connected • Model: ${health.model} (${health.sdk})"
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = when {
                            health?.reachable == true && health.geminiConfigured -> SignalLowFg
                            health?.reachable == true -> SignalElevatedFg
                            else -> SignalHighFg
                        }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "API keys are stored exclusively on the RAI backend server via environment variables—never in this Android app.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = uiState.backendUrlInput,
                        onValueChange = onBackendUrlChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("RAI Backend URL (e.g. http://192.168.1.48:8787)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RaiBlue,
                            unfocusedBorderColor = RaiBorder
                        )
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Enable Gemini Backend Analysis", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = "When off or unreachable, RAI transparently shows local heuristics only.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = RaiTextSecondary
                            )
                        }
                        Switch(checked = uiState.useGeminiBackend, onCheckedChange = onToggleGeminiBackend)
                    }

                    if (!uiState.feedbackMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.feedbackMessage,
                            style = MaterialTheme.typography.labelLarge,
                            color = RaiBlue
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onSaveAndTestBackend,
                        enabled = !uiState.isCheckingBackend,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                    ) {
                        if (uiState.isCheckingBackend) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Testing Connection...")
                        } else {
                            Text("Save URL & Test Gemini Backend")
                        }
                    }
                }
            }

            // Shortcuts
            item {
                RaiCard {
                    NavigationRowItem(
                        icon = Icons.Outlined.NotificationsActive,
                        title = "Notification Analysis Center",
                        subtitle = if (uiState.notificationSystemGranted) "OS permission granted • ${uiState.ephemeralAlerts.size} alert(s)" else "Optional • Tap to configure permission & alerts",
                        onClick = onOpenNotificationAwareness
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    NavigationRowItem(
                        icon = Icons.Outlined.Shield,
                        title = "Privacy Controls",
                        subtitle = "Manage stored data, exports, and deletion",
                        onClick = onOpenPrivacy
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    NavigationRowItem(
                        icon = Icons.Outlined.Policy,
                        title = "Privacy Policy",
                        subtitle = "Read honest local & external processing terms",
                        onClick = onOpenPrivacyPolicy
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    NavigationRowItem(
                        icon = Icons.Outlined.Info,
                        title = "About RAI",
                        subtitle = "Version ${BuildConfig.VERSION_NAME} • Recognizing Artificial Influence",
                        onClick = onOpenAbout
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationAwarenessScreen(
    uiState: SettingsUiState,
    onRefreshPermission: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onExcludedInputChange: (String) -> Unit,
    onAddExcludedPackage: () -> Unit,
    onRemoveExcludedPackage: (String) -> Unit,
    onClearEphemeralAlerts: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onRefreshPermission()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RaiTopBar(title = "Notification Awareness", onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                RaiCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (uiState.notificationSystemGranted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            tint = if (uiState.notificationSystemGranted) RaiBlue else RaiTextMuted
                        )
                        Column {
                            Text("Optional User-Controlled Awareness", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (uiState.notificationSystemGranted) {
                                    "Android Notification Access: Granted"
                                } else {
                                    "Android Notification Access: Not Enabled"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (uiState.notificationSystemGranted) SignalLowFg else RaiTextMuted
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "When you explicitly grant Android Notification Access and enable this opt-in toggle, RAI screens incoming notification text through its secure Gemini AI backend for phishing, urgency pressure, suspicious links, and manipulation cues. OTP/password notifications are automatically skipped, raw bodies are NEVER saved locally, and if the backend is unavailable, RAI honestly flags local pattern matches only.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                    ) {
                        Text(
                            if (uiState.notificationSystemGranted) "Manage Android Notification Access" else "Open Android Notification Access Settings"
                        )
                    }
                }
            }

            item {
                RaiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Enable Notification Signal Screening", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Requires both Android OS permission and this toggle.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = RaiTextSecondary
                            )
                        }
                        Switch(
                            checked = uiState.preferences.notificationAwarenessEnabled,
                            onCheckedChange = onToggleEnabled
                        )
                    }
                }
            }

            // Package exclusions
            item {
                RaiCard {
                    Text("Excluded App Packages", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Add package names (e.g. com.whatsapp) to exclude from local screening.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.excludedPackageInput,
                            onValueChange = onExcludedInputChange,
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text("com.example.app") },
                            shape = RoundedCornerShape(12.dp)
                        )
                        IconButton(onClick = onAddExcludedPackage) {
                            Icon(Icons.Outlined.Add, contentDescription = "Add exclusion", tint = RaiBlue)
                        }
                    }
                    if (uiState.preferences.excludedNotificationPackages.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        uiState.preferences.excludedNotificationPackages.forEach { pkg ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(pkg, style = MaterialTheme.typography.bodyMedium)
                                IconButton(onClick = { onRemoveExcludedPackage(pkg) }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Ephemeral alerts (metadata only, no raw notification text stored)
            item {
                RaiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Recent Session Signal Notices", style = MaterialTheme.typography.titleMedium)
                        if (uiState.ephemeralAlerts.isNotEmpty()) {
                            OutlinedButton(onClick = onClearEphemeralAlerts) {
                                Text("Clear")
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (uiState.ephemeralAlerts.isEmpty()) {
                        Text(
                            text = "No elevated signal notices in this session. Raw notification bodies are never stored.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RaiTextSecondary
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            uiState.ephemeralAlerts.forEach { alert ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = RaiSurfaceSubtle,
                                    border = BorderStroke(1.dp, RaiBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = alert.packageName,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = RaiTextPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            SignalLevelBadge(level = alert.signalLevel)
                                        }
                                        Text(
                                            text = if (alert.analyzedByGemini) "Analyzed by Gemini AI (Backend)" else "Local Pattern Screening",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (alert.analyzedByGemini) RaiBlue else RaiTextMuted
                                        )
                                        if (alert.explanation.isNotBlank()) {
                                            Text(
                                                text = alert.explanation,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = RaiTextPrimary
                                            )
                                        }
                                        if (alert.riskIndicators.isNotEmpty()) {
                                            Text(
                                                text = "Risk Indicators: ${alert.riskIndicators.joinToString(" • ")}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = SignalHighFg
                                            )
                                        }
                                        if (alert.suspiciousLinks.isNotEmpty()) {
                                            Text(
                                                text = "Flagged Links: ${alert.suspiciousLinks.joinToString(", ")}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = SignalElevatedFg
                                            )
                                        }
                                        if (alert.recommendations.isNotEmpty()) {
                                            Text(
                                                text = "Recommended: ${alert.recommendations.joinToString(" ")}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = RaiTextSecondary
                                            )
                                        }
                                        if (!alert.analysisNote.isNullOrBlank()) {
                                            Text(
                                                text = alert.analysisNote,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = RaiTextMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RaiTopBar(title = "About RAI", onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                RaiCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        RaiLogo(size = 72.dp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("RAI", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Recognizing Artificial Influence",
                            style = MaterialTheme.typography.titleMedium,
                            color = RaiBlue
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "\"Your Mind. Your Decisions. Your Control.\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RaiTextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            color = RaiTextMuted
                        )
                    }
                }
            }

            item {
                RaiCard {
                    SectionHeader(
                        title = "Project Mission",
                        subtitle = "RAI: A Privacy-Preserving AI-Based Digital Influence Detection and Decision Protection System"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "RAI helps people recognize linguistic influence techniques—such as artificial urgency, fear framing, FOMO, scarcity, social pressure, authority cues, and financial manipulation signals—so users can pause and decide intentionally.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "RAI is an awareness and decision-support tool. It does not perform psychological evaluations, does not claim certainty, and respects user privacy by running on-device by default.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RaiTopBar(title = "Privacy Policy", onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                RaiCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = RaiBlue)
                        Text("Honest Privacy Commitments", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    PolicyParagraph(
                        "1. On-Device Default Processing",
                        "RAI's built-in heuristic engine, URL structural inspector, and Google ML Kit screenshot OCR execute locally on your device. No content is transmitted off-device unless you explicitly enable External AI and provide consent."
                    )
                    PolicyParagraph(
                        "2. Optional External AI Transmission",
                        "If you configure your own API key and enable External AI with consent, only the text you submit for analysis is transmitted over HTTPS to your chosen provider. API keys are encrypted locally using AndroidKeyStore AES-256-GCM and are never logged."
                    )
                    PolicyParagraph(
                        "3. Local Storage & User Control",
                        "Saved analyses are stored locally in a private Room database. You can disable history storage, export your saved records as JSON, clear history, or delete all local data and keys at any time."
                    )
                    PolicyParagraph(
                        "4. Safe Link Inspection",
                        "RAI never fetches, resolves, or executes submitted URLs, protecting you from SSRF, automatic tracking pixels, or unintended IP exposure."
                    )
                    PolicyParagraph(
                        "5. Optional Notification Awareness",
                        "Notification access is off by default and requires explicit Android OS permission. RAI skips OTP/verification-code patterns, never stores raw notification text, and never uploads notification data."
                    )
                }
            }
        }
    }
}

@Composable
private fun PolicyParagraph(title: String, body: String) {
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(text = title, style = MaterialTheme.typography.labelLarge, color = RaiTextPrimary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = body, style = MaterialTheme.typography.bodyMedium, color = RaiTextSecondary)
    }
}

@Composable
fun SharePreviewScreen(
    uiState: SharePreviewUiState,
    onToggleEditText: () -> Unit,
    onTextChange: (String) -> Unit,
    onManualTranscriptChange: (String) -> Unit,
    onToggleExternalConsent: (Boolean) -> Unit,
    onRemoveText: () -> Unit,
    onRemoveUrl: (String) -> Unit,
    onInspectUrl: (String) -> Unit,
    onRemoveMedia: (String) -> Unit,
    onClearAll: () -> Unit,
    onAnalyzeContent: () -> Unit,
    onCancelProcessing: () -> Unit,
    onCancel: () -> Unit,
    onReturnHome: () -> Unit
) {
    val context = LocalContext.current
    val payload = uiState.payload
    val routingPlan = remember(payload) { payload?.buildRoutingPlan() }
    val hasAnalyzable = payload?.hasAnalyzableContent == true

    var previewVideoUri by remember { mutableStateOf<String?>(null) }
    var playingAudioId by remember { mutableStateOf<String?>(null) }
    val activeAudioPlayer = remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                activeAudioPlayer.value?.stop()
                activeAudioPlayer.value?.release()
                activeAudioPlayer.value = null
            }
        }
    }

    if (previewVideoUri != null) {
        Dialog(onDismissRequest = { previewVideoUri = null }) {
            RaiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Video Preview", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { previewVideoUri = null }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close preview")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setVideoURI(Uri.parse(previewVideoUri))
                            setOnPreparedListener { start() }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                )
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RaiTopBar(title = "Content received", onBack = onCancel)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header & detected media classification
            item {
                RaiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, tint = RaiViolet)
                            Column {
                                Text("Content received", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Review the content before analyzing it.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RaiTextSecondary
                                )
                            }
                        }
                        if (routingPlan != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = RaiBlueSoft,
                                border = BorderStroke(1.dp, RaiBlueBorder)
                            ) {
                                Text(
                                    text = routingPlan.detectedKind.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RaiBlue,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Nothing is analyzed or uploaded automatically. Edit, remove items, or review processing options below.",
                        style = MaterialTheme.typography.labelMedium,
                        color = RaiTextMuted
                    )
                }
            }

            // Social media link limitation notice (when platform URL is shared without local media)
            if (routingPlan != null && routingPlan.socialMediaUrls.isNotEmpty() && !routingPlan.hasLocalMedia) {
                item {
                    val platform = ShareContentParser.detectSocialPlatform(routingPlan.socialMediaUrls.first()) ?: "Social media"
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RaiBlueSoft,
                        border = BorderStroke(1.dp, RaiBlueBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "RAI received the link, but the actual media was not accessible for direct analysis.",
                                style = MaterialTheme.typography.labelLarge,
                                color = RaiBlue
                            )
                            Text(
                                text = "$platform shares a link rather than the video/audio file itself. RAI respects platform access controls and does not scrape remote streams. Alternatives:",
                                style = MaterialTheme.typography.bodyMedium,
                                color = RaiTextPrimary
                            )
                            Text(
                                text = "• Share the actual video or audio file if $platform allows saving/sharing it.\n" +
                                    "• Paste captions or a transcript in the text box below.\n" +
                                    "• Share a screenshot for on-device OCR analysis.",
                                style = MaterialTheme.typography.labelMedium,
                                color = RaiTextSecondary
                            )
                        }
                    }
                }
            }

            // Warning / unsupported items notice if any
            if (!payload?.warningMessage.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SignalElevatedBg,
                        border = BorderStroke(1.dp, SignalElevatedBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = SignalElevatedFg, modifier = Modifier.size(18.dp))
                            Text(
                                text = payload?.warningMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SignalElevatedFg
                            )
                        }
                    }
                }
            }

            // Empty / Cleared state
            if (payload == null || (!hasAnalyzable && payload.mediaItems.isEmpty())) {
                item {
                    RaiCard {
                        Text(
                            text = "No analyzable content",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Add text using Edit Text, or return to the Home screen.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RaiTextSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onToggleEditText,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RaiBorder)
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Edit Text")
                        }
                    }
                }
            }

            // Shared Text block (view / edit / remove)
            if (payload != null && (payload.text.isNotBlank() || uiState.isEditingText)) {
                item {
                    RaiCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Shared Text", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = onToggleEditText) {
                                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (uiState.isEditingText) "Done" else "Edit Text")
                                }
                                TextButton(onClick = onRemoveText) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp), tint = SignalHighFg)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Remove Content", color = SignalHighFg)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        if (uiState.isEditingText) {
                            OutlinedTextField(
                                value = payload.text,
                                onValueChange = onTextChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                placeholder = { Text("Enter or edit shared text...", color = RaiTextMuted) },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = RaiBlue,
                                    unfocusedBorderColor = RaiBorder,
                                    focusedContainerColor = RaiSurfaceSubtle,
                                    unfocusedContainerColor = RaiSurfaceSubtle
                                )
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = RaiSurfaceSubtle,
                                border = BorderStroke(1.dp, RaiBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = payload.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = RaiTextPrimary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${payload.text.length} characters",
                            style = MaterialTheme.typography.labelMedium,
                            color = RaiTextMuted
                        )
                    }
                }
            }

            // Detected URLs inside shared text
            if (payload != null && payload.extractedUrls.isNotEmpty()) {
                item {
                    RaiCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.Link, contentDescription = null, tint = RaiBlue, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Detected Links (${payload.extractedUrls.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Links are inspected offline and are never opened or fetched automatically.",
                            style = MaterialTheme.typography.labelMedium,
                            color = RaiTextMuted
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            payload.extractedUrls.forEach { url ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = RaiSurfaceSubtle,
                                    border = BorderStroke(1.dp, RaiBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = url,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontFamily = FontFamily.Monospace,
                                            color = RaiBlue,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        TextButton(
                                            onClick = { onInspectUrl(url) },
                                            enabled = !uiState.isProcessing
                                        ) {
                                            Text("Inspect")
                                        }
                                        IconButton(
                                            onClick = { onRemoveUrl(url) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Close,
                                                contentDescription = "Remove link",
                                                tint = SignalHighFg,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Shared Videos
            if (payload != null && payload.videos.isNotEmpty()) {
                item {
                    RaiCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Videocam, contentDescription = null, tint = RaiBlue)
                            Text("Shared Video (${payload.videos.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            payload.videos.forEach { vid ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = RaiSurfaceSubtle,
                                    border = BorderStroke(1.dp, RaiBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        if (vid.loadError != null) {
                                            Text(
                                                text = "${vid.displayName}: ${vid.loadError}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = SignalHighFg
                                            )
                                        } else {
                                            if (vid.thumbnailUriString != null) {
                                                AsyncImage(
                                                    model = Uri.parse(vid.thumbnailUriString),
                                                    contentDescription = vid.displayName,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(170.dp)
                                                        .clip(RoundedCornerShape(10.dp)),
                                                    contentScale = ContentScale.Crop
                                                )
                                                Spacer(modifier = Modifier.height(8.dp))
                                            }
                                            Text(vid.displayName, style = MaterialTheme.typography.labelLarge)
                                            val durationLabel = MediaMetadataInspector.formatDuration(vid.durationMs)
                                            Text(
                                                text = buildString {
                                                    append(vid.mimeType ?: "Video")
                                                    durationLabel?.let { append(" • $it") }
                                                    append(if (vid.hasAudioTrack) " • Audio track detected" else " • Silent video")
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = RaiTextSecondary
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = { previewVideoUri = vid.uriString },
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.dp, RaiBorder)
                                                ) {
                                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Preview Video")
                                                }
                                                OutlinedButton(
                                                    onClick = { onRemoveMedia(vid.id) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.dp, RaiBorder)
                                                ) {
                                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = SignalHighFg)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Remove", color = SignalHighFg)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Shared Audio files
            if (payload != null && payload.audios.isNotEmpty()) {
                item {
                    RaiCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.AudioFile, contentDescription = null, tint = RaiViolet)
                            Text("Shared Audio (${payload.audios.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            payload.audios.forEach { aud ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = RaiSurfaceSubtle,
                                    border = BorderStroke(1.dp, RaiBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        if (aud.loadError != null) {
                                            Text("${aud.displayName}: ${aud.loadError}", color = SignalHighFg)
                                        } else {
                                            Text(aud.displayName, style = MaterialTheme.typography.labelLarge)
                                            val dur = MediaMetadataInspector.formatDuration(aud.durationMs)
                                            val kb = (aud.sizeBytes / 1024L).coerceAtLeast(1L)
                                            Text(
                                                text = "${aud.mimeType ?: "Audio"}${dur?.let { " • $it" } ?: ""} • ${kb} KB",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = RaiTextSecondary
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                val isPlayingThis = playingAudioId == aud.id
                                                OutlinedButton(
                                                    onClick = {
                                                        runCatching {
                                                            activeAudioPlayer.value?.stop()
                                                            activeAudioPlayer.value?.release()
                                                            activeAudioPlayer.value = null
                                                        }
                                                        if (isPlayingThis) {
                                                            playingAudioId = null
                                                        } else {
                                                            runCatching {
                                                                val mp = MediaPlayer().apply {
                                                                    setDataSource(context, Uri.parse(aud.uriString))
                                                                    setOnCompletionListener { playingAudioId = null }
                                                                    prepare()
                                                                    start()
                                                                }
                                                                activeAudioPlayer.value = mp
                                                                playingAudioId = aud.id
                                                            }
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.dp, RaiBorder)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isPlayingThis) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(if (isPlayingThis) "Stop" else "Play Preview")
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        if (playingAudioId == aud.id) {
                                                            runCatching {
                                                                activeAudioPlayer.value?.stop()
                                                                activeAudioPlayer.value?.release()
                                                                activeAudioPlayer.value = null
                                                            }
                                                            playingAudioId = null
                                                        }
                                                        onRemoveMedia(aud.id)
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.dp, RaiBorder)
                                                ) {
                                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = SignalHighFg)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Remove", color = SignalHighFg)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Shared Images (single or multiple)
            if (payload != null && payload.images.isNotEmpty()) {
                item {
                    RaiCard {
                        Text(
                            text = "Shared Images (${payload.images.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Images are processed locally via on-device ML Kit OCR when you tap Analyze Content.",
                            style = MaterialTheme.typography.labelMedium,
                            color = RaiTextMuted
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(payload.images, key = { it.id }) { img ->
                                var imageLoadFailed by remember(img.id) { mutableStateOf(img.loadError != null) }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = RaiSurfaceSubtle,
                                    border = BorderStroke(1.dp, RaiBorder),
                                    modifier = Modifier.width(190.dp)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        if (img.loadError != null || imageLoadFailed) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(140.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(RaiBorder.copy(alpha = 0.4f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier.padding(8.dp)
                                                ) {
                                                    Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = SignalHighFg)
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = img.loadError ?: "Preview unavailable",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = SignalHighFg
                                                    )
                                                }
                                            }
                                        } else {
                                            AsyncImage(
                                                model = Uri.parse(img.uriString),
                                                contentDescription = img.displayName,
                                                onError = { imageLoadFailed = true },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(140.dp)
                                                    .clip(RoundedCornerShape(10.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = img.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        OutlinedButton(
                                            onClick = { onRemoveMedia(img.id) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, RaiBorder),
                                            contentPadding = PaddingValues(vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp), tint = SignalHighFg)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Remove Image", style = MaterialTheme.typography.labelMedium, color = SignalHighFg)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Optional manual transcript/captions box for Video / Audio
            if (payload != null && (payload.hasAnalyzableVideos || payload.hasAnalyzableAudios)) {
                item {
                    RaiCard {
                        Text("Optional Transcript / Captions", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Paste spoken quotes or captions if you want them analyzed locally alongside the media.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RaiTextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = payload.manualTranscriptOrContext,
                            onValueChange = onManualTranscriptChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp),
                            placeholder = { Text("Optional transcript or context...", color = RaiTextMuted) },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = RaiBlue,
                                unfocusedBorderColor = RaiBorder,
                                focusedContainerColor = RaiSurfaceSubtle,
                                unfocusedContainerColor = RaiSurfaceSubtle
                            )
                        )
                    }
                }
            }

            // Optional external AI / audio transcription opt-in (only if configured in Settings; default OFF)
            if (uiState.externalAiAvailable) {
                item {
                    RaiCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Use External AI & Transcription", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Off by default. Turn on only if you consent to sending this shared content/audio over HTTPS to your configured provider.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RaiTextSecondary
                                )
                            }
                            Switch(
                                checked = uiState.allowExternalProcessingForShare,
                                onCheckedChange = onToggleExternalConsent
                            )
                        }
                    }
                }
            }

            // Visible Processing Stages (shown when relevant)
            if (uiState.pipelineStages.isNotEmpty()) {
                item {
                    RaiCard {
                        Text("Processing Pipeline", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            uiState.pipelineStages.forEach { stage ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    when (stage.status) {
                                        StageExecutionStatus.COMPLETED ->
                                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SignalLowFg, modifier = Modifier.size(18.dp))
                                        StageExecutionStatus.IN_PROGRESS ->
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = RaiBlue)
                                        StageExecutionStatus.SKIPPED ->
                                            Icon(Icons.Outlined.SkipNext, contentDescription = null, tint = SignalElevatedFg, modifier = Modifier.size(18.dp))
                                        StageExecutionStatus.FAILED ->
                                            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = SignalHighFg, modifier = Modifier.size(18.dp))
                                        StageExecutionStatus.PENDING ->
                                            Icon(Icons.Outlined.Info, contentDescription = null, tint = RaiTextMuted, modifier = Modifier.size(18.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stage.id.title, style = MaterialTheme.typography.labelLarge)
                                        if (stage.detail.isNotBlank()) {
                                            Text(stage.detail, style = MaterialTheme.typography.labelMedium, color = RaiTextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!uiState.statusNotice.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SignalElevatedBg,
                        border = BorderStroke(1.dp, SignalElevatedBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.statusNotice,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SignalElevatedFg,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Primary & Secondary Review Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (uiState.isProcessing) {
                        OutlinedButton(
                            onClick = onCancelProcessing,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SignalHighFg)
                        ) {
                            Icon(Icons.Outlined.Cancel, contentDescription = null, tint = SignalHighFg, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Cancel Processing", color = SignalHighFg)
                        }
                    } else {
                        Button(
                            onClick = onAnalyzeContent,
                            enabled = hasAnalyzable,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                        ) {
                            Icon(Icons.Outlined.Psychology, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Analyze Content")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onClearAll,
                            enabled = payload != null && (payload.text.isNotBlank() || payload.mediaItems.isNotEmpty() || payload.extractedUrls.isNotEmpty() || payload.manualTranscriptOrContext.isNotBlank()),
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RaiBorder)
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(17.dp), tint = SignalHighFg)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear All", color = SignalHighFg)
                        }

                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RaiBorder)
                        ) {
                            Text("Cancel")
                        }
                    }

                    OutlinedButton(
                        onClick = onReturnHome,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RaiBorder)
                    ) {
                        Icon(Icons.Outlined.Home, contentDescription = null, modifier = Modifier.size(18.dp), tint = RaiBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Return to Home")
                    }
                }
            }
        }
    }
}
