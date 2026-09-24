package com.yuvaranjan.trackpad.ui

import android.graphics.RectF
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * 50% Opacity Multifunction Corner Action Dial
 * 
 * Features:
 *  1. Single Tap: Toggles Open Whisper / Mic input (Ctrl + Win) with state glow.
 *  2. Long-Press & Vertical Drag: Interactive Windows Alt-Tab window switcher.
 *     - Drag Upward: Steps forward through open windows (Tab).
 *     - Drag Downward: Steps backward through open windows (Shift + Tab).
 *     - Lift Finger: Commits chosen window.
 */
@Composable
fun CornerActionDial(
    modifier: Modifier = Modifier,
    altTabSensitivityDp: Float = 36f,
    onMicToggle: () -> Unit,
    onAltTabStart: () -> Unit,
    onAltTabStep: (forward: Boolean) -> Unit,
    onAltTabEnd: () -> Unit,
    onSwipeLeft: () -> Unit,
    onDialBoundsChanged: (RectF) -> Unit
) {
    var isMicActive by remember { mutableStateOf(false) }
    var isAltTabActive by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }

    val dialScale by animateFloatAsState(
        targetValue = if (isAltTabActive) 1.14f else if (isPressed) 0.94f else 1.0f,
        animationSpec = tween(durationMillis = 150),
        label = "dialScale"
    )

    val dialBgColor by animateColorAsState(
        targetValue = when {
            isAltTabActive -> Color(0x990A84FF)
            isMicActive -> Color(0x9930D158)
            else -> Color(0x80242428) // 50% opacity subtle grey slate
        },
        animationSpec = tween(durationMillis = 200),
        label = "dialBgColor"
    )

    val dialBorderColor by animateColorAsState(
        targetValue = when {
            isAltTabActive -> Color(0xCC0A84FF)
            isMicActive -> Color(0xCC30D158)
            else -> Color(0x8055555D)
        },
        animationSpec = tween(durationMillis = 200),
        label = "dialBorderColor"
    )

    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = modifier
            .size(64.dp)
            .scale(dialScale)
            .onGloballyPositioned { coordinates ->
                val pos = coordinates.positionInRoot()
                val size = coordinates.size
                onDialBoundsChanged(RectF(pos.x, pos.y, pos.x + size.width, pos.y + size.height))
            }
            .clip(shape)
            .background(dialBgColor, shape)
            .border(1.dp, dialBorderColor, shape)
            .pointerInput(altTabSensitivityDp) {
                val stepThresholdPx: Float = altTabSensitivityDp * density
                coroutineScope {
                    while (true) {
                        awaitPointerEventScope {
                            // Touch DOWN
                            val down = awaitFirstDown()
                            val startY = down.position.y
                            val startX = down.position.x
                            var lastSteppedY = startY

                            isPressed = true
                            var gestureType = GestureType.UNDECIDED

                            // Launch long-press timer coroutine
                            val holdJob = launch {
                                delay(220)
                                if (gestureType == GestureType.UNDECIDED) {
                                    gestureType = GestureType.ALT_TAB
                                    isAltTabActive = true
                                    onAltTabStart()
                                }
                            }

                            // Touch MOVE / DRAG loop
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break

                                if (!change.pressed) {
                                    // Finger LIFTED (ACTION_UP)
                                    holdJob.cancel()
                                    isPressed = false

                                    if (gestureType == GestureType.ALT_TAB) {
                                        isAltTabActive = false
                                        onAltTabEnd()
                                    } else if (gestureType == GestureType.SWIPE_LEFT) {
                                        // Swipe left already triggered
                                    } else {
                                        // Clean single tap!
                                        isMicActive = !isMicActive
                                        onMicToggle()
                                    }
                                    change.consume()
                                    break
                                }

                                val currX = change.position.x
                                val currY = change.position.y
                                val deltaX = currX - startX
                                val deltaY = currY - startY
                                val distFromStart = hypot(deltaX, deltaY)

                                if (gestureType == GestureType.UNDECIDED && distFromStart > 18f) {
                                    // Detect horizontal swipe toward the left
                                    if (deltaX < -22f && kotlin.math.abs(deltaX) > kotlin.math.abs(deltaY) * 1.15f) {
                                        holdJob.cancel()
                                        gestureType = GestureType.SWIPE_LEFT
                                        onSwipeLeft()
                                    } else {
                                        // Vertical drag or hold -> Alt-Tab mode!
                                        holdJob.cancel()
                                        gestureType = GestureType.ALT_TAB
                                        isAltTabActive = true
                                        onAltTabStart()
                                    }
                                }

                                if (gestureType == GestureType.ALT_TAB) {
                                    change.consume()
                                    val stepDeltaY: Float = currY - lastSteppedY

                                    if (stepDeltaY < -stepThresholdPx) {
                                        // Dragged UP -> Step Forward (Tab)
                                        onAltTabStep(true)
                                        lastSteppedY = currY
                                    } else if (stepDeltaY > stepThresholdPx) {
                                        // Dragged DOWN -> Step Backward (Shift + Tab)
                                        onAltTabStep(false)
                                        lastSteppedY = currY
                                    }
                                }
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // High-definition Canvas Icon for Mic & Dial
        Canvas(modifier = Modifier.size(32.dp)) {
            val w = size.width
            val h = size.height
            val strokeColor = if (isAltTabActive || isMicActive) Color.White else Color(0xFFD1D1D6)

            if (isAltTabActive) {
                // Interactive Scrubber Wheel Icon (Horizontal tabs with arrows)
                val cardWidth = w * 0.52f
                val cardHeight = h * 0.38f
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset((w - cardWidth) / 2f, (h - cardHeight) / 2f),
                    size = Size(cardWidth, cardHeight),
                    cornerRadius = CornerRadius(6f, 6f),
                    style = Stroke(width = 2.5f)
                )
                // Scrub indicators (two vertical tick arrows)
                drawLine(
                    color = Color.White,
                    start = Offset(w * 0.5f, h * 0.12f),
                    end = Offset(w * 0.5f, h * 0.24f),
                    strokeWidth = 2.5f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White,
                    start = Offset(w * 0.5f, h * 0.76f),
                    end = Offset(w * 0.5f, h * 0.88f),
                    strokeWidth = 2.5f,
                    cap = StrokeCap.Round
                )
            } else {
                // Microphone Icon for Open Whisper
                val micWidth = w * 0.28f
                val micHeight = h * 0.44f
                val micLeft = (w - micWidth) / 2f
                val micTop = h * 0.16f

                // Mic capsule
                drawRoundRect(
                    color = strokeColor,
                    topLeft = Offset(micLeft, micTop),
                    size = Size(micWidth, micHeight),
                    cornerRadius = CornerRadius(micWidth / 2f, micWidth / 2f),
                    style = Stroke(width = 2.2f)
                )

                // Mic cradle arc
                val cradlePath = Path().apply {
                    val arcTop = micTop + micHeight * 0.40f
                    val arcBottom = micTop + micHeight + 6f
                    moveTo(micLeft - 5f, arcTop)
                    cubicTo(
                        micLeft - 5f, arcBottom,
                        micLeft + micWidth + 5f, arcBottom,
                        micLeft + micWidth + 5f, arcTop
                    )
                }
                drawPath(cradlePath, color = strokeColor, style = Stroke(width = 2.2f, cap = StrokeCap.Round))

                // Mic stand stem
                val stemY = micTop + micHeight + 6f
                drawLine(
                    color = strokeColor,
                    start = Offset(w * 0.5f, stemY),
                    end = Offset(w * 0.5f, stemY + 7f),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round
                )

                // Mic base line
                drawLine(
                    color = strokeColor,
                    start = Offset(w * 0.36f, stemY + 7f),
                    end = Offset(w * 0.64f, stemY + 7f),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private enum class GestureType {
    UNDECIDED,
    ALT_TAB,
    SWIPE_LEFT
}
