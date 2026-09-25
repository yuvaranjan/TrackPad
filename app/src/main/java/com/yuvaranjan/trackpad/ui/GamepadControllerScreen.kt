package com.yuvaranjan.trackpad.ui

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvaranjan.trackpad.hid.BluetoothHidManager
import com.yuvaranjan.trackpad.hid.HidConstants
import com.yuvaranjan.trackpad.network.NetworkStreamManager
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun GamepadControllerScreen(
    hidManager: BluetoothHidManager,
    networkManager: NetworkStreamManager,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val vibrator = remember { com.yuvaranjan.trackpad.input.HapticHelper.getVibrator(context) }

    var buttonsMask by remember { mutableIntStateOf(0) }
    var leftStickX by remember { mutableFloatStateOf(0f) }
    var leftStickY by remember { mutableFloatStateOf(0f) }
    var rightTrigger by remember { mutableFloatStateOf(0f) }
    var leftTrigger by remember { mutableFloatStateOf(0f) }

    fun updateButton(mask: Int, isDown: Boolean) {
        if (isDown) {
            com.yuvaranjan.trackpad.input.HapticHelper.click(vibrator)
        }
        buttonsMask = if (isDown) buttonsMask or mask else buttonsMask and mask.inv()
        dispatch(
            hidManager = hidManager,
            networkManager = networkManager,
            stickX = leftStickX,
            stickY = leftStickY,
            throttle = rightTrigger,
            brake = leftTrigger,
            buttons = buttonsMask
        )
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        dispatch(
            hidManager = hidManager,
            networkManager = networkManager,
            stickX = 0f,
            stickY = 0f,
            throttle = 0f,
            brake = 0f,
            buttons = 0
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, Color(0xFF1B1B22), RoundedCornerShape(20.dp))
                .padding(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Row: Shoulder Bumpers (LB, RB) & Triggers (LT, RT) + Center Menu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Shoulders (LT / LB)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GamepadShoulderButton(
                            label = "LT",
                            onPressChange = { isDown ->
                                leftTrigger = if (isDown) 1f else 0f
                                updateButton(HidConstants.GAMEPAD_BTN_LT, isDown)
                            }
                        )
                        GamepadShoulderButton(
                            label = "LB",
                            onPressChange = { isDown ->
                                updateButton(HidConstants.GAMEPAD_BTN_LB, isDown)
                            }
                        )
                    }

                    // Center Menu Buttons (Select, Mode Settings, Start)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SmallMenuButton(label = "SELECT") { isDown ->
                            updateButton(HidConstants.GAMEPAD_BTN_SELECT, isDown)
                        }

                        // Settings Icon to Switch Mode
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1A1A22), CircleShape)
                                .border(1.dp, Color(0xFF2C2C38), CircleShape)
                                .clickable { onOpenSettings() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "⚙️", fontSize = 15.sp)
                        }

                        SmallMenuButton(label = "START") { isDown ->
                            updateButton(HidConstants.GAMEPAD_BTN_START, isDown)
                        }
                    }

                    // Right Shoulders (RB / RT)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GamepadShoulderButton(
                            label = "RB",
                            onPressChange = { isDown ->
                                updateButton(HidConstants.GAMEPAD_BTN_RB, isDown)
                            }
                        )
                        GamepadShoulderButton(
                            label = "RT",
                            onPressChange = { isDown ->
                                rightTrigger = if (isDown) 1f else 0f
                                updateButton(HidConstants.GAMEPAD_BTN_RT, isDown)
                            }
                        )
                    }
                }

                // Main Gamepad Body (Left: Thumbstick + D-Pad, Right: Face Buttons ABXY)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Section: Analog Thumbstick
                    Box(
                        modifier = Modifier
                            .size(190.dp)
                            .padding(start = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        VirtualJoystick(
                            onMove = { x, y ->
                                leftStickX = x
                                leftStickY = -y // Invert screen Y so dragging UP is positive Y (+32767)
                                dispatch(
                                    hidManager = hidManager,
                                    networkManager = networkManager,
                                    stickX = leftStickX,
                                    stickY = leftStickY,
                                    throttle = rightTrigger,
                                    brake = leftTrigger,
                                    buttons = buttonsMask
                                )
                            }
                        )
                    }

                    // Right Section: ABXY Diamond Button Cluster
                    Box(
                        modifier = Modifier
                            .size(190.dp)
                            .padding(end = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AbxyCluster(
                            onButtonPress = { mask, isDown ->
                                updateButton(mask, isDown)
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun dispatch(
    hidManager: BluetoothHidManager,
    networkManager: NetworkStreamManager,
    stickX: Float,
    stickY: Float,
    throttle: Float,
    brake: Float,
    buttons: Int
) {
    networkManager.sendGamepad(stickX, stickY, throttle, brake, buttons)
    val sx = (stickX * 32767f).toInt().toShort()
    val sy = (stickY * 32767f).toInt().toShort()
    val t = (throttle * 255f).toInt().toByte()
    val b = (brake * 255f).toInt().toByte()
    hidManager.sendGamepadReport(sx, sy, t, b, buttons)
}

@Composable
private fun VirtualJoystick(
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val vibrator = remember { com.yuvaranjan.trackpad.input.HapticHelper.getVibrator(context) }
    var thumbOffset by remember { mutableStateOf(Offset.Zero) }
    val maxRadiusPx = 80f
    var wasAtEdge by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(170.dp)
            .clip(CircleShape)
            .background(Color(0xFF141418), CircleShape)
            .border(1.5.dp, Color(0xFF282834), CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        com.yuvaranjan.trackpad.input.HapticHelper.click(vibrator)
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val delta = offset - center
                        val dist = delta.getDistance()
                        val clamped = if (dist > maxRadiusPx) {
                            delta * (maxRadiusPx / dist)
                        } else delta
                        thumbOffset = clamped
                        onMove(clamped.x / maxRadiusPx, clamped.y / maxRadiusPx)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val newOffset = thumbOffset + dragAmount
                        val dist = newOffset.getDistance()
                        val isEdge = dist >= maxRadiusPx * 0.95f
                        if (isEdge && !wasAtEdge) {
                            com.yuvaranjan.trackpad.input.HapticHelper.click(vibrator)
                            wasAtEdge = true
                        } else if (!isEdge) {
                            wasAtEdge = false
                        }
                        val clamped = if (dist > maxRadiusPx) {
                            newOffset * (maxRadiusPx / dist)
                        } else newOffset
                        thumbOffset = clamped
                        onMove(clamped.x / maxRadiusPx, clamped.y / maxRadiusPx)
                    },
                    onDragEnd = {
                        wasAtEdge = false
                        thumbOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDragCancel = {
                        wasAtEdge = false
                        thumbOffset = Offset.Zero
                        onMove(0f, 0f)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Center Rest Circle
        Box(
            modifier = Modifier
                .size(72.dp)
                .offset { IntOffset(thumbOffset.x.roundToInt(), thumbOffset.y.roundToInt()) }
                .clip(CircleShape)
                .background(Color(0xFF282832), CircleShape)
                .border(2.dp, Color(0xFF0A84FF), CircleShape)
        )
    }
}

@Composable
private fun AbxyCluster(
    onButtonPress: (Int, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(170.dp),
        contentAlignment = Alignment.Center
    ) {
        // Y (Top, Yellow)
        AbxyButton(
            label = "Y",
            color = Color(0xFFFFD60A),
            modifier = Modifier.align(Alignment.TopCenter)
        ) { isDown -> onButtonPress(HidConstants.GAMEPAD_BTN_Y, isDown) }

        // A (Bottom, Green)
        AbxyButton(
            label = "A",
            color = Color(0xFF30D158),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) { isDown -> onButtonPress(HidConstants.GAMEPAD_BTN_A, isDown) }

        // X (Left, Blue)
        AbxyButton(
            label = "X",
            color = Color(0xFF0A84FF),
            modifier = Modifier.align(Alignment.CenterStart)
        ) { isDown -> onButtonPress(HidConstants.GAMEPAD_BTN_X, isDown) }

        // B (Right, Red)
        AbxyButton(
            label = "B",
            color = Color(0xFFFF453A),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) { isDown -> onButtonPress(HidConstants.GAMEPAD_BTN_B, isDown) }
    }
}

@Composable
private fun AbxyButton(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onPressChange: (Boolean) -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(if (isPressed) color.copy(alpha = 0.35f) else Color(0xFF16161B), CircleShape)
            .border(1.5.dp, if (isPressed) color else Color(0xFF2E2E38), CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        onPressChange(true)
                        tryAwaitRelease()
                        isPressed = false
                        onPressChange(false)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun GamepadShoulderButton(
    label: String,
    onPressChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var isPressed by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .width(68.dp)
            .height(38.dp)
            .clip(shape)
            .background(if (isPressed) Color(0xFF32323C) else Color(0xFF18181F), shape)
            .border(1.dp, if (isPressed) Color(0xFF0A84FF) else Color(0xFF282832), shape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        onPressChange(true)
                        tryAwaitRelease()
                        isPressed = false
                        onPressChange(false)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isPressed) Color.White else Color(0xFF8E8E93),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SmallMenuButton(
    label: String,
    onPressChange: (Boolean) -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)

    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (isPressed) Color(0xFF2C2C36) else Color(0xFF16161A), shape)
            .border(1.dp, Color(0xFF282830), shape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        onPressChange(true)
                        tryAwaitRelease()
                        isPressed = false
                        onPressChange(false)
                    }
                )
            }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color(0xFF8E8E93),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
    }
}
