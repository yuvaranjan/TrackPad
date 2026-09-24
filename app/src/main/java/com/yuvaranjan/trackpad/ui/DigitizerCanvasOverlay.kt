package com.yuvaranjan.trackpad.ui

import android.graphics.RectF
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvaranjan.trackpad.input.CentroidGestureEngine

/**
 * High-Precision AMOLED S Pen Digitizer Canvas Overlay
 *
 * Turns the phone into a dedicated graphics tablet with:
 *  - 1:1 Absolute Mapping to PC display
 *  - 16:9 Proportionate Drawing Canvas (with glowing corner alignment guides)
 *  - Live Dynamic Pressure Ring Indicator under pen tip
 *  - Real-time S Pen Proximity & Barrel button detection
 *  - Floating HUD Bar with 16:9 / Fill toggle, Barrel action toggle, and Exit
 */
@Composable
fun DigitizerCanvasOverlay(
    gestureEngine: CentroidGestureEngine,
    modifier: Modifier = Modifier
) {
    val isDigitizerActive by gestureEngine.isDigitizerActive.collectAsState()
    val isProportionate by gestureEngine.digitizerProportionate.collectAsState()
    val pressure by gestureEngine.sPenPressure.collectAsState()
    val hoverPos by gestureEngine.sPenHoverNormalized.collectAsState()
    val isBarrel by gestureEngine.isBarrelButtonPressed.collectAsState()

    AnimatedVisibility(
        visible = isDigitizerActive,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val totalWidthPx = constraints.maxWidth.toFloat()
            val totalHeightPx = constraints.maxHeight.toFloat()

            // 16:9 Canvas Calculations
            val targetAspect = 16f / 9f
            val surfaceAspect = totalWidthPx / totalHeightPx

            val canvasW: Float
            val canvasH: Float
            val offsetX: Float
            val offsetY: Float

            if (!isProportionate) {
                canvasW = totalWidthPx
                canvasH = totalHeightPx
                offsetX = 0f
                offsetY = 0f
            } else if (surfaceAspect > targetAspect) {
                canvasH = totalHeightPx
                canvasW = totalHeightPx * targetAspect
                offsetX = (totalWidthPx - canvasW) / 2f
                offsetY = 0f
            } else {
                canvasW = totalWidthPx
                canvasH = totalWidthPx / targetAspect
                offsetX = 0f
                offsetY = (totalHeightPx - canvasH) / 2f
            }

            // Canvas Guides & Visuals
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cornerBracketLen = 28.dp.toPx()
                val bracketStroke = 2.dp.toPx()
                val cyanColor = Color(0xFF00E5FF)
                val purpleColor = Color(0xFFBF5AF2)
                val dimCyan = Color(0x3300E5FF)

                // 16:9 Active Work Area Border
                drawRect(
                    color = dimCyan,
                    topLeft = Offset(offsetX, offsetY),
                    size = Size(canvasW, canvasH),
                    style = Stroke(width = 1.dp.toPx())
                )

                // Corner Brackets: Top-Left
                drawPath(
                    path = Path().apply {
                        moveTo(offsetX, offsetY + cornerBracketLen)
                        lineTo(offsetX, offsetY)
                        lineTo(offsetX + cornerBracketLen, offsetY)
                    },
                    color = cyanColor,
                    style = Stroke(width = bracketStroke, cap = StrokeCap.Round)
                )

                // Corner Brackets: Top-Right
                drawPath(
                    path = Path().apply {
                        moveTo(offsetX + canvasW - cornerBracketLen, offsetY)
                        lineTo(offsetX + canvasW, offsetY)
                        lineTo(offsetX + canvasW, offsetY + cornerBracketLen)
                    },
                    color = cyanColor,
                    style = Stroke(width = bracketStroke, cap = StrokeCap.Round)
                )

                // Corner Brackets: Bottom-Left
                drawPath(
                    path = Path().apply {
                        moveTo(offsetX, offsetY + canvasH - cornerBracketLen)
                        lineTo(offsetX, offsetY + canvasH)
                        lineTo(offsetX + cornerBracketLen, offsetY + canvasH)
                    },
                    color = cyanColor,
                    style = Stroke(width = bracketStroke, cap = StrokeCap.Round)
                )

                // Corner Brackets: Bottom-Right
                drawPath(
                    path = Path().apply {
                        moveTo(offsetX + canvasW - cornerBracketLen, offsetY + canvasH)
                        lineTo(offsetX + canvasW, offsetY + canvasH)
                        lineTo(offsetX + canvasW, offsetY + canvasH - cornerBracketLen)
                    },
                    color = cyanColor,
                    style = Stroke(width = bracketStroke, cap = StrokeCap.Round)
                )

                // Center Subtle Crosshair
                val midX = offsetX + canvasW / 2f
                val midY = offsetY + canvasH / 2f
                val chLen = 10.dp.toPx()
                drawLine(
                    color = Color(0x5500E5FF),
                    start = Offset(midX - chLen, midY),
                    end = Offset(midX + chLen, midY),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = Color(0x5500E5FF),
                    start = Offset(midX, midY - chLen),
                    end = Offset(midX, midY + chLen),
                    strokeWidth = 1.dp.toPx()
                )

                // Live S Pen Tip Indicator (Hover & Pressure Ring)
                hoverPos?.let { (normX, normY) ->
                    val tipX = normX * totalWidthPx
                    val tipY = normY * totalHeightPx
                    val activeColor = if (isBarrel) purpleColor else cyanColor

                    if (pressure > 0.005f) {
                        // In Contact: Dynamic Pressure Expansion Ring
                        val baseRadius = 6.dp.toPx()
                        val maxRadius = 26.dp.toPx()
                        val dynRadius = baseRadius + (pressure * (maxRadius - baseRadius))

                        // Outer pressure glow
                        drawCircle(
                            color = activeColor.copy(alpha = 0.25f),
                            radius = dynRadius + 4.dp.toPx(),
                            center = Offset(tipX, tipY)
                        )
                        // Pressure stroke ring
                        drawCircle(
                            color = activeColor,
                            radius = dynRadius,
                            center = Offset(tipX, tipY),
                            style = Stroke(width = (1.5f + pressure * 2.5f).dp.toPx())
                        )
                        // Center contact nib
                        drawCircle(
                            color = Color.White,
                            radius = 2.5.dp.toPx(),
                            center = Offset(tipX, tipY)
                        )
                    } else {
                        // Hover Proximity Cursor
                        drawCircle(
                            color = activeColor.copy(alpha = 0.7f),
                            radius = 7.dp.toPx(),
                            center = Offset(tipX, tipY),
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                        drawCircle(
                            color = activeColor,
                            radius = 1.8.dp.toPx(),
                            center = Offset(tipX, tipY)
                        )
                    }
                }
            }

            // Top Floating Digitizer HUD Bar
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp, start = 12.dp, end = 12.dp)
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInRoot()
                        val size = coords.size
                        gestureEngine.digitizerControlsRect = RectF(
                            pos.x,
                            pos.y,
                            pos.x + size.width,
                            pos.y + size.height
                        )
                    }
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xE614141A))
                    .border(1.dp, Color(0xFF2C2C3A), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Mode Indicator Badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(Color(0xFF00E5FF), CircleShape)
                    )
                    Text(
                        text = "S PEN DIGITIZER",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        letterSpacing = 1.1.sp
                    )
                }

                // 16:9 / Fill Aspect Ratio Switcher
                val aspectShape = RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .clip(aspectShape)
                        .background(if (isProportionate) Color(0xFF1E3A5F) else Color(0xFF22222A), aspectShape)
                        .clickable {
                            gestureEngine.setDigitizerProportionate(!isProportionate)
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isProportionate) "📐 16:9" else "↔ Fill",
                        color = if (isProportionate) Color(0xFF00E5FF) else Color(0xFF8E8E93),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Barrel Button Action (Right-Click vs Eraser)
                val barrelShape = RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .clip(barrelShape)
                        .background(if (isBarrel) Color(0xFF4A154B) else Color(0xFF22222A), barrelShape)
                        .clickable {
                            gestureEngine.barrelActionRightClick = !gestureEngine.barrelActionRightClick
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isBarrel) "Side: Active" else if (gestureEngine.barrelActionRightClick) "Side: R-Click" else "Side: Eraser",
                        color = if (isBarrel) Color(0xFFBF5AF2) else Color(0xFF8E8E93),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Real-time Pressure % Meter
                if (pressure > 0.005f) {
                    Text(
                        text = "${(pressure * 100).toInt()}%",
                        color = Color(0xFF00E5FF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // Exit Digitizer Button
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF282830), CircleShape)
                        .clickable {
                            gestureEngine.setDigitizerActive(false)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "✕",
                        color = Color(0xFF8E8E93),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Bottom Palm Rejection Pill
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCC121216))
                    .border(1.dp, Color(0xFF22222A), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "👆 Drag finger to pan canvas • ✏️ S Pen to draw",
                    color = Color(0xFF8E8E93),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
