package com.yuvaranjan.trackpad.ui

import android.graphics.RectF
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvaranjan.trackpad.input.VibeKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Floating Vibe Coding Keyboard
 *
 * Essential keys for prompt engineering & terminal CLI coding:
 *  - Laptop-aligned Inverted-T Navigation Cluster: Up (centered), Left, Down, Right
 *  - Commands: Esc, Tab, Slash (/), Backspace (⌫), Space, Enter
 *  - Dedicated Copy and Paste buttons with crisp vector icons (no ^c text)
 *  - Quick switch button to Phone's full QWERTY keyboard
 */
@Composable
fun VibeCodingKeyboard(
    visible: Boolean,
    onKeyPress: (VibeKey) -> Unit,
    onOpenDefaultKeyboard: () -> Unit,
    onClose: () -> Unit,
    onBoundsChanged: (RectF?) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
        exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
        modifier = modifier
    ) {
        val shape = RoundedCornerShape(18.dp)
        Box(
            modifier = Modifier
                .width(336.dp)
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInRoot()
                    val size = coords.size
                    onBoundsChanged(RectF(pos.x, pos.y, pos.x + size.width, pos.y + size.height))
                }
                .clip(shape)
                .background(Color(0xF2141418), shape)
                .border(1.dp, Color(0xFF2C2C32), shape)
                .padding(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header Bar with Title, Full Keyboard Switcher, and Close button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(Color(0xFF0A84FF), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "VIBE CODING",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF8E8E93),
                            letterSpacing = 1.2.sp
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Switch to full phone QWERTY keyboard
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF202024))
                                .border(1.dp, Color(0xFF2E2E36), RoundedCornerShape(12.dp))
                                .clickable {
                                    onBoundsChanged(null)
                                    onOpenDefaultKeyboard()
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "⌨️ Phone Keyboard",
                                color = Color(0xFF0A84FF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Close Button
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(Color(0xFF202024), CircleShape)
                                .clickable {
                                    onBoundsChanged(null)
                                    onClose()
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
                }

                // Row 1: Esc | Tab | / | Backspace
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VibeKeyButton(
                        label = "Esc",
                        textColor = Color(0xFFFF453A),
                        weight = 1.0f,
                        onClick = { onKeyPress(VibeKey.ESCAPE) }
                    )
                    VibeKeyButton(
                        label = "Tab",
                        textColor = Color.White,
                        weight = 1.0f,
                        onClick = { onKeyPress(VibeKey.TAB) }
                    )
                    VibeKeyButton(
                        label = "/",
                        textColor = Color(0xFF0A84FF),
                        weight = 1.0f,
                        onClick = { onKeyPress(VibeKey.SLASH) }
                    )
                    VibeKeyButton(
                        label = "⌫",
                        textColor = Color.White,
                        weight = 1.15f,
                        autoRepeat = true,
                        onClick = { onKeyPress(VibeKey.BACKSPACE) }
                    )
                }

                // Middle Area: Left Controls (Copy/Paste, Space/Enter) & Right Laptop Arrow Cluster
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Left Column: Copy / Paste, Space / Enter
                    Column(
                        modifier = Modifier.weight(1.22f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Copy & Paste Row (with crisp icons)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VibeIconButton(
                                weight = 1.0f,
                                onClick = { onKeyPress(VibeKey.CTRL_C) }
                            ) {
                                CopyIcon(color = Color(0xFFFF9F0A))
                            }
                            VibeIconButton(
                                weight = 1.0f,
                                onClick = { onKeyPress(VibeKey.CTRL_V) }
                            ) {
                                PasteIcon(color = Color(0xFFFF9F0A))
                            }
                        }

                        // Space & Enter Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VibeKeyButton(
                                label = "Space",
                                textColor = Color.White,
                                weight = 1.0f,
                                autoRepeat = true,
                                onClick = { onKeyPress(VibeKey.SPACE) }
                            )
                            VibeKeyButton(
                                label = "⏎ Enter",
                                textColor = Color(0xFF30D158),
                                weight = 1.25f,
                                onClick = { onKeyPress(VibeKey.ENTER) }
                            )
                        }
                    }

                    // Right Column: Laptop Keyboard Inverted-T Arrow Cluster
                    Column(
                        modifier = Modifier.weight(1.0f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Top row of arrow cluster: Centered Up Arrow
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Spacer(modifier = Modifier.weight(1.0f))
                            VibeKeyButton(
                                label = "↑",
                                textColor = Color.White,
                                weight = 1.0f,
                                autoRepeat = true,
                                onClick = { onKeyPress(VibeKey.UP) }
                            )
                            Spacer(modifier = Modifier.weight(1.0f))
                        }

                        // Bottom row of arrow cluster: Left | Down | Right
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            VibeKeyButton(
                                label = "←",
                                textColor = Color.White,
                                weight = 1.0f,
                                autoRepeat = true,
                                onClick = { onKeyPress(VibeKey.LEFT) }
                            )
                            VibeKeyButton(
                                label = "↓",
                                textColor = Color.White,
                                weight = 1.0f,
                                autoRepeat = true,
                                onClick = { onKeyPress(VibeKey.DOWN) }
                            )
                            VibeKeyButton(
                                label = "→",
                                textColor = Color.White,
                                weight = 1.0f,
                                autoRepeat = true,
                                onClick = { onKeyPress(VibeKey.RIGHT) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RowScope.VibeKeyButton(
    label: String,
    textColor: Color,
    weight: Float,
    autoRepeat: Boolean = false,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressedState by interactionSource.collectIsPressedAsState()
    var isGesturePressed by remember { mutableStateOf(false) }
    val isPressed = if (autoRepeat) isGesturePressed else isPressedState

    val keyShape = RoundedCornerShape(10.dp)
    val bgColor = if (isPressed) Color(0xFF2C2C34) else Color(0xFF1B1B1F)
    val borderColor = if (isPressed) Color(0xFF0A84FF) else Color(0xFF2A2A30)

    val coroutineScope = rememberCoroutineScope()
    val currentOnClick by rememberUpdatedState(onClick)

    val modifier = if (autoRepeat) {
        Modifier
            .weight(weight)
            .height(44.dp)
            .clip(keyShape)
            .background(bgColor, keyShape)
            .border(1.dp, borderColor, keyShape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isGesturePressed = true
                        currentOnClick()
                        val repeatJob = coroutineScope.launch {
                            delay(400) // Initial typematic hold delay (mimicking physical keyboard)
                            var interval = 60L
                            var count = 0
                            while (isActive) {
                                currentOnClick()
                                count++
                                if (count > 12 && interval > 35L) {
                                    interval = 35L // Accelerated repeating for quickly deleting text
                                }
                                delay(interval)
                            }
                        }
                        tryAwaitRelease()
                        repeatJob.cancel()
                        isGesturePressed = false
                    }
                )
            }
    } else {
        Modifier
            .weight(weight)
            .height(44.dp)
            .clip(keyShape)
            .background(bgColor, keyShape)
            .border(1.dp, borderColor, keyShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
fun RowScope.VibeIconButton(
    weight: Float,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val keyShape = RoundedCornerShape(10.dp)
    val bgColor = if (isPressed) Color(0xFF2C2C34) else Color(0xFF1B1B1F)
    val borderColor = if (isPressed) Color(0xFF0A84FF) else Color(0xFF2A2A30)

    Box(
        modifier = Modifier
            .weight(weight)
            .height(44.dp)
            .clip(keyShape)
            .background(bgColor, keyShape)
            .border(1.dp, borderColor, keyShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/**
 * Crisp Canvas-drawn Copy Icon (overlapping sheets of paper)
 */
@Composable
fun CopyIcon(
    color: Color = Color(0xFFFF9F0A),
    modifier: Modifier = Modifier.size(19.dp)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = 1.6f * density
        val sheetW = w * 0.62f
        val sheetH = h * 0.70f

        // Back sheet (offset to top-right)
        drawRoundRect(
            color = color.copy(alpha = 0.5f),
            topLeft = Offset(w * 0.32f, h * 0.06f),
            size = Size(sheetW, sheetH),
            cornerRadius = CornerRadius(3f * density, 3f * density),
            style = Stroke(width = strokeW)
        )
        // Front sheet (offset to bottom-left)
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.06f, h * 0.24f),
            size = Size(sheetW, sheetH),
            cornerRadius = CornerRadius(3f * density, 3f * density),
            style = Stroke(width = strokeW)
        )
    }
}

/**
 * Crisp Canvas-drawn Paste Icon (clipboard with document lines)
 */
@Composable
fun PasteIcon(
    color: Color = Color(0xFFFF9F0A),
    modifier: Modifier = Modifier.size(19.dp)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = 1.6f * density

        // Clipboard board outline
        val boardW = w * 0.74f
        val boardH = h * 0.76f
        val boardLeft = (w - boardW) / 2f
        val boardTop = h * 0.18f

        drawRoundRect(
            color = color,
            topLeft = Offset(boardLeft, boardTop),
            size = Size(boardW, boardH),
            cornerRadius = CornerRadius(3f * density, 3f * density),
            style = Stroke(width = strokeW)
        )

        // Clip at top of clipboard
        val clipW = w * 0.38f
        val clipH = h * 0.16f
        val clipLeft = (w - clipW) / 2f
        val clipTop = h * 0.06f

        drawRoundRect(
            color = color,
            topLeft = Offset(clipLeft, clipTop),
            size = Size(clipW, clipH),
            cornerRadius = CornerRadius(2.5f * density, 2.5f * density),
            style = Stroke(width = strokeW)
        )

        // Document lines on clipboard
        val lineLeft = boardLeft + boardW * 0.22f
        val lineRight = boardLeft + boardW * 0.78f
        drawLine(
            color = color.copy(alpha = 0.75f),
            start = Offset(lineLeft, boardTop + boardH * 0.42f),
            end = Offset(lineRight, boardTop + boardH * 0.42f),
            strokeWidth = strokeW * 0.9f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color.copy(alpha = 0.75f),
            start = Offset(lineLeft, boardTop + boardH * 0.64f),
            end = Offset(lineLeft + (lineRight - lineLeft) * 0.65f, boardTop + boardH * 0.64f),
            strokeWidth = strokeW * 0.9f,
            cap = StrokeCap.Round
        )
    }
}
