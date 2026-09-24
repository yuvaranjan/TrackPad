package com.yuvaranjan.trackpad.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvaranjan.trackpad.input.GyroSteeringEngine
import com.yuvaranjan.trackpad.input.PedalInputMode
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun SteeringWheelScreen(
    steeringEngine: GyroSteeringEngine,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Automatically register/unregister motion sensors with lifecycle
    DisposableEffect(Unit) {
        steeringEngine.start()
        onDispose {
            steeringEngine.stop()
        }
    }

    val steeringAngle by steeringEngine.steeringAngleDegrees.collectAsState()
    val normalizedSteer by steeringEngine.normalizedSteering.collectAsState()
    val throttle by steeringEngine.throttle.collectAsState()
    val brake by steeringEngine.brake.collectAsState()
    val currentGear by steeringEngine.currentGear.collectAsState()
    val isHandbrakeActive by steeringEngine.isHandbrakeActive.collectAsState()
    val isNitroActive by steeringEngine.isNitroActive.collectAsState()

    val animatedWheelAngle by animateFloatAsState(
        targetValue = steeringAngle,
        label = "wheelRotation"
    )

    // AMOLED pure black canvas
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(12.dp)
    ) {
        // Cockpit Border Frame
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, Color(0xFF1C1C22), RoundedCornerShape(20.dp))
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Wing: Brake & Downshift Controls
                Column(
                    modifier = Modifier
                        .weight(1.0f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Paddle Shift Down (Left)
                    PaddleShifterButton(
                        label = "◀ GEAR -",
                        color = Color(0xFFFF9F0A),
                        onClick = { steeringEngine.shiftDown() },
                        modifier = Modifier.fillMaxWidth(0.92f)
                    )

                    // Brake Pedal (Analog or Digital)
                    PedalControl(
                        label = "BRAKE",
                        value = brake,
                        activeColor = Color(0xFFFF453A),
                        glowColor = Color(0x66FF453A),
                        pedalMode = steeringEngine.pedalMode,
                        onValueChange = { steeringEngine.setBrakeInput(it) },
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .weight(1f)
                            .padding(vertical = 8.dp)
                    )

                    // Handbrake Toggle / Hold
                    ActionButtonPill(
                        label = "(P) HANDBRAKE",
                        isActive = isHandbrakeActive,
                        activeColor = Color(0xFFFF453A),
                        onStateChange = { steeringEngine.setHandbrake(it) },
                        modifier = Modifier.fillMaxWidth(0.92f)
                    )
                }

                // Center Column: Rotating Steering Wheel HUD & Telemetry
                Box(
                    modifier = Modifier
                        .weight(1.4f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    // Circular HUD Dial and Rotating Wheel
                    SteeringWheelHud(
                        angle = animatedWheelAngle,
                        normalized = normalizedSteer,
                        throttle = throttle,
                        currentGear = currentGear,
                        onRecenter = { steeringEngine.recenterWheel() },
                        modifier = Modifier.size(240.dp)
                    )
                }

                // Right Wing: Throttle & Upshift Controls
                Column(
                    modifier = Modifier
                        .weight(1.0f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Paddle Shift Up (Right)
                    PaddleShifterButton(
                        label = "GEAR + ▶",
                        color = Color(0xFF30D158),
                        onClick = { steeringEngine.shiftUp() },
                        modifier = Modifier.fillMaxWidth(0.92f)
                    )

                    // Throttle Pedal (Analog or Digital)
                    PedalControl(
                        label = "GAS",
                        value = throttle,
                        activeColor = Color(0xFF30D158),
                        glowColor = Color(0x6630D158),
                        pedalMode = steeringEngine.pedalMode,
                        onValueChange = { steeringEngine.setThrottleInput(it) },
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .weight(1f)
                            .padding(vertical = 8.dp)
                    )

                    // Nitrous Boost Button
                    ActionButtonPill(
                        label = "⚡ NITRO",
                        isActive = isNitroActive,
                        activeColor = Color(0xFF0A84FF),
                        onStateChange = { steeringEngine.setNitro(it) },
                        modifier = Modifier.fillMaxWidth(0.92f)
                    )
                }
            }
        }

        // Top Navigation: Recenter quick button & Settings gear
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 24.dp, top = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Steering Angle Tag
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF141418))
                    .border(1.dp, Color(0xFF24242C), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "${steeringAngle.roundToInt()}°",
                    color = Color(0xFF8E8E93),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            // Settings gear button to switch modes or configure sensitivity
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF18181D), CircleShape)
                    .border(1.dp, Color(0xFF2C2C36), CircleShape)
                    .clickable { onOpenSettings() },
                contentAlignment = Alignment.Center
            ) {
                Text(text = "⚙️", fontSize = 16.sp)
            }
        }
    }
}

/**
 * Rotating Steering Wheel Graphic and Telemetry Center
 */
@Composable
private fun SteeringWheelHud(
    angle: Float,
    normalized: Float,
    throttle: Float,
    currentGear: Int,
    onRecenter: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // Rotating Wheel Outer Rim and Spokes
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = -angle // Natural 1:1 steering wheel rotation
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f - 12.dp.toPx()
            val strokeWidth = 14.dp.toPx()

            // Outer Racing Steering Wheel Rim (Dark Leather Style)
            drawCircle(
                color = Color(0xFF1A1A20),
                radius = radius,
                center = center,
                style = Stroke(width = strokeWidth)
            )

            // Top Center Alignment Marker (Fluorescent Racing Stripe)
            val markerAngleRad = Math.toRadians(-90.0)
            val markerX = center.x + radius * cos(markerAngleRad).toFloat()
            val markerY = center.y + radius * sin(markerAngleRad).toFloat()
            drawCircle(
                color = Color(0xFFFF9F0A),
                radius = 7.dp.toPx(),
                center = Offset(markerX, markerY)
            )

            // Steering Wheel Spokes (3-Spoke GT Racing Wheel Layout)
            val spokeAngles = listOf(-90.0, 30.0, 150.0)
            for (ang in spokeAngles) {
                val rad = Math.toRadians(ang)
                val endX = center.x + (radius - strokeWidth / 2f) * cos(rad).toFloat()
                val endY = center.y + (radius - strokeWidth / 2f) * sin(rad).toFloat()
                drawLine(
                    color = Color(0xFF2A2A34),
                    start = center,
                    end = Offset(endX, endY),
                    strokeWidth = 10.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        // Center Static Hub (Zero-Recenter Button & Gear Display)
        Box(
            modifier = Modifier
                .size(108.dp)
                .clip(CircleShape)
                .background(Color(0xF0101014), CircleShape)
                .border(2.dp, Color(0xFF2E2E3A), CircleShape)
                .clickable { onRecenter() },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "GEAR",
                    color = Color(0xFF8E8E93),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "$currentGear",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "⟳ RECENTER",
                    color = Color(0xFF0A84FF),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Vertical Gas or Brake Pedal with Analog Drag or Digital Tap
 */
@Composable
private fun PedalControl(
    label: String,
    value: Float,
    activeColor: Color,
    glowColor: Color,
    pedalMode: PedalInputMode,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var componentHeight by remember { mutableFloatStateOf(1f) }
    val shape = RoundedCornerShape(16.dp)

    val dragModifier = if (pedalMode == PedalInputMode.ANALOG_SLIDE) {
        Modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { offset ->
                    val fraction = (1f - (offset.y / componentHeight)).coerceIn(0f, 1f)
                    onValueChange(fraction)
                },
                onDrag = { change, _ ->
                    change.consume()
                    val fraction = (1f - (change.position.y / componentHeight)).coerceIn(0f, 1f)
                    onValueChange(fraction)
                },
                onDragEnd = { onValueChange(0f) },
                onDragCancel = { onValueChange(0f) }
            )
        }
    } else {
        Modifier.pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    onValueChange(1f) // 100% on tap
                    tryAwaitRelease()
                    onValueChange(0f)
                }
            )
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF141418), shape)
            .border(1.dp, Color(0xFF262630), shape)
            .onGloballyPositioned { coords ->
                componentHeight = coords.size.height.toFloat()
            }
            .then(dragModifier),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Active Fill Bar (Grows upward with pressure)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(value.coerceIn(0.02f, 1.0f))
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(activeColor, activeColor.copy(alpha = 0.6f))
                    )
                )
        )

        // Label and Value Indicator Overlay
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                color = if (value > 0.3f) Color.Black else Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.2.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${(value * 100).toInt()}%",
                color = if (value > 0.3f) Color(0xCC000000) else Color(0xFF8E8E93),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

/**
 * Sequential Paddle Shifter Button (Shift Up / Shift Down)
 */
@Composable
private fun PaddleShifterButton(
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(if (isPressed) color.copy(alpha = 0.25f) else Color(0xFF18181F), shape)
            .border(1.5.dp, if (isPressed) color else Color(0xFF2E2E38), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isPressed) color else Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

/**
 * Toggle or Press Action Button (Handbrake / Nitro)
 */
@Composable
private fun ActionButtonPill(
    label: String,
    isActive: Boolean,
    activeColor: Color,
    onStateChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(if (isActive) activeColor.copy(alpha = 0.3f) else Color(0xFF16161B), shape)
            .border(1.5.dp, if (isActive) activeColor else Color(0xFF2A2A34), shape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onStateChange(true)
                        tryAwaitRelease()
                        onStateChange(false)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isActive) activeColor else Color(0xFFCCCCCC),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
    }
}
