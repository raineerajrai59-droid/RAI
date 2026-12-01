package com.rai.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PsychologyAlt
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rai.app.ui.components.RaiCard
import com.rai.app.ui.components.RaiLogo
import com.rai.app.ui.theme.RaiBlue
import com.rai.app.ui.theme.RaiBlueSoft
import com.rai.app.ui.theme.RaiBorder
import com.rai.app.ui.theme.RaiTextMuted
import com.rai.app.ui.theme.RaiTextPrimary
import com.rai.app.ui.theme.RaiTextSecondary
import com.rai.app.ui.theme.RaiViolet
import com.rai.app.ui.theme.RaiVioletSoft
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
    onboardingCompleted: Boolean?,
    hasPendingShare: Boolean,
    onNavigateToOnboarding: () -> Unit,
    onNavigateToHome: () -> Unit
) {
    val scale = remember { Animatable(0.84f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
            )
        }
        launch {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 650)
            )
        }
    }

    LaunchedEffect(onboardingCompleted, hasPendingShare) {
        if (onboardingCompleted != null && !hasPendingShare) {
            delay(1100)
            if (onboardingCompleted) {
                onNavigateToHome()
            } else {
                onNavigateToOnboarding()
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp)
                .alpha(alpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            RaiLogo(
                size = 96.dp,
                modifier = Modifier.scale(scale.value)
            )
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = "RAI",
                style = MaterialTheme.typography.headlineLarge,
                color = RaiTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Recognizing Artificial Influence",
                style = MaterialTheme.typography.titleMedium,
                color = RaiBlue,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Your Mind. Your Decisions. Your Control.",
                style = MaterialTheme.typography.bodyLarge,
                color = RaiTextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

private data class OnboardingPageData(
    val title: String,
    val body: String,
    val detailPoints: List<String>,
    val icon: ImageVector,
    val accent: Color,
    val softBg: Color
)

@Composable
fun OnboardingScreen(
    onFinish: () -> Unit,
    onViewPrivacyInfo: () -> Unit
) {
    val pages = remember {
        listOf(
            OnboardingPageData(
                title = "Not everything online is designed to inform.",
                body = "Digital messages, ads, and posts can use psychological levers that nudge you to react quickly rather than deliberately.",
                detailPoints = listOf(
                    "Artificial urgency and countdown deadlines",
                    "Fear of losing an account, money, or status",
                    "Scarcity, FOMO, and social peer pressure"
                ),
                icon = Icons.Outlined.Visibility,
                accent = RaiBlue,
                softBg = RaiBlueSoft
            ),
            OnboardingPageData(
                title = "Understand the influence behind the message.",
                body = "RAI highlights potential influence signals, explains why phrases may sway decisions, and gives you space to verify—without judging you or claiming certainty.",
                detailPoints = listOf(
                    "Clear evidence phrases highlighted in context",
                    "Calm reflection questions before you respond",
                    "Offline link inspection & on-device screenshot OCR"
                ),
                icon = Icons.Outlined.PsychologyAlt,
                accent = RaiViolet,
                softBg = RaiVioletSoft
            ),
            OnboardingPageData(
                title = "Your data. Your control.",
                body = "RAI runs on-device heuristic analysis by default. Optional external AI, history storage, and notification awareness are strictly under your control.",
                detailPoints = listOf(
                    "No sensitive permissions requested during setup",
                    "Disable or delete local history anytime",
                    "External AI requires explicit opt-in & your own key"
                ),
                icon = Icons.Outlined.Lock,
                accent = RaiBlue,
                softBg = RaiBlueSoft
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RaiLogo(size = 32.dp)
                    Text(
                        text = "RAI",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                TextButton(onClick = onFinish) {
                    Text("Skip", color = RaiTextMuted)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f)
            ) { index ->
                val page = pages[index]
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(page.softBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = page.icon,
                            contentDescription = null,
                            tint = page.accent,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = RaiTextPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = page.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = RaiTextSecondary
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    RaiCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            page.detailPoints.forEach { point ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 7.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(page.accent)
                                    )
                                    Text(
                                        text = point,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = RaiTextPrimary
                                    )
                                }
                            }
                        }
                    }

                    if (index == pages.lastIndex) {
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(onClick = onViewPrivacyInfo) {
                            Text("View Privacy Information", color = RaiBlue)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                repeat(pages.size) { idx ->
                    val selected = idx == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .height(8.dp)
                            .width(if (selected) 24.dp else 8.dp)
                            .clip(CircleShape)
                            .background(if (selected) RaiBlue else RaiBorder)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (pagerState.currentPage > 0) {
                    OutlinedButton(
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, RaiBorder)
                    ) {
                        Text("Back")
                    }
                }
                Button(
                    onClick = {
                        if (pagerState.currentPage < pages.lastIndex) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        } else {
                            onFinish()
                        }
                    },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RaiBlue)
                ) {
                    Text(
                        if (pagerState.currentPage < pages.lastIndex) "Continue" else "Finish & Start"
                    )
                }
            }
        }
    }
}
