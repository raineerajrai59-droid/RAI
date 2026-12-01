package com.rai.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rai.app.ui.theme.RaiBlue
import com.rai.app.ui.theme.RaiTextPrimary
import com.rai.app.ui.theme.RaiViolet

/**
 * Custom branded vector logo for RAI (Recognizing Artificial Influence):
 * A protection shield split with a subtle violet awareness prism and an observation eye core.
 */
@Composable
fun RaiLogo(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f

        // Soft halo ring
        drawCircle(
            color = RaiBlue.copy(alpha = 0.08f),
            radius = w * 0.48f,
            center = Offset(cx, cy)
        )

        // Shield silhouette
        val shieldPath = Path().apply {
            moveTo(cx, h * 0.12f)
            lineTo(w * 0.84f, h * 0.25f)
            lineTo(w * 0.84f, h * 0.50f)
            cubicTo(
                w * 0.84f, h * 0.72f,
                w * 0.68f, h * 0.84f,
                cx, h * 0.90f
            )
            cubicTo(
                w * 0.32f, h * 0.84f,
                w * 0.16f, h * 0.72f,
                w * 0.16f, h * 0.50f
            )
            lineTo(w * 0.16f, h * 0.25f)
            close()
        }
        drawPath(path = shieldPath, color = RaiBlue)

        // Right-half violet prism facet
        val prismPath = Path().apply {
            moveTo(cx, h * 0.18f)
            lineTo(w * 0.78f, h * 0.29f)
            lineTo(w * 0.78f, h * 0.50f)
            cubicTo(
                w * 0.78f, h * 0.68f,
                w * 0.65f, h * 0.79f,
                cx, h * 0.84f
            )
            close()
        }
        drawPath(path = prismPath, color = RaiViolet.copy(alpha = 0.88f))

        // Awareness eye outline
        val eyePath = Path().apply {
            moveTo(w * 0.29f, h * 0.50f)
            cubicTo(w * 0.38f, h * 0.37f, w * 0.62f, h * 0.37f, w * 0.71f, h * 0.50f)
            cubicTo(w * 0.62f, h * 0.63f, w * 0.38f, h * 0.63f, w * 0.29f, h * 0.50f)
            close()
        }
        drawPath(path = eyePath, color = Color.White)

        // Iris + pupil
        drawCircle(
            color = RaiTextPrimary,
            radius = w * 0.085f,
            center = Offset(cx, h * 0.50f)
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.028f,
            center = Offset(cx + w * 0.025f, h * 0.475f)
        )

        // Subtle outer rim highlight
        drawPath(
            path = shieldPath,
            color = Color.White.copy(alpha = 0.25f),
            style = Stroke(width = w * 0.02f, cap = StrokeCap.Round)
        )
    }
}
