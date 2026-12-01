package com.rai.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AssistChip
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.rai.app.domain.model.UrlIndicator
import com.rai.app.ui.components.RaiCard
import com.rai.app.ui.components.RaiTopBar
import com.rai.app.ui.components.SectionHeader
import com.rai.app.ui.components.SignalLevelBadge
import com.rai.app.ui.components.palette
import com.rai.app.ui.theme.RaiBlue
import com.rai.app.ui.theme.RaiBlueBorder
import com.rai.app.ui.theme.RaiBlueSoft
import com.rai.app.ui.theme.RaiBorder
import com.rai.app.ui.theme.RaiSurfaceSubtle
import com.rai.app.ui.theme.RaiTextMuted
import com.rai.app.ui.theme.RaiTextPrimary
import com.rai.app.ui.theme.RaiTextSecondary
import com.rai.app.ui.theme.RaiViolet
import com.rai.app.ui.theme.SignalHighFg
import com.rai.app.ui.theme.SignalLowFg
import com.rai.app.ui.viewmodel.ImageAnalysisUiState
import com.rai.app.ui.viewmodel.LinkAnalysisUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkAnalysisScreen(
    uiState: LinkAnalysisUiState,
    onUrlChange: (String) -> Unit,
    onInspect: () -> Unit,
    onSaveToHistory: () -> Unit,
    onOpenFullReport: () -> Unit = {},
    onOpenVideoUpload: () -> Unit = {},
    onOpenContentAnalysis: () -> Unit = {},
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RaiTopBar(title = "Link Inspection", onBack = onBack)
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
                    Text(
                        text = "Inspect a Link & Public Metadata",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "RAI checks URL structure locally for phishing or obfuscation cues and uses the Gemini backend to inspect publicly accessible metadata (e.g., YouTube oEmbed / public OpenGraph). Login-restricted social links are disclosed transparently without bypassing platform rules.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = uiState.urlInput,
                        onValueChange = onUrlChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("Paste any web or social media URL", color = RaiTextMuted) },
                        leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null, tint = RaiBlue) },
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
                        onClick = onInspect,
                        enabled = !uiState.isInspecting,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                    ) {
                        if (uiState.isInspecting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Analyzing Link...")
                        } else {
                            Text("Analyze Link")
                        }
                    }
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

            val result = uiState.result
            if (result != null) {
                item {
                    RaiCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SignalLevelBadge(level = result.overallSignalLevel)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (result.isHttps) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                    contentDescription = null,
                                    tint = if (result.isHttps) RaiBlue else SignalHighFg,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (result.isHttps) "HTTPS (Transit Only)" else result.scheme.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (result.isHttps) RaiBlue else SignalHighFg
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = result.explanation,
                            style = MaterialTheme.typography.bodyLarge,
                            color = RaiTextPrimary
                        )
                        Spacer(modifier = Modifier.height(12.dp))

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
                                ParsedFieldRow("Original URL", result.originalUrl)
                                ParsedFieldRow("Host", result.host)
                                ParsedFieldRow("Base Domain", result.registeredDomainGuess)
                                ParsedFieldRow("Subdomain Levels", result.subdomainCount.toString())
                                if (result.port != null) ParsedFieldRow("Port", result.port.toString())
                                if (result.pathAndQuery.isNotBlank()) ParsedFieldRow("Path / Query", result.pathAndQuery)
                            }
                        }
                    }
                }

                if (result.backendAccessible == false) {
                    item {
                        RaiCard(
                            containerColor = RaiBlueSoft,
                            borderColor = RaiBlueBorder
                        ) {
                            Text(
                                text = "Content Access Restricted (${result.platformName ?: "Platform"})",
                                style = MaterialTheme.typography.titleMedium,
                                color = RaiBlue
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = result.restrictedReason
                                    ?: "Full media behind this link cannot be downloaded without platform authentication.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = RaiTextPrimary
                            )
                            if (result.suggestedAlternatives.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                result.suggestedAlternatives.forEach { alt ->
                                    Text("• $alt", style = MaterialTheme.typography.bodyMedium, color = RaiTextSecondary)
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onOpenVideoUpload,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, RaiBlueBorder)
                                ) {
                                    Text("Upload Video", color = RaiBlue)
                                }
                                OutlinedButton(
                                    onClick = onOpenContentAnalysis,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, RaiBlueBorder)
                                ) {
                                    Text("Paste Captions", color = RaiBlue)
                                }
                            }
                        }
                    }
                }

                val geminiLinkReport = result.comprehensiveReport
                if (result.backendAccessible == true && geminiLinkReport != null) {
                    item {
                        RaiCard {
                            val accessHeading = when (result.accessMode) {
                                "full_video" -> "Full Video Analyzed (${result.platformName ?: geminiLinkReport.contentOverview.platform})"
                                "transcript_based" -> "Transcript-Based Analysis (${result.platformName ?: geminiLinkReport.contentOverview.platform} Captions)"
                                else -> "Public Metadata Only (${result.platformName ?: geminiLinkReport.contentOverview.platform})"
                            }
                            Text(
                                text = accessHeading,
                                style = MaterialTheme.typography.titleMedium,
                                color = RaiBlue
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = geminiLinkReport.contentOverview.contentSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = RaiTextPrimary
                            )
                            if (geminiLinkReport.intentAndInfluence.primaryInfluenceDirection.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Likely Direction: ${geminiLinkReport.intentAndInfluence.primaryInfluenceDirection}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = RaiViolet
                                )
                            }
                            if (geminiLinkReport.finalAssessment.overallAssessment.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = geminiLinkReport.finalAssessment.overallAssessment,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RaiTextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onOpenFullReport,
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                            ) {
                                Text("Open Full Analysis Report")
                            }
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = "Identified Indicators (${result.indicators.size})",
                        subtitle = "URL structure & indicator checks"
                    )
                }

                items(result.indicators) { indicator ->
                    UrlIndicatorCard(indicator = indicator)
                }

                item {
                    RaiCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Shield, contentDescription = null, tint = SignalLowFg, modifier = Modifier.size(18.dp))
                            Text("Recommendations", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            result.recommendations.forEach { rec ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SignalLowFg, modifier = Modifier.padding(top = 2.dp).size(15.dp))
                                    Text(rec, style = MaterialTheme.typography.bodyMedium, color = RaiTextPrimary)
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
                            Text("Inspection Limitations", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        result.limitations.forEach { note ->
                            Text("• $note", style = MaterialTheme.typography.bodyMedium, color = RaiTextSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                }

                item {
                    OutlinedButton(
                        onClick = onSaveToHistory,
                        enabled = !result.isSavedToHistory,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RaiBorder)
                    ) {
                        Icon(
                            imageVector = if (result.isSavedToHistory) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkBorder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (result.isSavedToHistory) "Saved to History" else "Save Link Inspection")
                    }
                }
            }
        }
    }
}

@Composable
private fun ParsedFieldRow(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = RaiTextMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            color = RaiTextPrimary
        )
    }
}

@Composable
private fun UrlIndicatorCard(indicator: UrlIndicator) {
    val palette = indicator.severity.palette()
    RaiCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = indicator.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.bg,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Text(
                    text = indicator.severity.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.fg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = indicator.description, style = MaterialTheme.typography.bodyMedium, color = RaiTextSecondary)
    }
}

@Composable
fun ImageAnalysisScreen(
    uiState: ImageAnalysisUiState,
    onImageSelected: (Uri?) -> Unit,
    onRemoveImage: () -> Unit,
    onExtractAndAnalyze: () -> Unit,
    onExtractedTextChange: (String) -> Unit,
    onReAnalyzeEditedText: () -> Unit,
    onOpenFullResult: () -> Unit,
    onBack: () -> Unit
) {
    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImageSelected(uri)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RaiTopBar(title = "Screenshot / Image OCR", onBack = onBack)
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
                    Text(
                        text = "On-Device Screenshot Analysis",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Select a screenshot or promotional image. Text is extracted locally via ML Kit OCR—images are never uploaded externally.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    if (uiState.selectedImageUri == null) {
                        Button(
                            onClick = {
                                pickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                        ) {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Select Image from Gallery")
                        }
                    } else {
                        AsyncImage(
                            model = uiState.selectedImageUri,
                            contentDescription = "Selected screenshot preview",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onRemoveImage,
                                modifier = Modifier.weight(1f).height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, RaiBorder)
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Remove")
                            }
                            Button(
                                onClick = onExtractAndAnalyze,
                                enabled = !uiState.isProcessing,
                                modifier = Modifier.weight(1.4f).height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                            ) {
                                if (uiState.isProcessing) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                                } else {
                                    Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Extract & Analyze")
                                }
                            }
                        }
                    }

                    if (!uiState.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            if (uiState.extractedText.isNotBlank()) {
                item {
                    RaiCard {
                        Text(
                            text = "Extracted Text (Reviewable)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = uiState.extractedText,
                            onValueChange = onExtractedTextChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = RaiBlue,
                                unfocusedBorderColor = RaiBorder,
                                focusedContainerColor = RaiSurfaceSubtle,
                                unfocusedContainerColor = RaiSurfaceSubtle
                            )
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onReAnalyzeEditedText,
                            enabled = !uiState.isProcessing,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RaiBorder)
                        ) {
                            Text("Re-Analyze Edited OCR Text")
                        }
                    }
                }
            }

            val result = uiState.analysisResult
            if (result != null) {
                item {
                    RaiCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("OCR Influence Summary", style = MaterialTheme.typography.titleMedium)
                            SignalLevelBadge(level = result.overallSignalLevel)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = result.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = RaiTextSecondary
                        )
                        if (result.detectedTechniques.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Detected Signals: " + result.detectedTechniques.joinToString { it.displayName },
                                style = MaterialTheme.typography.labelLarge,
                                color = RaiViolet
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Top Suggestion: ${result.suggestions.firstOrNull().orEmpty()}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RaiTextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                        result.reportDetails?.userImpact?.let { impact ->
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = RaiSurfaceSubtle,
                                border = BorderStroke(1.dp, RaiBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Impact on You & Your Decisions",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = RaiViolet
                                    )
                                    Text(
                                        text = impact.decisionInfluence,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = RaiTextPrimary
                                    )
                                    Text(
                                        text = "Safe Action: ${impact.safeAction}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SignalLowFg
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onOpenFullResult,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open Full Detailed Breakdown")
                        }
                    }
                }
            }
        }
    }
}
