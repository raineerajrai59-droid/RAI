package com.rai.app.ui.navigation

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.rai.app.di.RaiAppContainer
import com.rai.app.domain.model.AnalysisType
import com.rai.app.ui.screens.AboutScreen
import com.rai.app.ui.screens.AnalysisResultScreen
import com.rai.app.ui.screens.ContentAnalysisScreen
import com.rai.app.ui.screens.HistoryScreen
import com.rai.app.ui.screens.HomeScreen
import com.rai.app.ui.screens.ImageAnalysisScreen
import com.rai.app.ui.screens.InsightsScreen
import com.rai.app.ui.screens.LinkAnalysisScreen
import com.rai.app.ui.screens.NotificationAwarenessScreen
import com.rai.app.ui.screens.OnboardingScreen
import com.rai.app.ui.screens.PrivacyDashboardScreen
import com.rai.app.ui.screens.PrivacyPolicyScreen
import com.rai.app.ui.screens.SettingsScreen
import com.rai.app.ui.screens.SharePreviewScreen
import com.rai.app.ui.screens.SplashScreen
import com.rai.app.ui.screens.VideoUploadScreen
import com.rai.app.ui.theme.RaiBlue
import com.rai.app.ui.theme.RaiBlueSoft
import com.rai.app.ui.theme.RaiSurface
import com.rai.app.ui.theme.RaiTextMuted
import com.rai.app.ui.viewmodel.AnalysisResultViewModel
import com.rai.app.ui.viewmodel.ContentAnalysisViewModel
import com.rai.app.ui.viewmodel.HistoryViewModel
import com.rai.app.ui.viewmodel.HomeViewModel
import com.rai.app.ui.viewmodel.ImageAnalysisViewModel
import com.rai.app.ui.viewmodel.InsightsViewModel
import com.rai.app.ui.viewmodel.LinkAnalysisViewModel
import com.rai.app.ui.viewmodel.MainViewModel
import com.rai.app.ui.viewmodel.PrivacyViewModel
import com.rai.app.ui.viewmodel.RaiViewModelFactory
import com.rai.app.ui.viewmodel.SettingsViewModel
import com.rai.app.ui.viewmodel.SharePreviewViewModel
import com.rai.app.ui.viewmodel.VideoUploadViewModel

object RaiRoutes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val INSIGHTS = "insights"
    const val HISTORY = "history"
    const val PRIVACY = "privacy"
    const val CONTENT_ANALYSIS = "content_analysis"
    const val ANALYSIS_RESULT = "analysis_result"
    const val LINK_ANALYSIS = "link_analysis"
    const val IMAGE_ANALYSIS = "image_analysis"
    const val VIDEO_UPLOAD = "video_upload"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val NOTIFICATION_AWARENESS = "notification_awareness"
    const val PRIVACY_POLICY = "privacy_policy"
    const val SHARE_PREVIEW = "share_preview"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomNavTabs = listOf(
    BottomNavTab(RaiRoutes.HOME, "Home", Icons.Outlined.Home),
    BottomNavTab(RaiRoutes.INSIGHTS, "Insights", Icons.Outlined.Analytics),
    BottomNavTab(RaiRoutes.HISTORY, "History", Icons.Outlined.History),
    BottomNavTab(RaiRoutes.PRIVACY, "Privacy", Icons.Outlined.Shield)
)

@Composable
fun RaiAppRoot(
    container: RaiAppContainer,
    mainViewModel: MainViewModel
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
    val pendingShare by mainViewModel.pendingShare.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in setOf(
        RaiRoutes.HOME,
        RaiRoutes.INSIGHTS,
        RaiRoutes.HISTORY,
        RaiRoutes.PRIVACY
    )

    // Navigate to Share Review whenever a new share payload arrives (cold start or warm start)
    val pendingShareId = pendingShare?.shareId
    LaunchedEffect(pendingShareId, preferences) {
        if (pendingShare != null && preferences != null) {
            navController.navigate(RaiRoutes.SHARE_PREVIEW) {
                if (currentRoute == RaiRoutes.SPLASH) {
                    popUpTo(RaiRoutes.SPLASH) { inclusive = true }
                }
                launchSingleTop = true
            }
        }
    }

    var pendingExportJson by remember { mutableStateOf<String?>(null) }
    val createJsonDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val jsonPayload = pendingExportJson
        pendingExportJson = null
        if (uri != null && jsonPayload != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(jsonPayload.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, "Saved analyses exported.", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = RaiSurface) {
                    bottomNavTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = RaiBlue,
                                selectedTextColor = RaiBlue,
                                indicatorColor = RaiBlueSoft,
                                unselectedIconColor = RaiTextMuted,
                                unselectedTextColor = RaiTextMuted
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = RaiRoutes.SPLASH,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(RaiRoutes.SPLASH) {
                SplashScreen(
                    onboardingCompleted = preferences?.onboardingCompleted,
                    hasPendingShare = pendingShare != null,
                    onNavigateToOnboarding = {
                        navController.navigate(RaiRoutes.ONBOARDING) {
                            popUpTo(RaiRoutes.SPLASH) { inclusive = true }
                        }
                    },
                    onNavigateToHome = {
                        navController.navigate(RaiRoutes.HOME) {
                            popUpTo(RaiRoutes.SPLASH) { inclusive = true }
                        }
                    }
                )
            }

            composable(RaiRoutes.ONBOARDING) {
                OnboardingScreen(
                    onFinish = {
                        mainViewModel.completeOnboarding()
                        navController.navigate(RaiRoutes.HOME) {
                            popUpTo(RaiRoutes.ONBOARDING) { inclusive = true }
                        }
                    },
                    onViewPrivacyInfo = {
                        navController.navigate(RaiRoutes.PRIVACY_POLICY)
                    }
                )
            }

            composable(RaiRoutes.HOME) {
                val vm: HomeViewModel = viewModel(factory = RaiViewModelFactory { HomeViewModel(container) })
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                HomeScreen(
                    uiState = uiState,
                    onInputChange = vm::updateInput,
                    onQuickAnalyze = {
                        vm.analyzeQuickText {
                            navController.navigate(RaiRoutes.ANALYSIS_RESULT)
                        }
                    },
                    onOpenContentAnalysis = { navController.navigate(RaiRoutes.CONTENT_ANALYSIS) },
                    onOpenLinkAnalysis = { navController.navigate(RaiRoutes.LINK_ANALYSIS) },
                    onOpenImageAnalysis = { navController.navigate(RaiRoutes.IMAGE_ANALYSIS) },
                    onOpenVideoUpload = { navController.navigate(RaiRoutes.VIDEO_UPLOAD) },
                    onOpenHistory = { navController.navigate(RaiRoutes.HISTORY) },
                    onOpenInsights = { navController.navigate(RaiRoutes.INSIGHTS) },
                    onOpenPrivacy = { navController.navigate(RaiRoutes.PRIVACY) },
                    onOpenSettings = { navController.navigate(RaiRoutes.SETTINGS) },
                    onOpenAbout = { navController.navigate(RaiRoutes.ABOUT) },
                    onOpenSavedRecord = { id, type ->
                        if (type == AnalysisType.LINK) {
                            navController.navigate("${RaiRoutes.LINK_ANALYSIS}?recordId=$id")
                        } else {
                            navController.navigate("${RaiRoutes.ANALYSIS_RESULT}?recordId=$id")
                        }
                    }
                )
            }

            composable(RaiRoutes.CONTENT_ANALYSIS) {
                val vm: ContentAnalysisViewModel = viewModel(
                    factory = RaiViewModelFactory { ContentAnalysisViewModel(container) }
                )
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                ContentAnalysisScreen(
                    uiState = uiState,
                    onTextChange = vm::updateText,
                    onToggleExternalAi = vm::setUseExternalAi,
                    onClear = vm::clearInput,
                    onAnalyze = {
                        vm.analyze {
                            navController.navigate(RaiRoutes.ANALYSIS_RESULT)
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "${RaiRoutes.ANALYSIS_RESULT}?recordId={recordId}",
                arguments = listOf(
                    navArgument("recordId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { entry ->
                val recordId = entry.arguments?.getString("recordId")
                val vm: AnalysisResultViewModel = viewModel(
                    factory = RaiViewModelFactory { AnalysisResultViewModel(container) }
                )
                LaunchedEffect(recordId) {
                    vm.loadResult(recordId)
                }
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                AnalysisResultScreen(
                    uiState = uiState,
                    buildShareSummary = vm::buildShareSummaryText,
                    onSaveToHistory = vm::saveCurrentToHistory,
                    onAnalyzeAgain = {
                        navController.navigate(RaiRoutes.CONTENT_ANALYSIS) {
                            launchSingleTop = true
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "${RaiRoutes.LINK_ANALYSIS}?recordId={recordId}",
                arguments = listOf(
                    navArgument("recordId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { entry ->
                val recordId = entry.arguments?.getString("recordId")
                val vm: LinkAnalysisViewModel = viewModel(
                    factory = RaiViewModelFactory { LinkAnalysisViewModel(container) }
                )
                LaunchedEffect(recordId) {
                    vm.loadFromRecordId(recordId)
                }
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                LinkAnalysisScreen(
                    uiState = uiState,
                    onUrlChange = vm::updateUrl,
                    onInspect = vm::inspectUrl,
                    onSaveToHistory = vm::saveToHistory,
                    onOpenFullReport = {
                        vm.openComprehensiveReport {
                            navController.navigate(RaiRoutes.ANALYSIS_RESULT)
                        }
                    },
                    onOpenVideoUpload = { navController.navigate(RaiRoutes.VIDEO_UPLOAD) },
                    onOpenContentAnalysis = { navController.navigate(RaiRoutes.CONTENT_ANALYSIS) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(RaiRoutes.VIDEO_UPLOAD) {
                val vm: VideoUploadViewModel = viewModel(
                    factory = RaiViewModelFactory { VideoUploadViewModel(container, context.applicationContext) }
                )
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                VideoUploadScreen(
                    uiState = uiState,
                    onVideoSelected = vm::onVideoSelected,
                    onRemoveVideo = vm::removeVideo,
                    onUserNotesChange = vm::updateUserNotes,
                    onAnalyzeVideo = {
                        vm.analyzeVideo {
                            navController.navigate(RaiRoutes.ANALYSIS_RESULT)
                        }
                    },
                    onCancelUpload = vm::cancelUpload,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(RaiRoutes.IMAGE_ANALYSIS) {
                val vm: ImageAnalysisViewModel = viewModel(
                    factory = RaiViewModelFactory { ImageAnalysisViewModel(container) }
                )
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                ImageAnalysisScreen(
                    uiState = uiState,
                    onImageSelected = vm::selectImage,
                    onRemoveImage = vm::removeImage,
                    onExtractAndAnalyze = vm::extractAndAnalyze,
                    onExtractedTextChange = vm::updateExtractedText,
                    onReAnalyzeEditedText = vm::reAnalyzeEditedText,
                    onOpenFullResult = { navController.navigate(RaiRoutes.ANALYSIS_RESULT) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(RaiRoutes.HISTORY) {
                val vm: HistoryViewModel = viewModel(
                    factory = RaiViewModelFactory { HistoryViewModel(container) }
                )
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                HistoryScreen(
                    uiState = uiState,
                    onSearchChange = vm::updateSearch,
                    onSelectSignalFilter = vm::selectSignalFilter,
                    onSelectTypeFilter = vm::selectTypeFilter,
                    onOpenRecord = { id, type ->
                        if (type == AnalysisType.LINK) {
                            navController.navigate("${RaiRoutes.LINK_ANALYSIS}?recordId=$id")
                        } else {
                            navController.navigate("${RaiRoutes.ANALYSIS_RESULT}?recordId=$id")
                        }
                    },
                    onDeleteRecord = vm::deleteRecord,
                    onDeleteAll = vm::deleteAll,
                    onNavigateToAnalyze = { navController.navigate(RaiRoutes.CONTENT_ANALYSIS) }
                )
            }

            composable(RaiRoutes.INSIGHTS) {
                val vm: InsightsViewModel = viewModel(
                    factory = RaiViewModelFactory { InsightsViewModel(container) }
                )
                val summary by vm.insightSummary.collectAsStateWithLifecycle()
                InsightsScreen(
                    insights = summary,
                    onNavigateToAnalyze = { navController.navigate(RaiRoutes.CONTENT_ANALYSIS) }
                )
            }

            composable(RaiRoutes.PRIVACY) {
                val vm: PrivacyViewModel = viewModel(
                    factory = RaiViewModelFactory { PrivacyViewModel(container, context.applicationContext) }
                )
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                PrivacyDashboardScreen(
                    uiState = uiState,
                    onRefreshPermissions = vm::refreshSystemPermissionStatus,
                    onToggleHistory = vm::toggleHistoryStorage,
                    onClearHistory = vm::clearHistory,
                    onExportAnalyses = {
                        vm.exportSavedAnalyses { jsonString ->
                            pendingExportJson = jsonString
                            createJsonDocLauncher.launch("rai_saved_analyses.json")
                        }
                    },
                    onDeleteAllData = vm::deleteAllLocalData,
                    onOpenPrivacyPolicy = { navController.navigate(RaiRoutes.PRIVACY_POLICY) },
                    onOpenSettings = { navController.navigate(RaiRoutes.SETTINGS) },
                    onOpenNotificationAwareness = { navController.navigate(RaiRoutes.NOTIFICATION_AWARENESS) }
                )
            }

            composable(RaiRoutes.SETTINGS) {
                val vm: SettingsViewModel = viewModel(
                    factory = RaiViewModelFactory { SettingsViewModel(container, context.applicationContext) }
                )
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                SettingsScreen(
                    uiState = uiState,
                    onSelectTheme = vm::setTheme,
                    onToggleHistory = vm::setHistoryEnabled,
                    onBackendUrlChange = vm::updateBackendUrlInput,
                    onToggleGeminiBackend = vm::updateUseGeminiBackend,
                    onSaveAndTestBackend = vm::saveAndTestBackendConfig,
                    onToggleNotificationAnalysis = vm::setNotificationAwarenessEnabled,
                    onRefreshNotificationPermission = vm::refreshNotificationPermission,
                    onOpenPrivacy = { navController.navigate(RaiRoutes.PRIVACY) },
                    onOpenNotificationAwareness = { navController.navigate(RaiRoutes.NOTIFICATION_AWARENESS) },
                    onOpenAbout = { navController.navigate(RaiRoutes.ABOUT) },
                    onOpenPrivacyPolicy = { navController.navigate(RaiRoutes.PRIVACY_POLICY) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(RaiRoutes.NOTIFICATION_AWARENESS) {
                val vm: SettingsViewModel = viewModel(
                    factory = RaiViewModelFactory { SettingsViewModel(container, context.applicationContext) }
                )
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                NotificationAwarenessScreen(
                    uiState = uiState,
                    onRefreshPermission = vm::refreshNotificationPermission,
                    onToggleEnabled = vm::setNotificationAwarenessEnabled,
                    onExcludedInputChange = vm::updateExcludedPackageInput,
                    onAddExcludedPackage = vm::addExcludedPackage,
                    onRemoveExcludedPackage = vm::removeExcludedPackage,
                    onClearEphemeralAlerts = vm::clearEphemeralNotificationAlerts,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(RaiRoutes.ABOUT) {
                AboutScreen(onBack = { navController.popBackStack() })
            }

            composable(RaiRoutes.PRIVACY_POLICY) {
                PrivacyPolicyScreen(onBack = { navController.popBackStack() })
            }

            composable(RaiRoutes.SHARE_PREVIEW) {
                val vm: SharePreviewViewModel = viewModel(
                    factory = RaiViewModelFactory { SharePreviewViewModel(container) }
                )
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                val returnToHomeOrPrevious: (Boolean) -> Unit = { forceHome ->
                    vm.dismissShare()
                    if (!forceHome && navController.previousBackStackEntry != null) {
                        navController.popBackStack()
                    } else {
                        val dest = if (preferences?.onboardingCompleted == false) {
                            RaiRoutes.ONBOARDING
                        } else {
                            RaiRoutes.HOME
                        }
                        navController.navigate(dest) {
                            popUpTo(RaiRoutes.SHARE_PREVIEW) { inclusive = true }
                        }
                    }
                }

                SharePreviewScreen(
                    uiState = uiState,
                    onToggleEditText = vm::toggleEditText,
                    onTextChange = vm::updateSharedText,
                    onManualTranscriptChange = vm::updateManualTranscript,
                    onToggleExternalConsent = vm::setAllowExternalForShare,
                    onRemoveText = vm::removeSharedText,
                    onRemoveUrl = vm::removeUrl,
                    onInspectUrl = { url ->
                        vm.inspectSpecificUrl(url) {
                            navController.navigate(RaiRoutes.LINK_ANALYSIS)
                        }
                    },
                    onRemoveMedia = vm::removeMedia,
                    onClearAll = vm::clearAll,
                    onAnalyzeContent = {
                        vm.analyzeContent(
                            onOpenTextResult = { navController.navigate(RaiRoutes.ANALYSIS_RESULT) },
                            onOpenLinkResult = { navController.navigate(RaiRoutes.LINK_ANALYSIS) }
                        )
                    },
                    onCancelProcessing = vm::cancelProcessing,
                    onCancel = { returnToHomeOrPrevious(false) },
                    onReturnHome = { returnToHomeOrPrevious(true) }
                )
            }
        }
    }
}
