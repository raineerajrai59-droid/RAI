package com.rai.app.ui.screens

import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Videocam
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.rai.app.ui.components.RaiCard
import com.rai.app.ui.components.RaiTopBar
import com.rai.app.ui.theme.RaiBlue
import com.rai.app.ui.theme.RaiBlueBorder
import com.rai.app.ui.theme.RaiBlueSoft
import com.rai.app.ui.theme.RaiBorder
import com.rai.app.ui.theme.RaiSurfaceSubtle
import com.rai.app.ui.theme.RaiTextMuted
import com.rai.app.ui.theme.RaiTextPrimary
import com.rai.app.ui.theme.RaiTextSecondary
import com.rai.app.ui.theme.RaiViolet
import com.rai.app.ui.theme.SignalHighBg
import com.rai.app.ui.theme.SignalHighBorder
import com.rai.app.ui.theme.SignalHighFg
import com.rai.app.ui.theme.SignalLowFg
import com.rai.app.ui.viewmodel.VideoAnalysisStage
import com.rai.app.ui.viewmodel.VideoUploadUiState

@Composable
fun VideoUploadScreen(
    uiState: VideoUploadUiState,
    onVideoSelected: (android.net.Uri?) -> Unit,
    onRemoveVideo: () -> Unit,
    onUserNotesChange: (String) -> Unit,
    onAnalyzeVideo: () -> Unit,
    onCancelUpload: () -> Unit,
    onBack: () -> Unit
) {
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onVideoSelected(uri)
        }
    }

    fun launchVideoPicker() {
        videoPickerLauncher.launch(arrayOf("video/mp4", "video/quicktime", "video/webm", "video/*"))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RaiTopBar(title = "Upload Video for Analysis", onBack = onBack)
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
                            imageVector = Icons.Outlined.Videocam,
                            contentDescription = null,
                            tint = RaiBlue,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = "Multimodal Video Analysis",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Supported: MP4, MOV, WEBM (up to 100 MB)",
                                style = MaterialTheme.typography.labelMedium,
                                color = RaiTextMuted
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Upload a video from your device to examine spoken claims, visual scenes, on-screen text, persuasion strategies, and potential manipulation cues via RAI's secure Google Gemini backend. Temporary copies are deleted automatically after analysis.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RaiTextSecondary
                    )

                    if (!uiState.validationError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SignalHighBg,
                            border = BorderStroke(1.dp, SignalHighBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = SignalHighFg, modifier = Modifier.size(18.dp))
                                Text(
                                    text = uiState.validationError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SignalHighFg
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (uiState.selectedVideoUri == null) {
                        OutlinedButton(
                            onClick = ::launchVideoPicker,
                            enabled = !uiState.isProcessing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RaiBlue)
                        ) {
                            Icon(Icons.Outlined.CloudUpload, contentDescription = null, tint = RaiBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Choose Video (MP4 / MOV / WEBM)", color = RaiBlue)
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RaiSurfaceSubtle,
                            border = BorderStroke(1.dp, RaiBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = uiState.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RaiTextPrimary
                                )
                                val metaLine = buildString {
                                    if (uiState.formattedSize.isNotBlank()) append("Size: ${uiState.formattedSize}")
                                    if (uiState.formattedDuration.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append("Duration: ${uiState.formattedDuration}")
                                    }
                                    if (uiState.mimeType.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(uiState.mimeType)
                                    }
                                }
                                if (metaLine.isNotBlank()) {
                                    Text(
                                        text = metaLine,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RaiTextSecondary
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                ) {
                                    AndroidView(
                                        factory = { ctx ->
                                            VideoView(ctx).apply {
                                                val controller = MediaController(ctx)
                                                controller.setAnchorView(this)
                                                setMediaController(controller)
                                                setVideoURI(uiState.selectedVideoUri)
                                                setOnPreparedListener { mp ->
                                                    mp.isLooping = false
                                                    seekTo(1)
                                                }
                                            }
                                        },
                                        update = { view ->
                                            view.setVideoURI(uiState.selectedVideoUri)
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = ::launchVideoPicker,
                                        enabled = !uiState.isProcessing,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, RaiBorder)
                                    ) {
                                        Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Replace")
                                    }
                                    OutlinedButton(
                                        onClick = onRemoveVideo,
                                        enabled = !uiState.isProcessing,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, RaiBorder)
                                    ) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = SignalHighFg, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Remove", color = SignalHighFg)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.selectedVideoUri != null) {
                item {
                    RaiCard {
                        Text(
                            text = "Optional Context or Question",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = uiState.userNotes,
                            onValueChange = onUserNotesChange,
                            enabled = !uiState.isProcessing,
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                            maxLines = 4,
                            placeholder = {
                                Text("Add context (e.g., where this video was shared or what claim to focus on)...")
                            },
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

            if (uiState.isProcessing) {
                item {
                    RaiCard(
                        containerColor = RaiBlueSoft,
                        borderColor = RaiBlueBorder
                    ) {
                        val stages = listOf(
                            VideoAnalysisStage.UPLOADING,
                            VideoAnalysisStage.PROCESSING_VIDEO,
                            VideoAnalysisStage.GEMINI_ANALYSIS,
                            VideoAnalysisStage.GENERATING_REPORT,
                            VideoAnalysisStage.COMPLETED
                        )
                        val activeIdx = stages.indexOf(uiState.stage).coerceAtLeast(0)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = RaiBlue
                                )
                                Text(
                                    text = uiState.stageDetail.ifBlank { uiState.stage.label },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RaiBlue
                                )
                            }
                            if (uiState.progressPercent > 0) {
                                Text(
                                    text = "${uiState.progressPercent}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = RaiBlue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            stages.forEachIndexed { idx, step ->
                                val isDone = idx < activeIdx || uiState.stage == VideoAnalysisStage.COMPLETED
                                val isCurrent = idx == activeIdx && uiState.stage != VideoAnalysisStage.COMPLETED
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDone) Icons.Outlined.CheckCircle else Icons.Outlined.Videocam,
                                        contentDescription = null,
                                        tint = when {
                                            isDone -> SignalLowFg
                                            isCurrent -> RaiBlue
                                            else -> RaiTextMuted
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = when (step) {
                                            VideoAnalysisStage.UPLOADING -> "1. Uploading"
                                            VideoAnalysisStage.PROCESSING_VIDEO -> "2. Processing Video"
                                            VideoAnalysisStage.GEMINI_ANALYSIS -> "3. Gemini Analysis"
                                            VideoAnalysisStage.GENERATING_REPORT -> "4. Generating Report"
                                            VideoAnalysisStage.COMPLETED -> "5. Completed"
                                            VideoAnalysisStage.IDLE -> ""
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isCurrent || isDone) RaiTextPrimary else RaiTextMuted
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onCancelUpload,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RaiBlueBorder)
                        ) {
                            Icon(Icons.Outlined.Cancel, contentDescription = null, tint = SignalHighFg, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cancel Analysis", color = SignalHighFg)
                        }
                    }
                }
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SignalHighBg,
                        border = BorderStroke(1.dp, SignalHighBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = SignalHighFg, modifier = Modifier.size(18.dp))
                                Text(
                                    text = uiState.errorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SignalHighFg
                                )
                            }
                            if (uiState.selectedVideoUri != null && !uiState.isProcessing) {
                                OutlinedButton(
                                    onClick = onAnalyzeVideo,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, SignalHighBorder)
                                ) {
                                    Text(
                                        text = if (uiState.canResumeWithoutReupload) {
                                            "Resume Status Check (No Re-Upload)"
                                        } else {
                                            "Retry Video Analysis"
                                        },
                                        color = SignalHighFg
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = onAnalyzeVideo,
                    enabled = uiState.selectedVideoUri != null && !uiState.isProcessing && uiState.validationError == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                ) {
                    if (uiState.isProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("${uiState.stage.label}...")
                    } else {
                        Icon(Icons.Outlined.Psychology, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (uiState.canResumeWithoutReupload) "Resume Checking Analysis" else "Analyze Video")
                    }
                }
            }
        }
    }
}
