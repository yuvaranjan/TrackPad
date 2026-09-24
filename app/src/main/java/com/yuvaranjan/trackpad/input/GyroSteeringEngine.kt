package com.yuvaranjan.trackpad.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.yuvaranjan.trackpad.hid.BluetoothHidManager
import com.yuvaranjan.trackpad.hid.HidConstants
import com.yuvaranjan.trackpad.network.NetworkStreamManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class PedalInputMode {
    ANALOG_SLIDE, // Slide vertically to modulate gas/brake percentage
    DIGITAL_TAP   // Tap button for instant 100% gas/brake
}

class GyroSteeringEngine(
    private val context: Context,
    val hidManager: BluetoothHidManager,
    val networkManager: NetworkStreamManager,
    private val scope: CoroutineScope
) : SensorEventListener {

    companion object {
        private const val TAG = "GyroSteeringEngine"
    }

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    var hapticsEnabled: Boolean = true
    var pedalMode: PedalInputMode = PedalInputMode.ANALOG_SLIDE
    var steeringLockDegrees: Float = 180f // User preference: 180° default (half turn each side)
    var deadzonePercent: Float = 0.03f    // 3% center deadzone to prevent straight-line jitter

    private var centerOffsetAngle: Float = 0f
    private var lastRawRoll: Float = 0f
    private var wasPastCenterPositive: Boolean? = null

    // Sensor transformation matrices
    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    // Observable states for UI rendering
    private val _steeringAngleDegrees = MutableStateFlow(0f)
    val steeringAngleDegrees: StateFlow<Float> = _steeringAngleDegrees.asStateFlow()

    private val _normalizedSteering = MutableStateFlow(0f) // -1.0 (Full Left) to +1.0 (Full Right)
    val normalizedSteering: StateFlow<Float> = _normalizedSteering.asStateFlow()

    private val _throttle = MutableStateFlow(0f) // 0.0 to 1.0
    val throttle: StateFlow<Float> = _throttle.asStateFlow()

    private val _brake = MutableStateFlow(0f) // 0.0 to 1.0
    val brake: StateFlow<Float> = _brake.asStateFlow()

    private val _currentGear = MutableStateFlow(1) // 1 to 6
    val currentGear: StateFlow<Int> = _currentGear.asStateFlow()

    private val _isHandbrakeActive = MutableStateFlow(false)
    val isHandbrakeActive: StateFlow<Boolean> = _isHandbrakeActive.asStateFlow()

    private val _isNitroActive = MutableStateFlow(false)
    val isNitroActive: StateFlow<Boolean> = _isNitroActive.asStateFlow()

    private var activeButtonsMask: Int = 0
    private var isSensorRunning = false

    fun start() {
        if (!isSensorRunning && rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
            isSensorRunning = true
            Log.d(TAG, "Gyro steering motion sensor registered")
        }
    }

    fun stop() {
        if (isSensorRunning) {
            sensorManager.unregisterListener(this)
            isSensorRunning = false
            resetInputs()
            Log.d(TAG, "Gyro steering motion sensor unregistered")
        }
    }

    fun recenterWheel() {
        centerOffsetAngle = lastRawRoll
        performHapticSnap()
        Log.d(TAG, "Recalibrated steering zero reference to $centerOffsetAngle deg")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != rotationSensor?.type) return

        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)

        // Remap coordinates for standard landscape orientation:
        // X-axis points right (along long edge), Y-axis points up
        SensorManager.remapCoordinateSystem(
            rotationMatrix,
            SensorManager.AXIS_Y,
            SensorManager.AXIS_MINUS_X,
            remappedMatrix
        )
        SensorManager.getOrientation(remappedMatrix, orientationAngles)

        // Roll in degrees (-180 to +180) representing steering tilt
        val rawRoll = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()
        lastRawRoll = rawRoll

        var calibrated = rawRoll - centerOffsetAngle
        while (calibrated > 180f) calibrated -= 360f
        while (calibrated < -180f) calibrated += 360f

        _steeringAngleDegrees.value = calibrated

        // Center notch haptic feedback when crossing 0°
        val isPositiveNow = calibrated > 1.5f
        val isNegativeNow = calibrated < -1.5f
        if (wasPastCenterPositive != null) {
            if (wasPastCenterPositive == true && isNegativeNow) {
                performHapticSnap()
                wasPastCenterPositive = false
            } else if (wasPastCenterPositive == false && isPositiveNow) {
                performHapticSnap()
                wasPastCenterPositive = true
            }
        } else {
            if (isPositiveNow) wasPastCenterPositive = true
            else if (isNegativeNow) wasPastCenterPositive = false
        }

        // Apply deadzone and steering lock angle normalization
        val deadzoneAngle = steeringLockDegrees * deadzonePercent
        val norm = if (abs(calibrated) <= deadzoneAngle) {
            0f
        } else {
            val sign = if (calibrated > 0) 1f else -1f
            val effective = abs(calibrated) - deadzoneAngle
            val maxRange = steeringLockDegrees - deadzoneAngle
            (sign * (effective / maxRange)).coerceIn(-1.0f, 1.0f)
        }

        _normalizedSteering.value = norm
        dispatchState()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    fun setThrottleInput(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        if (_throttle.value != clamped) {
            _throttle.value = clamped
            dispatchState()
        }
    }

    fun setBrakeInput(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        if (_brake.value != clamped) {
            _brake.value = clamped
            dispatchState()
        }
    }

    fun shiftUp() {
        if (_currentGear.value < 6) {
            _currentGear.value++
            performHapticShift()
            triggerButtonPulse(HidConstants.GAMEPAD_BTN_RB) // Shift Up button
        }
    }

    fun shiftDown() {
        if (_currentGear.value > 1) {
            _currentGear.value--
            performHapticShift()
            triggerButtonPulse(HidConstants.GAMEPAD_BTN_LB) // Shift Down button
        }
    }

    fun setHandbrake(active: Boolean) {
        _isHandbrakeActive.value = active
        setButtonState(HidConstants.GAMEPAD_BTN_HANDBRAKE, active)
        if (active) performHapticClick()
    }

    fun setNitro(active: Boolean) {
        _isNitroActive.value = active
        setButtonState(HidConstants.GAMEPAD_BTN_NITRO, active)
        if (active) performHapticClick()
    }

    fun setButtonState(mask: Int, isPressed: Boolean) {
        activeButtonsMask = if (isPressed) {
            activeButtonsMask or mask
        } else {
            activeButtonsMask and mask.inv()
        }
        dispatchState()
    }

    private fun triggerButtonPulse(mask: Int) {
        scope.launch {
            setButtonState(mask, true)
            kotlinx.coroutines.delay(40)
            setButtonState(mask, false)
        }
    }

    private fun resetInputs() {
        _steeringAngleDegrees.value = 0f
        _normalizedSteering.value = 0f
        _throttle.value = 0f
        _brake.value = 0f
        _isHandbrakeActive.value = false
        _isNitroActive.value = false
        activeButtonsMask = 0
        dispatchState()
    }

    private fun dispatchState() {
        val steer = _normalizedSteering.value
        val throt = _throttle.value
        val brk = _brake.value
        val btns = activeButtonsMask

        // Wi-Fi or USB Cable transport
        networkManager.sendGamepad(
            steering = steer,
            throttle = throt,
            brake = brk,
            buttons = btns
        )

        // Bluetooth HID transport
        val steerShort = (steer * 32767f).toInt().toShort()
        val throtByte = (throt * 255f).toInt().toByte()
        val brkByte = (brk * 255f).toInt().toByte()
        hidManager.sendGamepadReport(
            steering = steerShort,
            throttle = throtByte,
            brake = brkByte,
            buttons = btns
        )
    }

    private fun performHapticSnap() {
        if (!hapticsEnabled || vibrator == null) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(10)
            }
        } catch (_: Exception) {}
    }

    private fun performHapticShift() {
        if (!hapticsEnabled || vibrator == null) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(25)
            }
        } catch (_: Exception) {}
    }

    private fun performHapticClick() {
        if (!hapticsEnabled || vibrator == null) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(8)
            }
        } catch (_: Exception) {}
    }
}
