package com.yuvaranjan.trackpad.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.yuvaranjan.trackpad.input.EdgeSide

/**
 * Dual-Edge Thumb Scroll Rail
 *
 * Visual indicator providing:
 *  - Subtle guide ticks when idle (auto-dimmed to preserve pure black AMOLED immersion)
 *  - Dynamic OLED accent glow when thumb touches the edge
 *  - Smooth tracking thumb capsule indicator that follows the thumb's vertical motion
 */
@Composable
fun EdgeScrollRail(
    side: EdgeSide,
    isActive: Boolean,
    thumbNormY: Float,
    idleAlpha: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedActiveAlpha by animateFloatAsState(
        targetValue = if (isActive) 1.0f else idleAlpha,
        animationSpec = tween(durationMillis = 200),
        label = "railAlpha"
    )

    val animatedThumbY by animateFloatAsState(
        targetValue = thumbNormY.coerceIn(0.05f, 0.95f),
        animationSpec = tween(durationMillis = 60),
        label = "thumbY"
    )

    Box(
        modifier = modifier
            .width(14.dp)
            .fillMaxHeight()
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val isLeft = side == EdgeSide.LEFT

            // Track X position (hug the screen edge closely)
            val trackX = if (isLeft) w * 0.35f else w * 0.65f
            val trackW = 2.5f * density

            // Draw track line
            val trackBrush = if (isActive) {
                Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.2f * animatedActiveAlpha),
                        accentColor.copy(alpha = 0.8f * animatedActiveAlpha),
                        accentColor.copy(alpha = 0.2f * animatedActiveAlpha)
                    )
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0x00333338),
                        Color(0xFF333338).copy(alpha = animatedActiveAlpha),
                        Color(0x00333338)
                    )
                )
            }

            drawLine(
                brush = trackBrush,
                start = Offset(trackX, h * 0.08f),
                end = Offset(trackX, h * 0.92f),
                strokeWidth = trackW,
                cap = StrokeCap.Round
            )

            // Draw subtle detent tick marks along the track
            val tickCount = 9
            val tickLength = 5f * density
            val tickColor = if (isActive) {
                accentColor.copy(alpha = 0.5f * animatedActiveAlpha)
            } else {
                Color(0xFF44444C).copy(alpha = animatedActiveAlpha)
            }

            for (i in 1 until tickCount) {
                val fraction = i.toFloat() / tickCount.toFloat()
                val tickY = h * 0.10f + (h * 0.80f * fraction)
                val startX = if (isLeft) trackX - tickLength else trackX
                val endX = if (isLeft) trackX else trackX + tickLength

                drawLine(
                    color = tickColor,
                    start = Offset(startX, tickY),
                    end = Offset(endX, tickY),
                    strokeWidth = 1.4f * density,
                    cap = StrokeCap.Round
                )
            }

            // Draw active thumb capsule indicator
            if (isActive) {
                val thumbH = 38f * density
                val thumbW = 5.5f * density
                val thumbTop = (h * animatedThumbY) - (thumbH / 2f)
                val thumbLeft = trackX - (thumbW / 2f)

                // Outer glow
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.35f * animatedActiveAlpha),
                    topLeft = Offset(thumbLeft - (2f * density), thumbTop - (2f * density)),
                    size = Size(thumbW + (4f * density), thumbH + (4f * density)),
                    cornerRadius = CornerRadius(thumbW, thumbW)
                )

                // Core capsule
                drawRoundRect(
                    color = accentColor.copy(alpha = animatedActiveAlpha),
                    topLeft = Offset(thumbLeft, thumbTop),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(thumbW, thumbW)
                )
            }
        }
    }
}
