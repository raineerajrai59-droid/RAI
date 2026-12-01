package com.rai.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.rai.app.domain.model.AnalysisResult
import com.rai.app.domain.model.ComprehensiveAnalysisReport
import com.rai.app.domain.model.DetectedTechnique
import com.rai.app.domain.model.EvidenceSpan
import com.rai.app.domain.model.UserImpactInfo
import com.rai.app.ui.components.EmptyStateCard
import com.rai.app.ui.components.ProviderModeBadge
import com.rai.app.ui.components.RaiCard
import com.rai.app.ui.components.RaiTopBar
import com.rai.app.ui.components.SectionHeader
import com.rai.app.ui.components.SignalLevelBadge
import com.rai.app.ui.components.SignalMeterBar
import com.rai.app.ui.components.palette
import com.rai.app.ui.theme.RaiBlue
import com.rai.app.ui.theme.RaiBlueBorder
import com.rai.app.ui.theme.RaiBlueSoft
import com.rai.app.ui.theme.RaiBorder
import com.rai.app.ui.theme.RaiSurface
import com.rai.app.ui.theme.RaiSurfaceSubtle
import com.rai.app.ui.theme.RaiTextMuted
import com.rai.app.ui.theme.RaiTextPrimary
import com.rai.app.ui.theme.RaiTextSecondary
import com.rai.app.ui.theme.RaiViolet
import com.rai.app.ui.theme.RaiVioletBorder
import com.rai.app.ui.theme.RaiVioletSoft
import com.rai.app.ui.theme.SignalElevatedBg
import com.rai.app.ui.theme.SignalElevatedBorder
import com.rai.app.ui.theme.SignalElevatedFg
import com.rai.app.ui.theme.SignalHighFg
import com.rai.app.ui.theme.SignalLowBg
import com.rai.app.ui.theme.SignalLowBorder
import com.rai.app.ui.theme.SignalLowFg
import com.rai.app.ui.viewmodel.ContentAnalysisUiState
import com.rai.app.ui.viewmodel.ResultScreenUiState

@Composable
fun ContentAnalysisScreen(
    uiState: ContentAnalysisUiState,
    onTextChange: (String) -> Unit,
    onToggleExternalAi: (Boolean) -> Unit,
    onClear: () -> Unit,
    onAnalyze: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RaiTopBar(title = "Content Analysis", onBack = onBack)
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
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Paste or Type Content",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (uiState.inputText.isNotEmpty()) {
                            TextButton(onClick = onClear) {
                                Text("Clear")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.inputText,
                        onValueChange = onTextChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp),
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

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${uiState.inputText.length} characters",
                        style = MaterialTheme.typography.labelMedium,
                        color = RaiTextMuted
                    )

                    if (!uiState.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = SignalHighFg
                        )
                    }
                }
            }

            // Analysis Mode Selection
            item {
                RaiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Analysis Engine",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (uiState.externalAiAvailable && uiState.useExternalAi) {
                                    "Will send submitted text over HTTPS to ${uiState.externalAiProviderLabel}."
                                } else {
                                    "On-device heuristic rules only. No text leaves your device."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = RaiTextSecondary
                            )
                        }
                        if (uiState.externalAiAvailable) {
                            Switch(
                                checked = uiState.useExternalAi,
                                onCheckedChange = onToggleExternalAi
                            )
                        }
                    }

                    if (uiState.externalAiAvailable && uiState.useExternalAi) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RaiBlueSoft,
                            border = BorderStroke(1.dp, RaiBlueBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.CloudUpload, contentDescription = null, tint = RaiBlue, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Gemini AI Backend enabled: Only submitted content is sent to RAI's secure backend. On-device rules act as transparent fallback.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RaiBlue
                                )
                            }
                        }
                    }
                }
            }

            // Analyze Button
            item {
                Button(
                    onClick = onAnalyze,
                    enabled = !uiState.isAnalyzing,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                ) {
                    if (uiState.isAnalyzing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Analyzing Influence Signals...")
                    } else {
                        Icon(Icons.Outlined.Psychology, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Run Influence Analysis")
                    }
                }
            }
        }
    }
}

@Composable
fun AnalysisResultScreen(
    uiState: ResultScreenUiState,
    buildShareSummary: (AnalysisResult) -> String,
    onSaveToHistory: () -> Unit,
    onAnalyzeAgain: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RaiTopBar(title = "Analysis Result", onBack = onBack)
        }
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = RaiBlue)
                }
            }

            uiState.result == null -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateCard(
                        icon = Icons.Outlined.Info,
                        title = "No analysis result loaded",
                        description = "Run a content, link, or image analysis to inspect signals here.",
                        action = {
                            Button(onClick = onAnalyzeAgain) {
                                Text("Analyze Content")
                            }
                        }
                    )
                }
            }

            else -> {
                val result = uiState.result
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (!result.sourceLabel.isNullOrBlank()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = RaiVioletSoft,
                                border = BorderStroke(1.dp, RaiVioletBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, tint = RaiViolet, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = result.sourceLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = RaiViolet
                                    )
                                }
                            }
                        }
                    }

                    if (!uiState.fallbackNotice.isNullOrBlank()) {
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
                                        text = uiState.fallbackNotice,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SignalElevatedFg
                                    )
                                }
                            }
                        }
                    }

                    if (!uiState.statusBanner.isNullOrBlank()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = RaiBlueSoft,
                                border = BorderStroke(1.dp, RaiBlueBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = uiState.statusBanner,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = RaiBlue,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    // SECTION 1: Content Overview (+ Media Summary when applicable)
                    item {
                        RaiCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SignalLevelBadge(level = result.overallSignalLevel)
                                ProviderModeBadge(providerMode = result.providerMode)
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            SignalMeterBar(score = result.totalSignalScore, level = result.overallSignalLevel)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = result.signalStrengthDescription,
                                style = MaterialTheme.typography.labelLarge,
                                color = RaiTextPrimary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Content Overview",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = result.summary,
                                style = MaterialTheme.typography.bodyLarge,
                                color = RaiTextSecondary
                            )

                            val media = result.reportDetails?.mediaSummary
                            if (media != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = RaiSurfaceSubtle,
                                    border = BorderStroke(1.dp, RaiBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Type: ${media.mediaTypeLabel}" + (media.durationFormatted?.let { " • Duration: $it" } ?: ""),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = RaiTextPrimary
                                        )
                                        Text(
                                            text = "Media Processing: ${media.mediaProcessingStatus}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RaiTextSecondary
                                        )
                                        Text(
                                            text = "Transcription: ${media.transcriptionStatus}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RaiTextSecondary
                                        )
                                        Text(
                                            text = "Visual Analysis: ${media.visualAnalysisStatus}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RaiTextSecondary
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = result.providerDescription,
                                style = MaterialTheme.typography.labelMedium,
                                color = RaiTextMuted
                            )
                        }
                    }

                    // SECTION 1B: Impact on You & Your Decisions (User Impact & Decision Influence)
                    item {
                        val (effectiveImpact, isFallbackEstimated) = resolveUserImpact(result)
                        UserImpactCard(
                            userImpact = effectiveImpact,
                            isFallbackNotice = isFallbackEstimated
                        )
                    }

                    val comp = result.comprehensiveReport
                    if (comp != null) {
                        item {
                            ComprehensiveOverviewAndIntentCards(comp = comp)
                        }
                        if (comp.manipulationIndicators.isNotEmpty()) {
                            item {
                                ComprehensiveManipulationCard(comp = comp)
                            }
                        }
                        item {
                            ComprehensiveFactAndModalitiesCards(comp = comp)
                        }
                        item {
                            ComprehensiveFinalAssessmentCard(comp = comp)
                        }
                    }

                    // SECTION 2: What the Content Is Saying
                    val report = result.reportDetails
                    if (report != null) {
                        item {
                            RaiCard {
                                Text(
                                    text = "What the Content Is Saying",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = report.whatContentIsSaying,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = RaiTextPrimary
                                )
                                val media = report.mediaSummary
                                if (media != null && (!media.transcriptText.isNullOrBlank() || !media.visualOcrText.isNullOrBlank())) {
                                    if (!media.transcriptText.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text("Transcript / Spoken Content:", style = MaterialTheme.typography.labelLarge)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = RaiSurfaceSubtle,
                                            border = BorderStroke(1.dp, RaiBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = media.transcriptText.take(600),
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }
                                    if (!media.visualOcrText.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text("On-Screen Visual / OCR Text:", style = MaterialTheme.typography.labelLarge)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = RaiSurfaceSubtle,
                                            border = BorderStroke(1.dp, RaiBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = media.visualOcrText.take(600),
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // SECTION 3: Direction of Influence
                        item {
                            val dir = report.directionOfInfluence
                            RaiCard(
                                containerColor = RaiBlueSoft,
                                borderColor = RaiBlueBorder
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.Explore, contentDescription = null, tint = RaiBlue, modifier = Modifier.size(22.dp))
                                    Text(
                                        text = "Direction of Influence",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = RaiBlue
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Primary Apparent Direction",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RaiTextMuted
                                )
                                Text(
                                    text = dir.primaryDirection,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RaiTextPrimary
                                )

                                if (dir.secondaryDirections.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Secondary Directions",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RaiTextMuted
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    dir.secondaryDirections.forEach { sec ->
                                        Text(
                                            text = "• $sec",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = RaiTextPrimary
                                        )
                                    }
                                }

                                if (dir.supportingEvidence.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Supporting Cues: ${dir.supportingEvidence.joinToString(", ") { "\"$it\"" }}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = RaiTextSecondary
                                    )
                                }

                                if (dir.alternativeInterpretations.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Alternative Interpretations",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = RaiTextPrimary
                                    )
                                    dir.alternativeInterpretations.forEach { alt ->
                                        Text(
                                            text = "• $alt",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = RaiTextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // SECTION 4b: Evidence Highlighting inside Original Text
                    item {
                        EvidenceHighlightingCard(
                            originalText = result.originalContent,
                            spans = result.evidenceSpans
                        )
                    }

                    // SECTION 4a: Potential Influence Techniques
                    item {
                        SectionHeader(
                            title = "Influence Techniques (${result.detectedTechniques.size})",
                            subtitle = "Signals indicate language patterns, not verified intent."
                        )
                    }

                    if (result.detectedTechniques.isEmpty()) {
                        item {
                            RaiCard {
                                Text(
                                    text = "No specific persuasion-pressure patterns crossed heuristic thresholds in this text.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RaiTextSecondary
                                )
                            }
                        }
                    } else {
                        items(result.detectedTechniques, key = { it.technique.name }) { technique ->
                            TechniqueDetailCard(technique = technique)
                        }
                    }

                    // SECTION 5: Emotional Signals
                    if (report != null && report.emotionalSignals.isNotEmpty()) {
                        item {
                            RaiCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.Mood, contentDescription = null, tint = RaiViolet, modifier = Modifier.size(20.dp))
                                    Text("Emotional Signals (Language Framing)", style = MaterialTheme.typography.titleMedium)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    report.emotionalSignals.forEach { emo ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = RaiSurfaceSubtle,
                                            border = BorderStroke(1.dp, RaiBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text(emo.emotion, style = MaterialTheme.typography.labelLarge, color = RaiViolet)
                                                if (emo.evidence.isNotEmpty()) {
                                                    Text(
                                                        text = "Cues: ${emo.evidence.joinToString(", ") { "\"$it\"" }}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = RaiBlue
                                                    )
                                                }
                                                Text(emo.framingNote, style = MaterialTheme.typography.bodyMedium, color = RaiTextSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // SECTION 6: Claims & Evidence
                    if (report != null && report.claimsAndEvidence.isNotEmpty()) {
                        item {
                            RaiCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.FactCheck, contentDescription = null, tint = RaiBlue, modifier = Modifier.size(20.dp))
                                    Text("Claims & Evidence", style = MaterialTheme.typography.titleMedium)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    report.claimsAndEvidence.forEach { claim ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = RaiSurfaceSubtle,
                                            border = BorderStroke(1.dp, RaiBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text(
                                                    text = claim.category.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = RaiBlue,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "\"${claim.statement}\"",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = RaiTextPrimary
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = claim.note,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = RaiTextMuted
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // SECTION 7: Persuasive Structure
                    val structure = report?.persuasiveStructure
                    if (structure != null && structure.stages.isNotEmpty()) {
                        item {
                            RaiCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.Route, contentDescription = null, tint = RaiViolet, modifier = Modifier.size(20.dp))
                                    Text("Persuasive Structure", style = MaterialTheme.typography.titleMedium)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = structure.stages.joinToString("  →  "),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = RaiBlue
                                )
                                if (structure.explanation.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = structure.explanation,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = RaiTextSecondary
                                    )
                                }
                            }
                        }
                    }

                    // SECTION 9: Decision Protection Suggestions
                    item {
                        RaiCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.Shield, contentDescription = null, tint = SignalLowFg, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "Decision Protection",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                result.suggestions.forEach { tip ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = SignalLowFg,
                                            modifier = Modifier.padding(top = 2.dp).size(16.dp)
                                        )
                                        Text(text = tip, style = MaterialTheme.typography.bodyMedium, color = RaiTextPrimary)
                                    }
                                }
                            }
                        }
                    }

                    // SECTION 8: Reflection Questions
                    item {
                        RaiCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = null, tint = RaiViolet, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "Reflection",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                result.reflectionQuestions.forEachIndexed { idx, question ->
                                    Text(
                                        text = "${idx + 1}. $question",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = RaiTextPrimary
                                    )
                                }
                            }
                        }
                    }

                    // SECTION 10: Limitations
                    item {
                        RaiCard(containerColor = RaiSurfaceSubtle) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.Info, contentDescription = null, tint = RaiTextSecondary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Limitations & Scope",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                result.limitations.forEach { caveat ->
                                    Text(
                                        text = "• $caveat",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = RaiTextSecondary
                                    )
                                }
                            }
                        }
                    }

                    // 8, 9, 10. Save, Analyze Again, Share Summary
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onSaveToHistory,
                                    enabled = !result.isSavedToHistory,
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, RaiBorder)
                                ) {
                                    Icon(
                                        imageVector = if (result.isSavedToHistory) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkBorder,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (result.isSavedToHistory) SignalLowFg else RaiBlue
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (result.isSavedToHistory) "Saved" else "Save Analysis")
                                }

                                OutlinedButton(
                                    onClick = {
                                        val shareText = buildShareSummary(result)
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Share RAI Analysis Summary"))
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, RaiBorder)
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp), tint = RaiViolet)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share Summary")
                                }
                            }

                            Button(
                                onClick = onAnalyzeAgain,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Analyze Another Message")
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }
        }
    }
}

@Composable
private fun EvidenceHighlightingCard(
    originalText: String,
    spans: List<EvidenceSpan>
) {
    val highlighted = remember(originalText, spans) {
        buildAnnotatedString {
            var cursor = 0
            val sorted = spans.sortedBy { it.startIndex }
            for (span in sorted) {
                val safeStart = span.startIndex.coerceIn(cursor, originalText.length)
                val safeEnd = span.endIndex.coerceIn(safeStart, originalText.length)
                if (safeStart > cursor) {
                    append(originalText.substring(cursor, safeStart))
                }
                if (safeEnd > safeStart) {
                    withStyle(
                        SpanStyle(
                            background = RaiBlueSoft,
                            color = RaiBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    ) {
                        append(originalText.substring(safeStart, safeEnd))
                    }
                }
                cursor = safeEnd
            }
            if (cursor < originalText.length) {
                append(originalText.substring(cursor))
            }
        }
    }

    RaiCard {
        Text(
            text = "Evidence Highlighting",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (spans.isEmpty()) {
                "Original submitted text (no specific pressure phrases highlighted):"
            } else {
                "Highlighted phrases contributed to the detected signals:"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = RaiTextSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RaiSurfaceSubtle,
            border = BorderStroke(1.dp, RaiBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = highlighted,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(12.dp)
            )
        }

        if (spans.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                spans.forEach { span ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .size(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(RaiBlue)
                        )
                        Text(
                            text = "\"${span.matchedText}\" → ${span.technique.displayName}: ${span.ruleReason}",
                            style = MaterialTheme.typography.labelMedium,
                            color = RaiTextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TechniqueDetailCard(technique: DetectedTechnique) {
    val palette = technique.signalStrength.palette()
    RaiCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = technique.displayName,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.bg,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Text(
                    text = technique.signalStrength.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.fg,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = technique.shortDescription,
            style = MaterialTheme.typography.bodyMedium,
            color = RaiTextSecondary
        )

        if (technique.evidence.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Evidence in content:",
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(4.dp))
            technique.evidence.forEach { quote ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = RaiSurfaceSubtle,
                    border = BorderStroke(1.dp, RaiBorder),
                    modifier = Modifier.padding(vertical = 2.dp)
                ) {
                    Text(
                        text = "\"$quote\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiBlue,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Why it may influence decisions: ${technique.whyItInfluences}",
            style = MaterialTheme.typography.bodyMedium,
            color = RaiTextPrimary
        )
        if (technique.contextNote.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Context: ${technique.contextNote}",
                style = MaterialTheme.typography.labelMedium,
                color = RaiTextSecondary
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Uncertainty note: ${technique.uncertaintyExplanation}",
            style = MaterialTheme.typography.labelMedium,
            color = RaiTextMuted
        )
    }
}

@Composable
private fun ComprehensiveOverviewAndIntentCards(comp: ComprehensiveAnalysisReport) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Content Overview
        RaiCard {
            Text("1. Content Overview", style = MaterialTheme.typography.titleMedium, color = RaiBlue)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Type: ${comp.contentOverview.contentType} • Platform: ${comp.contentOverview.platform}",
                style = MaterialTheme.typography.labelLarge,
                color = RaiTextMuted
            )
            if (comp.contentOverview.mainMessage.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Main Message: ${comp.contentOverview.mainMessage}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = RaiTextPrimary
                )
            }
            if (comp.contentOverview.keyPoints.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text("Key Points:", style = MaterialTheme.typography.labelLarge)
                comp.contentOverview.keyPoints.forEach { pt ->
                    Text("• $pt", style = MaterialTheme.typography.bodyMedium, color = RaiTextSecondary)
                }
            }
        }

        // 2. Intent & Influence Analysis
        RaiCard {
            Text("2. Intent & Influence Analysis", style = MaterialTheme.typography.titleMedium, color = RaiViolet)
            Spacer(modifier = Modifier.height(6.dp))
            if (comp.intentAndInfluence.communicationObjective.isNotBlank()) {
                Text(
                    text = "Apparent Objective: ${comp.intentAndInfluence.communicationObjective}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = RaiTextPrimary
                )
            }
            if (comp.intentAndInfluence.intendedAudience.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Likely Intended Audience: ${comp.intentAndInfluence.intendedAudience}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RaiTextSecondary
                )
            }
            if (comp.intentAndInfluence.emotionalTriggers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Emotional Triggers: ${comp.intentAndInfluence.emotionalTriggers.joinToString(", ")}",
                    style = MaterialTheme.typography.labelLarge,
                    color = RaiBlue
                )
            }
            if (comp.intentAndInfluence.psychologicalPressureIndicators.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text("Psychological Pressure Indicators:", style = MaterialTheme.typography.labelLarge)
                comp.intentAndInfluence.psychologicalPressureIndicators.forEach { cue ->
                    Text("• $cue", style = MaterialTheme.typography.bodyMedium, color = RaiTextSecondary)
                }
            }
        }
    }
}

@Composable
private fun ComprehensiveManipulationCard(comp: ComprehensiveAnalysisReport) {
    RaiCard {
        Text("3. Manipulation Indicators", style = MaterialTheme.typography.titleMedium, color = SignalHighFg)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Observed persuasive or potentially manipulative cues (not proof of intent):",
            style = MaterialTheme.typography.labelMedium,
            color = RaiTextMuted
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            comp.manipulationIndicators.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RaiSurfaceSubtle,
                    border = BorderStroke(1.dp, RaiBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "${item.indicator} (${item.severity})",
                            style = MaterialTheme.typography.labelLarge,
                            color = SignalHighFg
                        )
                        if (item.evidence.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Evidence: \"${item.evidence}\"",
                                style = MaterialTheme.typography.bodyMedium,
                                color = RaiBlue
                            )
                        }
                        if (item.explanation.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.explanation,
                                style = MaterialTheme.typography.bodyMedium,
                                color = RaiTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComprehensiveFactAndModalitiesCards(comp: ComprehensiveAnalysisReport) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 4. Fact & Claim Analysis
        RaiCard {
            Text("4. Fact & Claim Analysis", style = MaterialTheme.typography.titleMedium, color = RaiBlue)
            Spacer(modifier = Modifier.height(6.dp))
            if (comp.factAndClaimAnalysis.canAndCannotVerifyNote.isNotBlank()) {
                Text(
                    text = comp.factAndClaimAnalysis.canAndCannotVerifyNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = RaiTextSecondary
                )
            }
            if (comp.factAndClaimAnalysis.verifiableClaims.isEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "No distinct factual claims isolated.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RaiTextMuted
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                comp.factAndClaimAnalysis.verifiableClaims.forEach { c ->
                    Text(
                        text = "• [${c.category}] \"${c.statement}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextPrimary
                    )
                    if (c.verificationGuidance.isNotBlank()) {
                        Text(
                            text = "  Verify: ${c.verificationGuidance}",
                            style = MaterialTheme.typography.labelMedium,
                            color = RaiTextMuted
                        )
                    }
                }
            }
            if (comp.factAndClaimAnalysis.missingContext.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("Missing Context:", style = MaterialTheme.typography.labelLarge, color = RaiViolet)
                comp.factAndClaimAnalysis.missingContext.forEach { ctx ->
                    Text(
                        text = "• $ctx",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextSecondary
                    )
                }
            }
        }

        // 5. Visual Analysis
        RaiCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Visibility, contentDescription = null, tint = RaiBlue, modifier = Modifier.size(20.dp))
                Text("5. Visual Analysis", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = comp.visualAnalysis.visualContext,
                style = MaterialTheme.typography.bodyMedium,
                color = if (comp.visualAnalysis.isAvailable) RaiTextPrimary else RaiTextMuted
            )
            if (comp.visualAnalysis.importantScenes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text("Important Scenes:", style = MaterialTheme.typography.labelLarge)
                comp.visualAnalysis.importantScenes.forEach { s ->
                    Text("• $s", style = MaterialTheme.typography.bodyMedium, color = RaiTextSecondary)
                }
            }
            if (comp.visualAnalysis.visibleText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Visible Text: ${comp.visualAnalysis.visibleText.joinToString(" | ")}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RaiBlue
                )
            }
        }

        // 6. Audio Analysis
        RaiCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = RaiViolet, modifier = Modifier.size(20.dp))
                Text("6. Audio Analysis", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = comp.audioAnalysis.spokenSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = if (comp.audioAnalysis.isAvailable) RaiTextPrimary else RaiTextMuted
            )
            if (comp.audioAnalysis.vocalOrEmotionalCues.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Delivery & Tone: ${comp.audioAnalysis.vocalOrEmotionalCues}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RaiTextSecondary
                )
            }
            if (comp.audioAnalysis.importantStatements.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text("Key Spoken Statements:", style = MaterialTheme.typography.labelLarge)
                comp.audioAnalysis.importantStatements.forEach { st ->
                    Text("• \"$st\"", style = MaterialTheme.typography.bodyMedium, color = RaiTextSecondary)
                }
            }
        }
    }
}

@Composable
private fun ComprehensiveFinalAssessmentCard(comp: ComprehensiveAnalysisReport) {
    RaiCard(containerColor = RaiBlueSoft, borderColor = RaiBlueBorder) {
        Text("7. Final Assessment", style = MaterialTheme.typography.titleMedium, color = RaiBlue)
        Spacer(modifier = Modifier.height(6.dp))
        if (comp.finalAssessment.overallAssessment.isNotBlank()) {
            Text(
                text = comp.finalAssessment.overallAssessment,
                style = MaterialTheme.typography.bodyLarge,
                color = RaiTextPrimary
            )
        }
        if (comp.finalAssessment.keyWarningSigns.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Key Warning Signs:", style = MaterialTheme.typography.labelLarge, color = SignalHighFg)
            comp.finalAssessment.keyWarningSigns.forEach { w ->
                Text("• $w", style = MaterialTheme.typography.bodyMedium, color = RaiTextPrimary)
            }
        }
        if (comp.finalAssessment.whatToVerify.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("What to Verify:", style = MaterialTheme.typography.labelLarge, color = RaiBlue)
            comp.finalAssessment.whatToVerify.forEach { v ->
                Text("• $v", style = MaterialTheme.typography.bodyMedium, color = RaiTextSecondary)
            }
        }
    }
}

private fun resolveUserImpact(result: AnalysisResult): Pair<UserImpactInfo, Boolean> {
    val aiImpact = result.comprehensiveReport?.userImpact
    val rawImpact = aiImpact ?: result.reportDetails?.userImpact
    val isFallback = aiImpact == null

    val topTriggers = result.detectedTechniques.take(2).joinToString(" + ") { it.displayName }
    val dirHint = result.reportDetails?.directionOfInfluence?.primaryDirection.orEmpty()
    val defaultSafe = result.suggestions.firstOrNull()
        ?: "Pause before reacting, clicking, sharing, or sending money, and verify through an independent source."

    if (rawImpact == null) {
        return UserImpactInfo(
            emotionalEffect = if (result.reportDetails?.emotionalSignals?.isNotEmpty() == true) {
                "May stir ${result.reportDetails.emotionalSignals.joinToString(", ") { it.emotion }}."
            } else {
                "No strong emotional pressure signals recorded; still read with context in mind."
            },
            decisionInfluence = if (dirHint.isNotBlank()) {
                "May nudge decisions toward: $dirHint"
            } else {
                "May influence how you judge or share this content."
            },
            manipulationTrigger = topTriggers.ifBlank { "None clearly identified" },
            safeAction = defaultSafe
        ) to true
    }

    return UserImpactInfo(
        emotionalEffect = rawImpact.emotionalEffect.ifBlank {
            "May create subtle emotional framing depending on your personal context."
        },
        decisionInfluence = rawImpact.decisionInfluence.ifBlank {
            dirHint.ifBlank { "Verify claims before letting this steer a real-world choice." }
        },
        manipulationTrigger = rawImpact.manipulationTrigger.ifBlank {
            topTriggers.ifBlank { "None clearly identified" }
        },
        safeAction = rawImpact.safeAction.ifBlank { defaultSafe }
    ) to isFallback
}

@Composable
private fun UserImpactCard(
    userImpact: UserImpactInfo,
    isFallbackNotice: Boolean
) {
    RaiCard(
        containerColor = RaiVioletSoft,
        borderColor = RaiVioletBorder
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Psychology,
                contentDescription = null,
                tint = RaiViolet,
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(
                    text = "Impact on You & Your Decisions",
                    style = MaterialTheme.typography.titleMedium,
                    color = RaiViolet
                )
                if (isFallbackNotice) {
                    Text(
                        text = "On-device fallback estimate (not a definitive intent judgment)",
                        style = MaterialTheme.typography.labelSmall,
                        color = RaiTextMuted
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            UserImpactRow(
                icon = Icons.Outlined.Mood,
                iconTint = RaiViolet,
                label = "Emotional Effect",
                value = userImpact.emotionalEffect
            )
            UserImpactRow(
                icon = Icons.Outlined.Explore,
                iconTint = RaiBlue,
                label = "Decision Influence",
                value = userImpact.decisionInfluence
            )
            UserImpactRow(
                icon = Icons.Outlined.WarningAmber,
                iconTint = SignalElevatedFg,
                label = "Manipulation Trigger",
                value = userImpact.manipulationTrigger
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SignalLowBg,
            border = BorderStroke(1.dp, SignalLowBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = SignalLowFg,
                    modifier = Modifier.padding(top = 2.dp).size(18.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Safe Action",
                        style = MaterialTheme.typography.labelLarge,
                        color = SignalLowFg,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = userImpact.safeAction,
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun UserImpactRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    value: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = RaiSurface,
        border = BorderStroke(1.dp, RaiBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.padding(top = 2.dp).size(18.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = RaiTextMuted
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = RaiTextPrimary
                )
            }
        }
    }
}
