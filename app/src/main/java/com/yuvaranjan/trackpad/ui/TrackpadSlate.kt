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
import androidx.compose.material3.Icon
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
import com.yuvaranjan.trackpad.input.RemoteType
import com.yuvaranjan.trackpad.input.TrackpadMode
import com.yuvaranjan.trackpad.ui.components.ModeMenuPill
import com.yuvaranjan.trackpad.ui.components.TrackPadIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TrackpadSlate(
    hidManager: BluetoothHidManager,
    gestureEngine: CentroidGestureEngine,
    currentRemoteType: RemoteType,
    hasUpdate: Boolean,
    onOpenModeMenu: () -> Unit,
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

        ModeMenuPill(
            currentMode = currentRemoteType,
            statusColor = dotColor,
            hasUpdate = hasUpdate,
            alpha = animatedIndicatorAlpha,
            onBoundsChanged = { rect ->
                gestureEngine.modeButtonRect = rect
            },
            onClick = {
                targetIndicatorAlpha = 0.95f
                onOpenModeMenu()
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 18.dp, end = 18.dp)
        )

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
            Icon(
                imageVector = TrackPadIcons.Keyboard,
                contentDescription = "Keyboard",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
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

    }
}
