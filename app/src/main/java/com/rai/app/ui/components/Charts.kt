package com.rai.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.rai.app.domain.model.SignalTrendPoint
import com.rai.app.domain.model.TechniqueFrequency
import com.rai.app.ui.theme.RaiBlue
import com.rai.app.ui.theme.RaiBlueSoft
import com.rai.app.ui.theme.RaiBorder
import com.rai.app.ui.theme.RaiTextMuted
import com.rai.app.ui.theme.RaiTextSecondary
import com.rai.app.ui.theme.RaiViolet

@Composable
fun TechniqueFrequencyBarChart(
    items: List<TechniqueFrequency>,
    modifier: Modifier = Modifier
) {
    val maxCount = (items.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items.forEachIndexed { index, item ->
            val barColor = if (index % 2 == 0) RaiBlue else RaiViolet
            val fraction = (item.count.toFloat() / maxCount.toFloat()).coerceIn(0.08f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.technique.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Text(
                        text = "${item.count} (${item.percentageOfAnalyses.toInt()}%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = RaiTextSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(RaiBlueSoft)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(barColor)
                    )
                }
            }
        }
    }
}

@Composable
fun SignalTrendLineChart(
    points: List<SignalTrendPoint>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .padding(vertical = 8.dp)
        ) {
            val w = size.width
            val h = size.height
            val padX = 16f
            val padY = 16f
            val usableW = (w - padX * 2).coerceAtLeast(1f)
            val usableH = (h - padY * 2).coerceAtLeast(1f)

            // Subtle horizontal guide lines (0, 50, 100)
            listOf(0f, 0.5f, 1f).forEach { ratio ->
                val y = padY + usableH * ratio
                drawLine(
                    color = RaiBorder,
                    start = Offset(padX, y),
                    end = Offset(w - padX, y),
                    strokeWidth = 2f
                )
            }

            val coords = if (points.size == 1) {
                val y = padY + usableH * (1f - (points[0].score.coerceIn(0, 100) / 100f))
                listOf(Offset(w / 2f, y))
            } else {
                points.mapIndexed { idx, pt ->
                    val x = padX + (idx.toFloat() / (points.size - 1).toFloat()) * usableW
                    val y = padY + usableH * (1f - (pt.score.coerceIn(0, 100) / 100f))
                    Offset(x, y)
                }
            }

            if (coords.size >= 2) {
                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) {
                        lineTo(coords[i].x, coords[i].y)
                    }
                }
                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, h - padY)
                    lineTo(coords.first().x, h - padY)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(RaiBlue.copy(alpha = 0.20f), Color.Transparent)
                    )
                )
                drawPath(
                    path = linePath,
                    color = RaiBlue,
                    style = Stroke(width = 5f, cap = StrokeCap.Round)
                )
            }

            coords.forEach { offset ->
                drawCircle(color = Color.White, radius = 9f, center = offset)
                drawCircle(color = RaiViolet, radius = 6f, center = offset)
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = points.first().label,
                style = MaterialTheme.typography.labelMedium,
                color = RaiTextMuted
            )
            Text(
                text = "Signal Score Trend (Recent ${points.size})",
                style = MaterialTheme.typography.labelMedium,
                color = RaiTextMuted
            )
            Text(
                text = points.last().label,
                style = MaterialTheme.typography.labelMedium,
                color = RaiTextMuted
            )
        }
    }
}
