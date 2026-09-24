package com.yuvaranjan.trackpad.ui

import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.yuvaranjan.trackpad.hid.BluetoothHidManager
import com.yuvaranjan.trackpad.hid.ConnectionStatus
import com.yuvaranjan.trackpad.input.CentroidGestureEngine
import com.yuvaranjan.trackpad.input.EdgeSide
import com.yuvaranjan.trackpad.input.TrackpadMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackpadSlate(
    hidManager: BluetoothHidManager,
    gestureEngine: CentroidGestureEngine,
    modifier: Modifier = Modifier
) {
    val connectionStatus by hidManager.connectionStatus.collectAsState()
    val hostDeviceName by hidManager.hostDeviceName.collectAsState()
    val serverHostName by gestureEngine.networkManager.serverHostName.collectAsState()
    val isDiscovered by gestureEngine.networkManager.isDiscovered.collectAsState()
    val isEdgeScrollingActive by gestureEngine.isEdgeScrollingActive.collectAsState()
    val activeEdgeSide by gestureEngine.activeEdgeSide.collectAsState()
    val edgeThumbNormY by gestureEngine.edgeThumbNormalizedY.collectAsState()
    val isDigitizerActive by gestureEngine.isDigitizerActive.collectAsState()

    var currentMode by remember { mutableStateOf(gestureEngine.mode) }
    var isSettingsVisible by remember { mutableStateOf(false) }
    var isVibeKeyboardVisible by remember { mutableStateOf(false) }
    var isDefaultKeyboardVisible by remember { mutableStateOf(false) }
    var targetIndicatorAlpha by remember { mutableFloatStateOf(0.85f) }

    val animatedIndicatorAlpha by animateFloatAsState(
        targetValue = targetIndicatorAlpha,
        animationSpec = tween(durationMillis = 800),
        label = "statusDotAlpha"
    )

    // Auto-dim controls after 3.5 seconds to preserve pure dark OLED immersion
    LaunchedEffect(currentMode, connectionStatus, isDiscovered) {
        targetIndicatorAlpha = 0.85f
        delay(3500)
        targetIndicatorAlpha = 0.08f
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    // Pure #000000 background for infinite contrast on AMOLED
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Subtle inset perimeter border giving a matte-black trackpad slab aesthetic
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
                .border(
                    width = 1.dp,
                    color = Color(0xFF1A1A1C),
                    shape = RoundedCornerShape(16.dp)
                )
        ) {
            // Raw Android View for lowest latency touch dispatch directly from window queue
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    View(context).apply {
                        setOnTouchListener { v, event ->
                            gestureEngine.onTouchEvent(event, v.width.toFloat(), v.height.toFloat())
                        }
                        setOnHoverListener { v, event ->
                            gestureEngine.onHoverEvent(event, v.width.toFloat(), v.height.toFloat())
                        }
                        setOnGenericMotionListener { v, event ->
                            gestureEngine.onGenericMotionEvent(event, v.width.toFloat(), v.height.toFloat())
                        }
                    }
                }
            )
        }

        // High-Precision AMOLED S Pen Digitizer Canvas Overlay
        DigitizerCanvasOverlay(gestureEngine = gestureEngine)

        // Minimalist Status Indicator Dot in top-right corner
        val dotColor = when (currentMode) {
            TrackpadMode.WIFI -> if (isDiscovered) Color(0xFF0A84FF) else Color(0xFFFF9F0A)
            TrackpadMode.USB -> Color(0xFFFF9F0A)
            TrackpadMode.BLUETOOTH_HID -> when (connectionStatus) {
                ConnectionStatus.CONNECTED -> Color(0xFF30D158)
                ConnectionStatus.WAITING_FOR_HOST -> Color(0xFFFF9F0A)
                ConnectionStatus.DISCONNECTED -> Color(0xFF555555)
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 20.dp, end = 20.dp)
                .size(36.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    targetIndicatorAlpha = 0.95f
                    isSettingsVisible = true
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(animatedIndicatorAlpha)
                    .background(dotColor, CircleShape)
            )
        }

        val edgeAccentColor = when (currentMode) {
            TrackpadMode.WIFI -> Color(0xFF0A84FF)
            TrackpadMode.USB -> Color(0xFFFF9F0A)
            TrackpadMode.BLUETOOTH_HID -> Color(0xFF30D158)
        }

        // Left Edge Scroll Rail
        if (gestureEngine.edgeScrollingEnabled) {
            EdgeScrollRail(
                side = EdgeSide.LEFT,
                isActive = isEdgeScrollingActive && activeEdgeSide == EdgeSide.LEFT,
                thumbNormY = edgeThumbNormY,
                idleAlpha = animatedIndicatorAlpha,
                accentColor = edgeAccentColor,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 2.dp, top = 32.dp, bottom = 32.dp)
            )
        }

        // Right Edge Scroll Rail (stops above bottom-right controls)
        if (gestureEngine.edgeScrollingEnabled) {
            EdgeScrollRail(
                side = EdgeSide.RIGHT,
                isActive = isEdgeScrollingActive && activeEdgeSide == EdgeSide.RIGHT,
                thumbNormY = edgeThumbNormY,
                idleAlpha = animatedIndicatorAlpha,
                accentColor = edgeAccentColor,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 2.dp, top = 32.dp, bottom = 100.dp)
            )
        }

        // Floating Vibe Coding Keyboard (anchored bottom-right above dial)
        VibeCodingKeyboard(
            visible = isVibeKeyboardVisible,
            onKeyPress = { vibeKey ->
                gestureEngine.sendVibeKey(vibeKey)
            },
            onOpenDefaultKeyboard = {
                isVibeKeyboardVisible = false
                isDefaultKeyboardVisible = true
            },
            onClose = {
                isVibeKeyboardVisible = false
                gestureEngine.keyboardExclusionRect = null
            },
            onBoundsChanged = { rect ->
                gestureEngine.keyboardExclusionRect = rect
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 96.dp)
        )

        // Full QWERTY Phone Keyboard Companion Bar (anchored above soft keyboard)
        PhoneKeyboardInputBar(
            visible = isDefaultKeyboardVisible,
            onSendText = { text ->
                gestureEngine.sendText(text)
            },
            onKeyPress = { vibeKey ->
                gestureEngine.sendVibeKey(vibeKey)
            },
            onOpenVibeKeyboard = {
                isDefaultKeyboardVisible = false
                isVibeKeyboardVisible = true
            },
            onClose = {
                isDefaultKeyboardVisible = false
                gestureEngine.keyboardExclusionRect = null
            },
            onBoundsChanged = { rect ->
                gestureEngine.keyboardExclusionRect = rect
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        // Floating Keyboard Companion Button (anchored bottom-right to the left of CornerActionDial)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 94.dp, bottom = 28.dp)
                .size(48.dp)
                .alpha(animatedIndicatorAlpha)
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInRoot()
                    val size = coords.size
                    gestureEngine.keyboardButtonRect = android.graphics.RectF(pos.x, pos.y, pos.x + size.width, pos.y + size.height)
                }
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isDefaultKeyboardVisible || isVibeKeyboardVisible) Color(0x990A84FF) else Color(0x80242428),
                    RoundedCornerShape(16.dp)
                )
                .border(
                    1.dp,
                    if (isDefaultKeyboardVisible || isVibeKeyboardVisible) Color(0xCC0A84FF) else Color(0x8055555D),
                    RoundedCornerShape(16.dp)
                )
                .clickable {
                    targetIndicatorAlpha = 0.95f
                    if (isDefaultKeyboardVisible || isVibeKeyboardVisible) {
                        isDefaultKeyboardVisible = false
                        isVibeKeyboardVisible = false
                        gestureEngine.keyboardExclusionRect = null
                    } else {
                        isDefaultKeyboardVisible = true
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "⌨️",
                fontSize = 20.sp
            )
        }

        // Multifunction Corner Action Dial (Bottom-Right)
        // 50% opacity subtle grey slate for single-tap Open Whisper mic toggle (Ctrl+Win),
        // long-press vertical drag interactive Alt-Tab window switcher,
        // and swipe-left to open the Vibe Coding Keyboard
        CornerActionDial(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 24.dp),
            altTabSensitivityDp = gestureEngine.altTabSensitivityDp,
            onMicToggle = {
                gestureEngine.triggerMicToggle()
            },
            onAltTabStart = {
                gestureEngine.triggerAltTabStart()
            },
            onAltTabStep = { forward ->
                gestureEngine.triggerAltTabStep(forward)
            },
            onAltTabEnd = {
                gestureEngine.triggerAltTabEnd()
            },
            onSwipeLeft = {
                isDefaultKeyboardVisible = false
                isVibeKeyboardVisible = true
            },
            onDialBoundsChanged = { rect ->
                gestureEngine.cornerExclusionRect = rect
            }
        )

        // OLED Minimalist Settings Bottom Sheet
        if (isSettingsVisible) {
            ModalBottomSheet(
                onDismissRequest = {
                    isSettingsVisible = false
                    scope.launch {
                        delay(2000)
                        targetIndicatorAlpha = 0.08f
                    }
                },
                sheetState = sheetState,
                containerColor = Color(0xFF101012),
                contentColor = Color.White
            ) {
                SettingsSheetContent(
                    connectionStatus = connectionStatus,
                    btHostName = hostDeviceName,
                    serverHostName = serverHostName,
                    isDiscovered = isDiscovered,
                    gestureEngine = gestureEngine,
                    currentMode = currentMode,
                    onModeChange = { newMode ->
                        currentMode = newMode
                        gestureEngine.mode = newMode
                    },
                    onClose = {
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            if (!sheetState.isVisible) {
                                isSettingsVisible = false
                                targetIndicatorAlpha = 0.08f
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingsSheetContent(
    connectionStatus: ConnectionStatus,
    btHostName: String?,
    serverHostName: String?,
    isDiscovered: Boolean,
    gestureEngine: CentroidGestureEngine,
    currentMode: TrackpadMode,
    onModeChange: (TrackpadMode) -> Unit,
    onClose: () -> Unit
) {
    var haptics by remember { mutableStateOf(gestureEngine.hapticsEnabled) }
    var naturalScroll by remember { mutableStateOf(gestureEngine.naturalScroll) }
    var pointerSpeed by remember { mutableFloatStateOf(gestureEngine.pointerSensitivity) }
    var scrollSpeed by remember { mutableFloatStateOf(gestureEngine.scrollSensitivity) }
    var desktopSwitchEnabled by remember { mutableStateOf(gestureEngine.desktopSwitchGestureEnabled) }
    var altTabSensitivity by remember { mutableFloatStateOf(gestureEngine.altTabSensitivityDp) }
    var manualIp by remember { mutableStateOf(gestureEngine.networkManager.targetHost) }
    var edgeScrollEnabled by remember { mutableStateOf(gestureEngine.edgeScrollingEnabled) }
    var edgeSensitivity by remember { mutableFloatStateOf(gestureEngine.edgeScrollSensitivity) }
    var edgeZoneWidth by remember { mutableFloatStateOf(gestureEngine.edgeScrollZoneWidthDp) }
    val isDigitizerActive by gestureEngine.isDigitizerActive.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        // Status header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Trackpad Slate",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                val statusText = when (currentMode) {
                    TrackpadMode.WIFI -> "Wi-Fi: ${serverHostName ?: "Scanning..."}"
                    TrackpadMode.USB -> "USB Cable: 127.0.0.1:8989"
                    TrackpadMode.BLUETOOTH_HID -> when (connectionStatus) {
                        ConnectionStatus.CONNECTED -> "Bluetooth: ${btHostName ?: "PC"}"
                        ConnectionStatus.WAITING_FOR_HOST -> "Advertising Bluetooth HID..."
                        ConnectionStatus.DISCONNECTED -> "Bluetooth disconnected"
                    }
                }
                val statusColor = when (currentMode) {
                    TrackpadMode.WIFI -> Color(0xFF0A84FF)
                    TrackpadMode.USB -> Color(0xFFFF9F0A)
                    TrackpadMode.BLUETOOTH_HID -> Color(0xFF30D158)
                }
                Text(
                    text = statusText,
                    fontSize = 13.sp,
                    color = statusColor
                )
            }

            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF242426)),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text(text = "Done", color = Color.White, fontSize = 13.sp)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Operating Mode Toggle
        Text("Active Mode", color = Color(0xFF8E8E93), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF19191C), RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            val isWifi = currentMode == TrackpadMode.WIFI
            Button(
                onClick = { onModeChange(TrackpadMode.WIFI) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isWifi) Color(0xFF0A84FF) else Color.Transparent
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("📶 Wi-Fi", color = if (isWifi) Color.White else Color(0xFF8E8E93), fontSize = 12.sp)
            }

            val isUsb = currentMode == TrackpadMode.USB
            Button(
                onClick = { onModeChange(TrackpadMode.USB) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isUsb) Color(0xFFFF9F0A) else Color.Transparent
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("⚡ USB", color = if (isUsb) Color.Black else Color(0xFF8E8E93), fontSize = 12.sp)
            }

            val isBt = currentMode == TrackpadMode.BLUETOOTH_HID
            Button(
                onClick = { onModeChange(TrackpadMode.BLUETOOTH_HID) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isBt) Color(0xFF30D158) else Color.Transparent
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("🔵 Bluetooth", color = if (isBt) Color.Black else Color(0xFF8E8E93), fontSize = 12.sp)
            }
        }

        // Wi-Fi Configuration Section
        if (currentMode == TrackpadMode.WIFI) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Auto-Discovery", color = Color(0xFF8E8E93), fontSize = 12.sp)
                Button(
                    onClick = { gestureEngine.networkManager.startAutoDiscovery() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A8A)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Rescan Wi-Fi", color = Color.White, fontSize = 11.sp)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF19191C), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                BasicTextField(
                    value = manualIp,
                    onValueChange = {
                        manualIp = it
                        gestureEngine.networkManager.setManualWifiIp(it)
                    },
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = SolidColor(Color(0xFF0A84FF)),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Open Whisper Safe Mode / Desktop Switch Gesture toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Desktop Switch Gesture", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(
                    "3-finger swipe left/right switches virtual desktops (disabled to avoid Open Whisper Ctrl+Win conflicts)",
                    color = Color(0xFF8E8E93),
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
            Switch(
                checked = desktopSwitchEnabled,
                onCheckedChange = {
                    desktopSwitchEnabled = it
                    gestureEngine.desktopSwitchGestureEnabled = it
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFF0A84FF),
                    uncheckedTrackColor = Color(0xFF2C2C2E)
                )
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Haptic feedback toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Haptic Feedback", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text("Micro-vibrations for clicks and gestures", color = Color(0xFF8E8E93), fontSize = 12.sp)
            }
            Switch(
                checked = haptics,
                onCheckedChange = {
                    haptics = it
                    gestureEngine.hapticsEnabled = it
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFF30D158),
                    uncheckedTrackColor = Color(0xFF2C2C2E)
                )
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Natural scrolling toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Natural Scrolling", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text("Content follows finger direction", color = Color(0xFF8E8E93), fontSize = 12.sp)
            }
            Switch(
                checked = naturalScroll,
                onCheckedChange = {
                    naturalScroll = it
                    gestureEngine.naturalScroll = it
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFF30D158),
                    uncheckedTrackColor = Color(0xFF2C2C2E)
                )
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Dual-Edge Thumb Scrolling Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Dual-Edge Thumb Scrolling", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(
                    "Slide thumb on left or right screen edge for touchscreen-like laptop scrolling",
                    color = Color(0xFF8E8E93),
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
            Switch(
                checked = edgeScrollEnabled,
                onCheckedChange = {
                    edgeScrollEnabled = it
                    gestureEngine.edgeScrollingEnabled = it
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFF30D158),
                    uncheckedTrackColor = Color(0xFF2C2C2E)
                )
            )
        }

        if (edgeScrollEnabled) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Edge Scroll Sensitivity (${"%.2f".format(edgeSensitivity)}x)",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Slider(
                value = edgeSensitivity,
                onValueChange = {
                    edgeSensitivity = it
                    gestureEngine.edgeScrollSensitivity = it
                },
                valueRange = 0.5f..2.5f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color(0xFF30D158),
                    inactiveTrackColor = Color(0xFF2C2C2E)
                )
            )

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Edge Gutter Width (${edgeZoneWidth.toInt()} dp)",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Slider(
                value = edgeZoneWidth,
                onValueChange = {
                    edgeZoneWidth = it
                    gestureEngine.edgeScrollZoneWidthDp = it
                },
                valueRange = 24f..52f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color(0xFF30D158),
                    inactiveTrackColor = Color(0xFF2C2C2E)
                )
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // S Pen Digitizer Mode Setting
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("S Pen Digitizer Mode", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(
                    "Turn phone into a 1:1 graphics drawing tablet with hover tracking, 4096 pressure levels, and palm rejection",
                    color = Color(0xFF8E8E93),
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
            Switch(
                checked = isDigitizerActive,
                onCheckedChange = {
                    gestureEngine.setDigitizerActive(it)
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFF00E5FF),
                    uncheckedTrackColor = Color(0xFF2C2C2E)
                )
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Pointer Speed Slider
        Text(
            text = "Cursor Speed (${"%.1f".format(pointerSpeed)}x)",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Slider(
            value = pointerSpeed,
            onValueChange = {
                pointerSpeed = it
                gestureEngine.pointerSensitivity = it
            },
            valueRange = 0.5f..2.5f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color(0xFF0A84FF),
                inactiveTrackColor = Color(0xFF2C2C2E)
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Scroll Sensitivity Slider
        Text(
            text = "Scroll Speed (${"%.2f".format(scrollSpeed)})",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Slider(
            value = scrollSpeed,
            onValueChange = {
                scrollSpeed = it
                gestureEngine.scrollSensitivity = it
            },
            valueRange = 0.04f..0.25f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color(0xFF0A84FF),
                inactiveTrackColor = Color(0xFF2C2C2E)
            )
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Alt-Tab Scrubber Travel Sensitivity Slider
        Text(
            text = "Alt-Tab Scrubber Travel (${altTabSensitivity.toInt()} dp/window)",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = "Vertical drag distance on dial required to advance to next window",
            color = Color(0xFF8E8E93),
            fontSize = 11.sp
        )
        Slider(
            value = altTabSensitivity,
            onValueChange = {
                altTabSensitivity = it
                gestureEngine.altTabSensitivityDp = it
            },
            valueRange = 16f..72f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color(0xFFFF9F0A),
                inactiveTrackColor = Color(0xFF2C2C2E)
            )
        )

        Spacer(modifier = Modifier.height(24.dp))
    }
}
