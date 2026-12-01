package com.rai.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rai.app.domain.model.AnalysisProviderMode
import com.rai.app.domain.model.IndicatorSeverity
import com.rai.app.domain.model.SignalLevel
import com.rai.app.domain.model.SignalStrength
import com.rai.app.ui.theme.RaiBlue
import com.rai.app.ui.theme.RaiBlueBorder
import com.rai.app.ui.theme.RaiBlueSoft
import com.rai.app.ui.theme.RaiViolet
import com.rai.app.ui.theme.RaiVioletBorder
import com.rai.app.ui.theme.RaiVioletSoft
import com.rai.app.ui.theme.SignalElevatedBg
import com.rai.app.ui.theme.SignalElevatedBorder
import com.rai.app.ui.theme.SignalElevatedFg
import com.rai.app.ui.theme.SignalHighBg
import com.rai.app.ui.theme.SignalHighBorder
import com.rai.app.ui.theme.SignalHighFg
import com.rai.app.ui.theme.SignalLowBg
import com.rai.app.ui.theme.SignalLowBorder
import com.rai.app.ui.theme.SignalLowFg
import com.rai.app.ui.theme.SignalModerateBg
import com.rai.app.ui.theme.SignalModerateBorder
import com.rai.app.ui.theme.SignalModerateFg

data class SignalPalette(
    val fg: Color,
    val bg: Color,
    val border: Color
)

fun SignalLevel.palette(): SignalPalette = when (this) {
    SignalLevel.LOW -> SignalPalette(SignalLowFg, SignalLowBg, SignalLowBorder)
    SignalLevel.MODERATE -> SignalPalette(SignalModerateFg, SignalModerateBg, SignalModerateBorder)
    SignalLevel.ELEVATED -> SignalPalette(SignalElevatedFg, SignalElevatedBg, SignalElevatedBorder)
    SignalLevel.HIGH -> SignalPalette(SignalHighFg, SignalHighBg, SignalHighBorder)
}

fun SignalStrength.palette(): SignalPalette = when (this) {
    SignalStrength.SUBTLE -> SignalPalette(SignalModerateFg, SignalModerateBg, SignalModerateBorder)
    SignalStrength.MODERATE -> SignalPalette(SignalElevatedFg, SignalElevatedBg, SignalElevatedBorder)
    SignalStrength.STRONG -> SignalPalette(SignalHighFg, SignalHighBg, SignalHighBorder)
}

fun IndicatorSeverity.palette(): SignalPalette = when (this) {
    IndicatorSeverity.INFO -> SignalPalette(SignalModerateFg, SignalModerateBg, SignalModerateBorder)
    IndicatorSeverity.NOTICE -> SignalPalette(SignalElevatedFg, SignalElevatedBg, SignalElevatedBorder)
    IndicatorSeverity.CAUTION -> SignalPalette(SignalHighFg, SignalHighBg, SignalHighBorder)
}

@Composable
fun SignalLevelBadge(
    level: SignalLevel,
    modifier: Modifier = Modifier
) {
    val p = level.palette()
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = p.bg,
        border = BorderStroke(1.dp, p.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(p.fg)
            )
            Text(
                text = level.label,
                style = MaterialTheme.typography.labelMedium,
                color = p.fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun SignalMeterBar(
    score: Int,
    level: SignalLevel,
    modifier: Modifier = Modifier
) {
    val p = level.palette()
    val fraction = (score.coerceIn(0, 100) / 100f).coerceAtLeast(0.05f)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(p.bg)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.fg)
            )
        }
    }
}

@Composable
fun ProviderModeBadge(
    providerMode: AnalysisProviderMode,
    modifier: Modifier = Modifier
) {
    val isLocal = providerMode == AnalysisProviderMode.LOCAL_HEURISTIC
    val fg = if (isLocal) RaiBlue else RaiViolet
    val bg = if (isLocal) RaiBlueSoft else RaiVioletSoft
    val border = if (isLocal) RaiBlueBorder else RaiVioletBorder
    val icon = if (isLocal) Icons.Outlined.Shield else Icons.Outlined.CloudDone

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = providerMode.label,
                style = MaterialTheme.typography.labelMedium,
                color = fg
            )
        }
    }
}
