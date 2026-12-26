package com.yuvaranjan.trackpad.input

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import com.yuvaranjan.trackpad.hid.BluetoothHidManager
import com.yuvaranjan.trackpad.hid.HidConstants
import com.yuvaranjan.trackpad.network.NetworkStreamManager
import com.yuvaranjan.trackpad.network.TransportMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

enum class EdgeSide {
    LEFT,
    RIGHT
}

enum class TrackpadMode {
    WIFI,            // Ultra-low latency Wi-Fi UDP stream (auto-discovery)
    USB,             // Zero-latency USB Cable TCP stream (127.0.0.1 via adb reverse)
    BLUETOOTH_HID    // Driverless Bluetooth HID
}

class CentroidGestureEngine(
    private val context: Context,
    private val hidManager: BluetoothHidManager,
    val networkManager: NetworkStreamManager,
    private val scope: CoroutineScope
) {
    var mode: TrackpadMode = TrackpadMode.WIFI
        set(value) {
            field = value
            when (value) {
                TrackpadMode.WIFI -> networkManager.switchTransport(TransportMode.WIFI_UDP)
                TrackpadMode.USB -> networkManager.switchTransport(TransportMode.USB_TCP)
                TrackpadMode.BLUETOOTH_HID -> {}
            }
        }

    // User configurable parameters
    var hapticsEnabled: Boolean = true
    var naturalScroll: Boolean = true
    var pointerSensitivity: Float = 1.0f
    var pointerAcceleration: Float = 0.035f
    var scrollSensitivity: Float = 0.10f
    var desktopSwitchGestureEnabled: Boolean = false // Safe by default: avoids conflicting with Open Whisper (Ctrl+Win)
    var altTabSensitivityDp: Float = 36f // Range: 16f (Fast) to 64f (Slow)
    var keyboardExclusionRect: android.graphics.RectF? = null
    var keyboardButtonRect: android.graphics.RectF? = null

    // Dual-Edge Thumb Scrolling (Touchscreen-like laptop display scrolling)
    var edgeScrollingEnabled: Boolean = true
    var edgeScrollZoneWidthDp: Float = 38f
    var edgeScrollSensitivity: Float = 1.25f
    var edgeScrollRatchetDistanceDp: Float = 16f

    private val _isEdgeScrollingActive = MutableStateFlow(false)
    val isEdgeScrollingActive: StateFlow<Boolean> = _isEdgeScrollingActive.asStateFlow()

    private val _activeEdgeSide = MutableStateFlow<EdgeSide?>(null)
    val activeEdgeSide: StateFlow<EdgeSide?> = _activeEdgeSide.asStateFlow()

    private val _edgeThumbNormalizedY = MutableStateFlow(0.5f)
    val edgeThumbNormalizedY: StateFlow<Float> = _edgeThumbNormalizedY.asStateFlow()

    private var isEdgeScrolling = false
    private var edgeScrollPrevY = 0f
    private var edgeScrollLastTickY = 0f

    // S Pen Digitizer Mode State
    private val _isDigitizerActive = MutableStateFlow(false)
    val isDigitizerActive: StateFlow<Boolean> = _isDigitizerActive.asStateFlow()

    private val _digitizerProportionate = MutableStateFlow(true)
    val digitizerProportionate: StateFlow<Boolean> = _digitizerProportionate.asStateFlow()

    private val _sPenPressure = MutableStateFlow(0f)
    val sPenPressure: StateFlow<Float> = _sPenPressure.asStateFlow()

    private val _sPenHoverNormalized = MutableStateFlow<Pair<Float, Float>?>(null)
    val sPenHoverNormalized: StateFlow<Pair<Float, Float>?> = _sPenHoverNormalized.asStateFlow()

    private val _isBarrelButtonPressed = MutableStateFlow(false)
    val isBarrelButtonPressed: StateFlow<Boolean> = _isBarrelButtonPressed.asStateFlow()

    var barrelActionRightClick: Boolean = true
    var digitizerControlsRect: android.graphics.RectF? = null
    var sPenButtonRect: android.graphics.RectF? = null

    private var digitizerFingerStartX = 0f
    private var digitizerFingerStartY = 0f
    private var digitizerFingerPrevX = 0f
    private var digitizerFingerPrevY = 0f
    private var digitizerFingerDownTime = 0L

    fun toggleDigitizerMode() {
        _isDigitizerActive.value = !_isDigitizerActive.value
        if (!_isDigitizerActive.value) {
            _sPenHoverNormalized.value = null
            _sPenPressure.value = 0f
            _isBarrelButtonPressed.value = false
        }
    }

    fun setDigitizerProportionate(proportionate: Boolean) {
        _digitizerProportionate.value = proportionate
    }

    fun setDigitizerActive(active: Boolean) {
        _isDigitizerActive.value = active
        if (!active) {
            _sPenHoverNormalized.value = null
            _sPenPressure.value = 0f
            _isBarrelButtonPressed.value = false
        }
    }

    init {
        when (mode) {
            TrackpadMode.WIFI -> networkManager.switchTransport(TransportMode.WIFI_UDP)
            TrackpadMode.USB -> networkManager.switchTransport(TransportMode.USB_TCP)
            TrackpadMode.BLUETOOTH_HID -> {}
        }
    }

    // Touch tracking
    private var prevX = 0f
    private var prevY = 0f
    private var prevCentroidX = 0f
    private var prevCentroidY = 0f
    private var hasPrevCentroid = false

    // Multi-finger gesture isolation to prevent cursor jumping on finger lift
    private var isMultiFingerGesture = false
    private var isScrolling2F = false
    private var isPinching2F = false
    private var initialDistance = 0f

    private var gestureStartX = 0f
    private var gestureStartY = 0f
    private var gestureStartTime = 0L
    private var maxPointersInGesture = 0
    private var gestureFired = false

    private var isDragging = false
    private var lastTapTime = 0L

    // High-precision sub-pixel accumulators
    private var xAccumulator = 0f
    private var yAccumulator = 0f
    private var vScrollAccumulator = 0f
    private var hScrollAccumulator = 0f

    // Rate limiter & packet coalescing (target ~110Hz for BT, ~240Hz for Wi-Fi/USB)
    private var lastReportTime = 0L
    private var pendingDx = 0
    private var pendingDy = 0
    private var pendingVWheel = 0
    private var pendingHWheel = 0
    private var pendingButton: Byte = HidConstants.BUTTON_NONE

    // Kinetic momentum variables
    private var lastEventTime = 0L
    private var velocityY = 0f
    private var velocityX = 0f
    private var kineticJob: Job? = null

    // Haptics service
    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    var cornerExclusionRect: android.graphics.RectF? = null
    var modeButtonRect: android.graphics.RectF? = null
    private var isIgnoredInCorner = false

    private fun isNetworkMode(): Boolean = mode == TrackpadMode.WIFI || mode == TrackpadMode.USB

    fun onTouchEvent(event: MotionEvent, surfaceWidth: Float = 1080f, surfaceHeight: Float = 2400f): Boolean {
        val action = event.actionMasked
        val currentTime = event.eventTime

        if (action == MotionEvent.ACTION_DOWN) {
            if (cornerExclusionRect?.contains(event.x, event.y) == true ||
                modeButtonRect?.contains(event.x, event.y) == true ||
                keyboardExclusionRect?.contains(event.x, event.y) == true ||
                keyboardButtonRect?.contains(event.x, event.y) == true ||
                sPenButtonRect?.contains(event.x, event.y) == true ||
                digitizerControlsRect?.contains(event.x, event.y) == true) {
                isIgnoredInCorner = true
                return false
            }

            if (edgeScrollingEnabled && !_isDigitizerActive.value) {
                val density = context.resources.displayMetrics.density
                val edgeZonePx = edgeScrollZoneWidthDp * density
                val isLeftEdge = event.x < edgeZonePx
                val isRightEdge = event.x > (surfaceWidth - edgeZonePx)
                if (isLeftEdge || isRightEdge) {
                    cancelKineticFling()
                    isEdgeScrolling = true
                    val side = if (isLeftEdge) EdgeSide.LEFT else EdgeSide.RIGHT
                    _activeEdgeSide.value = side
                    _isEdgeScrollingActive.value = true
                    _edgeThumbNormalizedY.value = (event.y / surfaceHeight).coerceIn(0f, 1f)
                    edgeScrollPrevY = event.y
                    edgeScrollLastTickY = event.y
                    lastEventTime = currentTime
                    velocityY = 0f
                    performRatchetTick()
                    return true
                }
            }
        }
        if (isIgnoredInCorner) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                isIgnoredInCorner = false
            }
            return false
        }

        if (isEdgeScrolling) {
            if (action == MotionEvent.ACTION_MOVE) {
                val dt = (currentTime - lastEventTime).coerceAtLeast(1)
                lastEventTime = currentTime

                val deltaY = event.y - edgeScrollPrevY
                edgeScrollPrevY = event.y
                _edgeThumbNormalizedY.value = (event.y / surfaceHeight).coerceIn(0f, 1f)

                // Direct 1:1 touchscreen scrolling feel
                val scrollMultiplierY = if (naturalScroll) deltaY else -deltaY
                vScrollAccumulator += (scrollMultiplierY * scrollSensitivity * 1.6f * edgeScrollSensitivity)

                val outVWheel = vScrollAccumulator.toInt()
                vScrollAccumulator -= outVWheel
                pendingVWheel += outVWheel

                val currentVy = (deltaY / dt.toFloat()) * 1000f
                velocityY = (velocityY * 0.35f) + (currentVy * 0.65f)

                val density = context.resources.displayMetrics.density
                if (abs(event.y - edgeScrollLastTickY) >= edgeScrollRatchetDistanceDp * density) {
                    performRatchetTick()
                    edgeScrollLastTickY = event.y
                }

                val minInterval = if (isNetworkMode()) 4L else 9L
                if (currentTime - lastReportTime >= minInterval) {
                    flushReportsImmediately()
                    lastReportTime = currentTime
                }
                return true
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                isEdgeScrolling = false
                _isEdgeScrollingActive.value = false
                _activeEdgeSide.value = null
                if (abs(velocityY) > 750f) {
                    startKineticFling()
                }
                return true
            }
        }

        val pointerCount = event.pointerCount
        val isStylus = (0 until pointerCount).any { event.getToolType(it) == MotionEvent.TOOL_TYPE_STYLUS }

        // S Pen Digitizer Mode: Finger touch moves around the canvas (2D Pan / Scroll)
        if (_isDigitizerActive.value && !isStylus) {
            val x = event.x
            val y = event.y
            val hitControls = (digitizerControlsRect?.contains(x, y) == true) ||
                    (keyboardButtonRect?.contains(x, y) == true) ||
                    (keyboardExclusionRect?.contains(x, y) == true) ||
                    (cornerExclusionRect?.contains(x, y) == true)
            if (hitControls) {
                return false
            }

            // Palm rejection: If S Pen is actively touching/drawing, drop finger touch to prevent canvas jerk
            if (_sPenPressure.value > 0.01f) {
                return true
            }

            // Palm rejection: Filter out flat palm touches (touch size > 0.40f)
            val touchSize = event.size
            if (touchSize > 0.40f) {
                return true
            }

            // Finger touch moves around the canvas (2D Pan / Scroll)
            when (action) {
                MotionEvent.ACTION_DOWN -> {
                    digitizerFingerStartX = x
                    digitizerFingerStartY = y
                    digitizerFingerPrevX = x
                    digitizerFingerPrevY = y
                    digitizerFingerDownTime = currentTime
                    vScrollAccumulator = 0f
                    hScrollAccumulator = 0f
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = x - digitizerFingerPrevX
                    val dy = y - digitizerFingerPrevY
                    digitizerFingerPrevX = x
                    digitizerFingerPrevY = y

                    val scrollMultiplierY = if (naturalScroll) dy else -dy
                    val scrollMultiplierX = if (naturalScroll) -dx else dx

                    vScrollAccumulator += (scrollMultiplierY * scrollSensitivity * 1.5f)
                    hScrollAccumulator += (scrollMultiplierX * scrollSensitivity * 1.5f)

                    val outV = vScrollAccumulator.toInt()
                    val outH = hScrollAccumulator.toInt()
                    vScrollAccumulator -= outV
                    hScrollAccumulator -= outH

                    if (outV != 0 || outH != 0) {
                        pendingVWheel += outV
                        pendingHWheel += outH
                        val minInterval = if (isNetworkMode()) 4L else 9L
                        if (currentTime - lastReportTime >= minInterval) {
                            flushReportsImmediately()
                            lastReportTime = currentTime
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dist = hypot(x - digitizerFingerStartX, y - digitizerFingerStartY)
                    val elapsed = currentTime - digitizerFingerDownTime
                    if (dist < 12f * context.resources.displayMetrics.density && elapsed < 220L) {
                        performHapticClick()
                        performTapClick(HidConstants.BUTTON_LEFT)
                    }
                    return true
                }
            }
        }

        // Handle S Pen Stylus input (Digitizer 1:1 or Precision Pen)
        if (isStylus) {
            val isBarrel = (event.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY != 0)
            _isBarrelButtonPressed.value = isBarrel

            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                _sPenPressure.value = 0f
                if (isNetworkMode()) {
                    val coords = calculateDigitizerCoordinates(event.x, event.y, surfaceWidth, surfaceHeight)
                    if (coords != null) {
                        networkManager.sendStylus(
                            normX = coords.first,
                            normY = coords.second,
                            pressure = 0,
                            isDown = false,
                            isBarrel = isBarrel,
                            isAbsolute = _isDigitizerActive.value
                        )
                    }
                }
                return true
            }

            val pressureInt = (event.pressure * 4095).toInt().coerceIn(0, 4095)
            _sPenPressure.value = event.pressure
            _sPenHoverNormalized.value = Pair(event.x / surfaceWidth, event.y / surfaceHeight)

            if (isNetworkMode()) {
                val coords = calculateDigitizerCoordinates(event.x, event.y, surfaceWidth, surfaceHeight)
                if (coords != null) {
                    networkManager.sendStylus(
                        normX = coords.first,
                        normY = coords.second,
                        pressure = pressureInt,
                        isDown = true,
                        isBarrel = isBarrel,
                        isAbsolute = _isDigitizerActive.value
                    )
                }
            }
            return true
        }

        if (pointerCount > maxPointersInGesture) {
            maxPointersInGesture = pointerCount
        }

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                cancelKineticFling()

                gestureStartTime = currentTime
                gestureStartX = event.x
                gestureStartY = event.y
                prevX = event.x
                prevY = event.y
                maxPointersInGesture = 1
                hasPrevCentroid = false
                isMultiFingerGesture = false
                isScrolling2F = false
                isPinching2F = false
                gestureFired = false
                lastEventTime = currentTime

                // Double tap and hold -> Drag Lock
                val timeSinceLastTap = currentTime - lastTapTime
                if (timeSinceLastTap < 260) {
                    isDragging = true
                    performHapticClick()
                    pendingButton = HidConstants.BUTTON_LEFT
                    dispatchClick(HidConstants.BUTTON_LEFT, isDown = true)
                    flushReportsImmediately()
                } else {
                    pendingButton = HidConstants.BUTTON_NONE
                }
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelKineticFling()
                isMultiFingerGesture = true

                if (pointerCount == 2) {
                    val cX = (event.getX(0) + event.getX(1)) / 2f
                    val cY = (event.getY(0) + event.getY(1)) / 2f
                    prevCentroidX = cX
                    prevCentroidY = cY
                    hasPrevCentroid = true
                    initialDistance = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
                    isScrolling2F = false
                    isPinching2F = false
                    velocityY = 0f
                    velocityX = 0f
                } else if (pointerCount >= 3) {
                    val avgX = (0 until pointerCount).map { event.getX(it) }.average().toFloat()
                    val avgY = (0 until pointerCount).map { event.getY(it) }.average().toFloat()
                    gestureStartX = avgX
                    gestureStartY = avgY
                    gestureStartTime = currentTime
                    hasPrevCentroid = false
                }
            }

            MotionEvent.ACTION_MOVE -> {
                val dt = (currentTime - lastEventTime).coerceAtLeast(1)
                lastEventTime = currentTime

                // Single finger movement is ONLY allowed if this gesture never had multiple fingers.
                if (pointerCount == 1 && !isMultiFingerGesture && !gestureFired) {
                    val currX = event.x
                    val currY = event.y
                    val deltaX = currX - prevX
                    val deltaY = currY - prevY
                    prevX = currX
                    prevY = currY

                    val dist = hypot(deltaX, deltaY)

                    val speed = dist / dt.toFloat()
                    val accel = 1.0f + (speed * pointerAcceleration)
                    val scaledDx = deltaX * accel * pointerSensitivity
                    val scaledDy = deltaY * accel * pointerSensitivity

                    xAccumulator += scaledDx
                    yAccumulator += scaledDy

                    val outDx = xAccumulator.toInt()
                    val outDy = yAccumulator.toInt()
                    xAccumulator -= outDx
                    yAccumulator -= outDy

                    pendingDx += outDx
                    pendingDy += outDy
                    pendingButton = if (isDragging) HidConstants.BUTTON_LEFT else HidConstants.BUTTON_NONE

                    val minInterval = if (isNetworkMode()) 4L else 9L
                    if (currentTime - lastReportTime >= minInterval) {
                        flushReportsImmediately()
                        lastReportTime = currentTime
                    }
                } else if (pointerCount == 2 && !gestureFired) {
                    val cX = (event.getX(0) + event.getX(1)) / 2f
                    val cY = (event.getY(0) + event.getY(1)) / 2f
                    val currentDistance = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
                    val distDelta = currentDistance - initialDistance

                    if (hasPrevCentroid) {
                        val deltaCx = cX - prevCentroidX
                        val deltaCy = cY - prevCentroidY

                        // Mode lock: distinguish scrolling vs pinch-zoom cleanly
                        if (!isScrolling2F && !isPinching2F) {
                            val centroidMove = hypot(deltaCx, deltaCy)
                            if (centroidMove > 4f) {
                                isScrolling2F = true
                            } else if (abs(distDelta) > 60f) {
                                isPinching2F = true
                            }
                        }

                        if (isPinching2F) {
                            val zoomDelta = (distDelta * 0.05f).toInt()
                            if (zoomDelta != 0) {
                                dispatchZoom(zoomDelta)
                                initialDistance = currentDistance
                            }
                        } else {
                            // Two-finger smooth scrolling
                            val currentVy = (deltaCy / dt.toFloat()) * 1000f
                            val currentVx = (deltaCx / dt.toFloat()) * 1000f
                            velocityY = (velocityY * 0.35f) + (currentVy * 0.65f)
                            velocityX = (velocityX * 0.35f) + (currentVx * 0.65f)

                            val scrollMultiplierY = if (naturalScroll) deltaCy else -deltaCy
                            val scrollMultiplierX = if (naturalScroll) -deltaCx else deltaCx

                            vScrollAccumulator += (scrollMultiplierY * scrollSensitivity)
                            hScrollAccumulator += (scrollMultiplierX * scrollSensitivity)

                            val outVWheel = vScrollAccumulator.toInt()
                            val outHWheel = hScrollAccumulator.toInt()
                            vScrollAccumulator -= outVWheel
                            hScrollAccumulator -= outHWheel

                            pendingVWheel += outVWheel
                            pendingHWheel += outHWheel

                            val minInterval = if (isNetworkMode()) 4L else 9L
                            if (currentTime - lastReportTime >= minInterval) {
                                flushReportsImmediately()
                                lastReportTime = currentTime
                            }
                        }
                    }

                    prevCentroidX = cX
                    prevCentroidY = cY
                    hasPrevCentroid = true
                } else if (pointerCount == 3 && !gestureFired) {
                    val avgX = (0 until 3).map { event.getX(it) }.average().toFloat()
                    val avgY = (0 until 3).map { event.getY(it) }.average().toFloat()
                    val deltaX = avgX - gestureStartX
                    val deltaY = avgY - gestureStartY

                    val threshold = 70f
                    if (abs(deltaY) > threshold && abs(deltaY) > abs(deltaX) * 1.3f) {
                        gestureFired = true
                        performHapticClick()
                        if (deltaY < -threshold) {
                            // 3-Finger Swipe UP -> Task View
                            dispatchShortcut(NetworkStreamManager.SHORTCUT_WIN_TAB, HidConstants.MODIFIER_LEFT_GUI, HidConstants.KEY_TAB)
                        } else {
                            // 3-Finger Swipe DOWN -> Show Desktop
                            dispatchShortcut(NetworkStreamManager.SHORTCUT_WIN_D, HidConstants.MODIFIER_LEFT_GUI, HidConstants.KEY_D)
                        }
                    } else if (abs(deltaX) > threshold && abs(deltaX) > abs(deltaY) * 1.3f) {
                        if (desktopSwitchGestureEnabled) {
                            gestureFired = true
                            performHapticClick()
                            if (deltaX > threshold) {
                                // 3-Finger Swipe RIGHT -> Next Virtual Desktop
                                val mod = (HidConstants.MODIFIER_LEFT_GUI.toInt() or HidConstants.MODIFIER_LEFT_CTRL.toInt()).toByte()
                                dispatchShortcut(NetworkStreamManager.SHORTCUT_DESKTOP_RIGHT, mod, HidConstants.KEY_RIGHT_ARROW)
                            } else {
                                // 3-Finger Swipe LEFT -> Prev Virtual Desktop
                                val mod = (HidConstants.MODIFIER_LEFT_GUI.toInt() or HidConstants.MODIFIER_LEFT_CTRL.toInt()).toByte()
                                dispatchShortcut(NetworkStreamManager.SHORTCUT_DESKTOP_LEFT, mod, HidConstants.KEY_LEFT_ARROW)
                            }
                        }
                    }
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                // Ensure no pending mouse move reports leak during multi-finger lift
                pendingDx = 0
                pendingDy = 0
                flushReportsImmediately()

                if (pointerCount == 2 && isScrolling2F && !gestureFired) {
                    hasPrevCentroid = false
                    startKineticFling()
                }
            }

            MotionEvent.ACTION_UP -> {
                pendingDx = 0
                pendingDy = 0
                flushReportsImmediately()
                val gestureDuration = currentTime - gestureStartTime

                if (isDragging) {
                    isDragging = false
                    pendingButton = HidConstants.BUTTON_NONE
                    dispatchClick(HidConstants.BUTTON_LEFT, isDown = false)
                    flushReportsImmediately()
                    performHapticClick()
                } else if (!gestureFired && gestureDuration < 230L && !isScrolling2F && !isPinching2F) {
                    val distMoved = hypot(event.x - gestureStartX, event.y - gestureStartY)
                    if (distMoved < 22f) {
                        when (maxPointersInGesture) {
                            1 -> {
                                performTapClick(HidConstants.BUTTON_LEFT)
                                lastTapTime = currentTime
                            }
                            2 -> {
                                performTapClick(HidConstants.BUTTON_RIGHT)
                            }
                            3 -> {
                                performTapClick(HidConstants.BUTTON_MIDDLE)
                            }
                        }
                    }
                }

                hasPrevCentroid = false
                isMultiFingerGesture = false
                isScrolling2F = false
                isPinching2F = false
                maxPointersInGesture = 0
                gestureFired = false
            }

            MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                pendingButton = HidConstants.BUTTON_NONE
                pendingDx = 0
                pendingDy = 0
                flushReportsImmediately()
                cancelKineticFling()
                hasPrevCentroid = false
                isMultiFingerGesture = false
                isScrolling2F = false
                isPinching2F = false
                maxPointersInGesture = 0
                gestureFired = false
            }
        }
        return true
    }

    private fun flushReportsImmediately() {
        if (pendingDx != 0 || pendingDy != 0) {
            if (isNetworkMode()) {
                networkManager.sendMove(pendingButton, pendingDx, pendingDy)
            } else {
                hidManager.sendMouseReport(pendingButton, pendingDx, pendingDy, 0, 0)
            }
            pendingDx = 0
            pendingDy = 0
        }

        if (pendingVWheel != 0 || pendingHWheel != 0) {
            if (isNetworkMode()) {
                networkManager.sendWheel(pendingVWheel, pendingHWheel)
            } else {
                hidManager.sendMouseReport(pendingButton, 0, 0, pendingVWheel, pendingHWheel)
            }
            pendingVWheel = 0
            pendingHWheel = 0
        }
    }

    private fun dispatchClick(button: Byte, isDown: Boolean) {
        if (isNetworkMode()) {
            networkManager.sendClick(button, isDown)
        } else {
            val mask = if (isDown) button else HidConstants.BUTTON_NONE
            hidManager.sendMouseReport(mask, 0, 0)
        }
    }

    private fun dispatchShortcut(shortcutId: Byte, btMod: Byte, btKey: Byte) {
        if (isNetworkMode()) {
            networkManager.sendShortcut(shortcutId)
        } else {
            hidManager.sendKeyPress(btMod, btKey)
        }
    }

    private fun dispatchZoom(zoomDelta: Int) {
        if (isNetworkMode()) {
            networkManager.sendShortcut(NetworkStreamManager.SHORTCUT_ZOOM, zoomDelta)
        } else {
            hidManager.sendKeyboardReport(HidConstants.MODIFIER_LEFT_CTRL, HidConstants.KEY_NONE)
            hidManager.sendMouseReport(HidConstants.BUTTON_NONE, 0, 0, vWheel = zoomDelta)
            hidManager.sendKeyboardReport(HidConstants.MODIFIER_NONE, HidConstants.KEY_NONE)
        }
    }

    private fun performTapClick(button: Byte) {
        performHapticClick()
        scope.launch(Dispatchers.Default) {
            dispatchClick(button, isDown = true)
            delay(28)
            dispatchClick(button, isDown = false)
        }
    }

    private fun performHapticClick() {
        if (!hapticsEnabled) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(18)
            }
        } catch (_: Exception) {}
    }

    private fun startKineticFling() {
        if (abs(velocityY) < 650f && abs(velocityX) < 650f) return

        kineticJob?.cancel()
        kineticJob = scope.launch(Dispatchers.Default) {
            var currentVy = velocityY.coerceIn(-2800f, 2800f)
            var currentVx = velocityX.coerceIn(-2800f, 2800f)
            val friction = 0.80f

            while (isActive && (abs(currentVy) > 30f || abs(currentVx) > 30f)) {
                val deltaCy = currentVy * 0.016f
                val deltaCx = currentVx * 0.016f

                val scrollMultiplierY = if (naturalScroll) deltaCy else -deltaCy
                val scrollMultiplierX = if (naturalScroll) -deltaCx else deltaCx

                vScrollAccumulator += (scrollMultiplierY * scrollSensitivity)
                hScrollAccumulator += (scrollMultiplierX * scrollSensitivity)

                val outVWheel = vScrollAccumulator.toInt()
                val outHWheel = hScrollAccumulator.toInt()
                vScrollAccumulator -= outVWheel
                hScrollAccumulator -= outHWheel

                if (outVWheel != 0 || outHWheel != 0) {
                    if (isNetworkMode()) {
                        networkManager.sendWheel(outVWheel, outHWheel)
                    } else {
                        hidManager.sendMouseReport(
                            HidConstants.BUTTON_NONE,
                            0,
                            0,
                            vWheel = outVWheel,
                            hWheel = outHWheel
                        )
                    }
                }

                currentVy *= friction
                currentVx *= friction
                delay(16)
            }
        }
    }

    private fun cancelKineticFling() {
        kineticJob?.cancel()
        kineticJob = null
        velocityY = 0f
        velocityX = 0f
    }

    fun triggerMicToggle() {
        performHapticClick()
        if (isNetworkMode()) {
            networkManager.sendMicToggle()
        } else {
            hidManager.sendMicToggle()
        }
    }

    fun triggerAltTabStart() {
        performHapticClick()
        if (isNetworkMode()) {
            networkManager.sendAltTabStart()
        } else {
            hidManager.sendAltTabStart()
        }
    }

    fun triggerAltTabStep(forward: Boolean) {
        performRatchetTick()
        if (isNetworkMode()) {
            networkManager.sendAltTabStep(forward)
        } else {
            hidManager.sendAltTabStep(forward)
        }
    }

    fun triggerAltTabEnd() {
        if (isNetworkMode()) {
            networkManager.sendAltTabEnd()
        } else {
            hidManager.sendAltTabEnd()
        }
    }

    fun performRatchetTick() {
        if (!hapticsEnabled) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(12)
            }
        } catch (_: Exception) {}
    }

    fun sendVibeKey(key: VibeKey) {
        performHapticClick()
        if (isNetworkMode()) {
            val (vk, mods) = when (key) {
                VibeKey.ESCAPE -> Pair(0x1B, 0)
                VibeKey.TAB -> Pair(0x09, 0)
                VibeKey.SLASH -> Pair(0xBF, 0) // OEM_2
                VibeKey.BACKSPACE -> Pair(0x08, 0)
                VibeKey.SPACE -> Pair(0x20, 0)
                VibeKey.ENTER -> Pair(0x0D, 0)
                VibeKey.UP -> Pair(0x26, 0)
                VibeKey.DOWN -> Pair(0x28, 0)
                VibeKey.LEFT -> Pair(0x25, 0)
                VibeKey.RIGHT -> Pair(0x27, 0)
                VibeKey.CTRL_C -> Pair(0x43, 1) // Ctrl + C (Copy)
                VibeKey.CTRL_V -> Pair(0x56, 1) // Ctrl + V (Paste)
            }
            networkManager.sendKey(vk, mods)
        } else {
            val (hidCode, mods) = when (key) {
                VibeKey.ESCAPE -> Pair(HidConstants.KEY_ESCAPE, HidConstants.MODIFIER_NONE)
                VibeKey.TAB -> Pair(HidConstants.KEY_TAB, HidConstants.MODIFIER_NONE)
                VibeKey.SLASH -> Pair(HidConstants.KEY_SLASH, HidConstants.MODIFIER_NONE)
                VibeKey.BACKSPACE -> Pair(HidConstants.KEY_BACKSPACE, HidConstants.MODIFIER_NONE)
                VibeKey.SPACE -> Pair(HidConstants.KEY_SPACEBAR, HidConstants.MODIFIER_NONE)
                VibeKey.ENTER -> Pair(HidConstants.KEY_ENTER, HidConstants.MODIFIER_NONE)
                VibeKey.UP -> Pair(HidConstants.KEY_UP_ARROW, HidConstants.MODIFIER_NONE)
                VibeKey.DOWN -> Pair(HidConstants.KEY_DOWN_ARROW, HidConstants.MODIFIER_NONE)
                VibeKey.LEFT -> Pair(HidConstants.KEY_LEFT_ARROW, HidConstants.MODIFIER_NONE)
                VibeKey.RIGHT -> Pair(HidConstants.KEY_RIGHT_ARROW, HidConstants.MODIFIER_NONE)
                VibeKey.CTRL_C -> Pair(HidConstants.KEY_C, HidConstants.MODIFIER_LEFT_CTRL)
                VibeKey.CTRL_V -> Pair(HidConstants.KEY_V, HidConstants.MODIFIER_LEFT_CTRL)
            }
            hidManager.sendDirectKey(hidCode, mods)
        }
    }

    fun sendText(text: String) {
        if (text.isEmpty()) return
        if (isNetworkMode()) {
            networkManager.sendText(text)
        } else {
            hidManager.sendText(text)
        }
    }

    fun calculateDigitizerCoordinates(x: Float, y: Float, surfaceWidth: Float, surfaceHeight: Float): Pair<Int, Int>? {
        if (surfaceWidth <= 0f || surfaceHeight <= 0f) return null
        if (!_digitizerProportionate.value) {
            val nx = (x / surfaceWidth).coerceIn(0f, 1f)
            val ny = (y / surfaceHeight).coerceIn(0f, 1f)
            return Pair((nx * 65535).toInt(), (ny * 65535).toInt())
        }

        // 16:9 Proportionate Canvas (centered in surface)
        val targetAspect = 16f / 9f
        val surfaceAspect = surfaceWidth / surfaceHeight

        val canvasW: Float
        val canvasH: Float
        val offsetX: Float
        val offsetY: Float

        if (surfaceAspect > targetAspect) {
            canvasH = surfaceHeight
            canvasW = surfaceHeight * targetAspect
            offsetX = (surfaceWidth - canvasW) / 2f
            offsetY = 0f
        } else {
            canvasW = surfaceWidth
            canvasH = surfaceWidth / targetAspect
            offsetX = 0f
            offsetY = (surfaceHeight - canvasH) / 2f
        }

        val relX = (x - offsetX) / canvasW
        val relY = (y - offsetY) / canvasH

        val nx = relX.coerceIn(0f, 1f)
        val ny = relY.coerceIn(0f, 1f)

        return Pair((nx * 65535).toInt(), (ny * 65535).toInt())
    }

    fun onHoverEvent(event: MotionEvent, surfaceWidth: Float = 1080f, surfaceHeight: Float = 2400f): Boolean {
        val isStylus = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
        if (!isStylus) return false

        val action = event.actionMasked
        if (action == MotionEvent.ACTION_HOVER_EXIT) {
            _sPenHoverNormalized.value = null
            _sPenPressure.value = 0f
            _isBarrelButtonPressed.value = false
            return true
        }

        val isBarrel = (event.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY != 0)
        _isBarrelButtonPressed.value = isBarrel
        _sPenHoverNormalized.value = Pair(event.x / surfaceWidth, event.y / surfaceHeight)
        _sPenPressure.value = 0f

        if (isNetworkMode()) {
            val coords = calculateDigitizerCoordinates(event.x, event.y, surfaceWidth, surfaceHeight)
            if (coords != null) {
                networkManager.sendStylus(
                    normX = coords.first,
                    normY = coords.second,
                    pressure = 0,
                    isDown = false,
                    isBarrel = isBarrel,
                    isAbsolute = _isDigitizerActive.value
                )
            }
        }
        return true
    }

    fun onGenericMotionEvent(event: MotionEvent, surfaceWidth: Float = 1080f, surfaceHeight: Float = 2400f): Boolean {
        val isStylus = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
        if (isStylus) {
            return onHoverEvent(event, surfaceWidth, surfaceHeight)
        }
        return false
    }
}

enum class VibeKey {
    ESCAPE,
    TAB,
    SLASH,
    BACKSPACE,
    SPACE,
    ENTER,
    UP,
    DOWN,
    LEFT,
    RIGHT,
    CTRL_C,
    CTRL_V
}
