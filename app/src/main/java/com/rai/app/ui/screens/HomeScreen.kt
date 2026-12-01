package com.rai.app.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rai.app.domain.model.AnalysisType
import com.rai.app.ui.components.EmptyStateCard
import com.rai.app.ui.components.RaiCard
import com.rai.app.ui.components.RaiLogo
import com.rai.app.ui.components.SectionHeader
import com.rai.app.ui.components.SignalLevelBadge
import com.rai.app.ui.theme.RaiBlue
import com.rai.app.ui.theme.RaiBlueSoft
import com.rai.app.ui.theme.RaiBorder
import com.rai.app.ui.theme.RaiSurface
import com.rai.app.ui.theme.RaiSurfaceSubtle
import com.rai.app.ui.theme.RaiTextMuted
import com.rai.app.ui.theme.RaiTextPrimary
import com.rai.app.ui.theme.RaiTextSecondary
import com.rai.app.ui.theme.RaiViolet
import com.rai.app.ui.theme.RaiVioletSoft
import com.rai.app.ui.theme.SignalHighFg
import com.rai.app.ui.viewmodel.HomeUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onInputChange: (String) -> Unit,
    onQuickAnalyze: () -> Unit,
    onOpenContentAnalysis: () -> Unit,
    onOpenLinkAnalysis: () -> Unit,
    onOpenImageAnalysis: () -> Unit,
    onOpenVideoUpload: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenSavedRecord: (id: String, type: AnalysisType) -> Unit
) {
    var showShareGuideDialog by remember { mutableStateOf(false) }

    if (showShareGuideDialog) {
        AlertDialog(
            onDismissRequest = { showShareGuideDialog = false },
            containerColor = RaiSurface,
            title = { Text("Share Content to RAI") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Send messages, links, images, videos, or audio files directly from other Android apps into RAI for review:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "1. Open Instagram, YouTube, WhatsApp, Telegram, X, Facebook, Chrome, Gallery, or Google Photos.\n" +
                            "2. Select a message, link, image, video, or audio clip.\n" +
                            "3. Tap Share and choose RAI.\n" +
                            "4. Review the received content before running analysis.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextPrimary
                    )
                    Text(
                        text = "Support depends on what each source app exposes through Android's Share sheet.",
                        style = MaterialTheme.typography.labelMedium,
                        color = RaiTextMuted
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showShareGuideDialog = false }) {
                    Text("Got it")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RaiLogo(size = 38.dp)
                    Column {
                        Text(
                            text = "RAI",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Recognizing Artificial Influence",
                            style = MaterialTheme.typography.labelMedium,
                            color = RaiTextMuted
                        )
                    }
                }
                Row {
                    IconButton(onClick = onOpenAbout) {
                        Icon(Icons.Outlined.Info, contentDescription = "About RAI", tint = RaiTextSecondary)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = RaiTextSecondary)
                    }
                }
            }
        }

        // Greeting Hero
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Think before you trust.",
                    style = MaterialTheme.typography.headlineLarge,
                    color = RaiTextPrimary
                )
                Text(
                    text = "Understand the influence behind digital content.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = RaiTextSecondary
                )
            }
        }

        // Analysis Input Card
        item {
            RaiCard {
                Text(
                    text = "Quick Content Check",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = uiState.inputText,
                    onValueChange = onInputChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp),
                    placeholder = {
                        Text(
                            "Paste a message, advertisement, post or suspicious content...",
                            color = RaiTextMuted
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RaiBlue,
                        unfocusedBorderColor = RaiBorder,
                        focusedContainerColor = RaiSurfaceSubtle,
                        unfocusedContainerColor = RaiSurfaceSubtle
                    )
                )

                if (!uiState.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = uiState.errorMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = SignalHighFg
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onQuickAnalyze,
                    enabled = !uiState.isAnalyzing,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                ) {
                    if (uiState.isAnalyzing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Analyzing Signals...")
                    } else {
                        Icon(Icons.Outlined.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Analyze Content")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionOutlineButton(
                        icon = Icons.Outlined.Link,
                        label = "Analyze Link",
                        onClick = onOpenLinkAnalysis,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionOutlineButton(
                        icon = Icons.Outlined.ImageSearch,
                        label = "Analyze Image",
                        onClick = onOpenImageAnalysis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = onOpenVideoUpload,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RaiViolet)
                ) {
                    Icon(Icons.Outlined.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Upload Video for Analysis")
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { showShareGuideDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RaiBorder)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = RaiViolet)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("How to Share Content to RAI", color = RaiTextPrimary)
                }
            }
        }

        // 2x2 Dashboard Status Cards
        item {
            SectionHeader(
                title = "Workspace Overview",
                subtitle = "Live status backed by your local device storage."
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardTileCard(
                        icon = Icons.AutoMirrored.Outlined.TextSnippet,
                        title = "Analyze Content",
                        subtitle = "Detailed workspace & AI mode",
                        accent = RaiBlue,
                        softBg = RaiBlueSoft,
                        onClick = onOpenContentAnalysis,
                        modifier = Modifier.weight(1f)
                    )
                    DashboardTileCard(
                        icon = Icons.Outlined.History,
                        title = "Recent Analyses",
                        subtitle = if (uiState.savedCount == 0) "No saved records yet" else "${uiState.savedCount} saved record(s)",
                        accent = RaiViolet,
                        softBg = RaiVioletSoft,
                        onClick = onOpenHistory,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardTileCard(
                        icon = Icons.Outlined.Analytics,
                        title = "Pattern Insights",
                        subtitle = uiState.topInsightHeadline ?: "Awaiting saved records",
                        accent = RaiViolet,
                        softBg = RaiVioletSoft,
                        onClick = onOpenInsights,
                        modifier = Modifier.weight(1f)
                    )
                    DashboardTileCard(
                        icon = Icons.Outlined.Shield,
                        title = "Privacy Status",
                        subtitle = buildString {
                            append(if (uiState.externalAiConfigured) "Gemini Backend On" else "On-Device Only")
                            append(" • ")
                            append(if (uiState.historyEnabled) "History On" else "History Off")
                        },
                        accent = RaiBlue,
                        softBg = RaiBlueSoft,
                        onClick = onOpenPrivacy,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Recent Activity backed by real Room DB
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "Recent Activity",
                    subtitle = "Saved analyses stored locally on this device",
                    modifier = Modifier.weight(1f)
                )
                if (uiState.recentRecords.isNotEmpty()) {
                    Text(
                        text = "View All",
                        style = MaterialTheme.typography.labelLarge,
                        color = RaiBlue,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenHistory)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (uiState.recentRecords.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.History,
                    title = "No saved activity yet",
                    description = if (uiState.historyEnabled) {
                        "Analyze a message, link, or screenshot above to build your private local record."
                    } else {
                        "History storage is currently paused in Privacy Settings. You can still run analyses or save individual results manually."
                    }
                )
            }
        } else {
            items(uiState.recentRecords, key = { it.analysisResult.id }) { record ->
                val item = record.analysisResult
                val dateFmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                RaiCard(onClick = { onOpenSavedRecord(item.id, item.analysisType) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${item.analysisType.label} • ${dateFmt.format(Date(item.timestampMillis))}",
                            style = MaterialTheme.typography.labelMedium,
                            color = RaiTextMuted
                        )
                        SignalLevelBadge(level = item.overallSignalLevel)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = item.originalContent,
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun QuickActionOutlineButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, RaiBorder),
        contentPadding = PaddingValues(horizontal = 10.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = RaiBlue)
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DashboardTileCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    softBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    RaiCard(onClick = onClick, modifier = modifier) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(softBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelMedium,
            color = RaiTextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
