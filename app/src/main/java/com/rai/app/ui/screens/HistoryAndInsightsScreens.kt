package com.rai.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rai.app.domain.model.AnalysisType
import com.rai.app.domain.model.PatternInsightSummary
import com.rai.app.domain.model.SignalLevel
import com.rai.app.ui.components.EmptyStateCard
import com.rai.app.ui.components.RaiCard
import com.rai.app.ui.components.RaiConfirmDialog
import com.rai.app.ui.components.SectionHeader
import com.rai.app.ui.components.SignalLevelBadge
import com.rai.app.ui.components.SignalTrendLineChart
import com.rai.app.ui.components.TechniqueFrequencyBarChart
import com.rai.app.ui.theme.RaiBlue
import com.rai.app.ui.theme.RaiBorder
import com.rai.app.ui.theme.RaiSurface
import com.rai.app.ui.theme.RaiSurfaceSubtle
import com.rai.app.ui.theme.RaiTextMuted
import com.rai.app.ui.theme.RaiTextPrimary
import com.rai.app.ui.theme.RaiTextSecondary
import com.rai.app.ui.theme.RaiViolet
import com.rai.app.ui.theme.SignalElevatedBg
import com.rai.app.ui.theme.SignalElevatedBorder
import com.rai.app.ui.theme.SignalElevatedFg
import com.rai.app.ui.theme.SignalHighFg
import com.rai.app.ui.viewmodel.HistoryUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    uiState: HistoryUiState,
    onSearchChange: (String) -> Unit,
    onSelectSignalFilter: (SignalLevel?) -> Unit,
    onSelectTypeFilter: (AnalysisType?) -> Unit,
    onOpenRecord: (id: String, type: AnalysisType) -> Unit,
    onDeleteRecord: (String) -> Unit,
    onDeleteAll: () -> Unit,
    onNavigateToAnalyze: () -> Unit
) {
    var confirmClearAll by remember { mutableStateOf(false) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    if (confirmClearAll) {
        RaiConfirmDialog(
            title = "Clear All History?",
            message = "This permanently removes all locally saved analysis records from this device.",
            confirmText = "Delete All",
            isDestructive = true,
            onConfirm = {
                confirmClearAll = false
                onDeleteAll()
            },
            onDismiss = { confirmClearAll = false }
        )
    }

    pendingDeleteId?.let { targetId ->
        RaiConfirmDialog(
            title = "Delete Record?",
            message = "Remove this saved analysis from your local history?",
            confirmText = "Delete",
            isDestructive = true,
            onConfirm = {
                pendingDeleteId = null
                onDeleteRecord(targetId)
            },
            onDismiss = { pendingDeleteId = null }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Analysis History", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "${uiState.records.size} matching local record(s)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextSecondary
                    )
                }
                if (uiState.records.isNotEmpty() || uiState.searchQuery.isNotBlank() || uiState.selectedSignalFilter != null || uiState.selectedTypeFilter != null) {
                    IconButton(onClick = { confirmClearAll = true }) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = "Delete All History",
                            tint = SignalHighFg
                        )
                    }
                }
            }
        }

        if (!uiState.historyStorageEnabled) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SignalElevatedBg,
                    border = BorderStroke(1.dp, SignalElevatedBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Auto-saving to history is disabled in Privacy Settings. Only records you explicitly save will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SignalElevatedFg,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search saved text, summaries, or techniques...", color = RaiTextMuted) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = RaiBlue) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RaiBlue,
                    unfocusedBorderColor = RaiBorder,
                    focusedContainerColor = RaiSurface,
                    unfocusedContainerColor = RaiSurface
                )
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedSignalFilter == null,
                        onClick = { onSelectSignalFilter(null) },
                        label = { Text("All Signals") }
                    )
                    SignalLevel.entries.forEach { level ->
                        FilterChip(
                            selected = uiState.selectedSignalFilter == level,
                            onClick = { onSelectSignalFilter(level) },
                            label = { Text(level.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedTypeFilter == null,
                        onClick = { onSelectTypeFilter(null) },
                        label = { Text("All Types") }
                    )
                    AnalysisType.entries.forEach { type ->
                        FilterChip(
                            selected = uiState.selectedTypeFilter == type,
                            onClick = { onSelectTypeFilter(type) },
                            label = { Text(type.label) }
                        )
                    }
                }
            }
        }

        if (uiState.records.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.History,
                    title = "No saved records found",
                    description = if (uiState.searchQuery.isNotBlank() || uiState.selectedSignalFilter != null || uiState.selectedTypeFilter != null) {
                        "Try clearing your search or filters."
                    } else {
                        "Your locally saved text, link, image, and shared analyses will appear here."
                    },
                    action = {
                        Button(onClick = onNavigateToAnalyze) {
                            Text("Analyze Content")
                        }
                    }
                )
            }
        } else {
            items(uiState.records, key = { it.analysisResult.id }) { record ->
                val item = record.analysisResult
                val fmt = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
                val primaryCategory = item.detectedTechniques.firstOrNull()?.displayName
                    ?: if (item.analysisType == AnalysisType.LINK) "Link Structure Inspection" else "Low / Minimal Signals"

                RaiCard(onClick = { onOpenRecord(item.id, item.analysisType) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${item.analysisType.label} • ${fmt.format(Date(item.timestampMillis))}",
                            style = MaterialTheme.typography.labelMedium,
                            color = RaiTextMuted,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { pendingDeleteId = item.id },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete record",
                                tint = RaiTextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.originalContent,
                        style = MaterialTheme.typography.bodyLarge,
                        color = RaiTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = primaryCategory,
                            style = MaterialTheme.typography.labelMedium,
                            color = RaiViolet,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        SignalLevelBadge(level = item.overallSignalLevel)
                    }
                }
            }
        }
    }
}

@Composable
fun InsightsScreen(
    insights: PatternInsightSummary,
    onNavigateToAnalyze: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Pattern Insights", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Recurring signals observed in your saved analyses.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = RaiTextSecondary
                )
            }
        }

        if (insights.totalSavedAnalyses == 0) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Analytics,
                    title = "No saved analyses yet",
                    description = "Pattern Insights only summarizes content you explicitly analyze and save locally. Unsaved sessions are excluded.",
                    action = {
                        Button(onClick = onNavigateToAnalyze) {
                            Text("Start an Analysis")
                        }
                    }
                )
            }
        } else {
            item {
                RaiCard {
                    Text(
                        text = "Summary (${insights.totalSavedAnalyses} Saved Record${if (insights.totalSavedAnalyses == 1) "" else "s"})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = insights.summaryStatement,
                        style = MaterialTheme.typography.bodyLarge,
                        color = RaiTextPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SignalLevel.entries.forEach { level ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = (insights.signalLevelCounts[level] ?: 0).toString(),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = RaiBlue,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = level.name.lowercase().replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RaiTextMuted
                                )
                            }
                        }
                    }
                }
            }

            if (insights.topTechniques.isNotEmpty()) {
                item {
                    RaiCard {
                        SectionHeader(
                            title = "Most Frequently Detected Techniques",
                            subtitle = "Observed across saved analyses"
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        TechniqueFrequencyBarChart(items = insights.topTechniques.take(6))
                    }
                }
            }

            if (insights.trendPoints.isNotEmpty()) {
                item {
                    RaiCard {
                        SectionHeader(
                            title = "Signal History Over Time",
                            subtitle = "Signal intensity scores across recent saved items"
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        SignalTrendLineChart(points = insights.trendPoints)
                    }
                }
            }

            if (insights.recurringCallsToAction.isNotEmpty()) {
                item {
                    RaiCard {
                        SectionHeader(
                            title = "Similar Calls to Action Observed",
                            subtitle = "Common action prompts appearing in saved items"
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            insights.recurringCallsToAction.forEach { cta ->
                                Text(
                                    text = "• $cta",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RaiTextPrimary
                                )
                            }
                        }
                    }
                }
            }

            item {
                RaiCard(containerColor = RaiSurfaceSubtle) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = RaiTextSecondary, modifier = Modifier.size(18.dp))
                        Text("Analytical Boundaries", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = insights.ethicsDisclaimer,
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextSecondary
                    )
                }
            }
        }
    }
}
