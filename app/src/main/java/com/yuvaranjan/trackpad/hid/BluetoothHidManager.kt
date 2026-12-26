package com.yuvaranjan.trackpad.hid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors

enum class ConnectionStatus {
    DISCONNECTED,
    WAITING_FOR_HOST,
    CONNECTED
}

@SuppressLint("MissingPermission")
class BluetoothHidManager(private val context: Context) {

    companion object {
        private const val TAG = "BluetoothHidManager"
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private var hidDevice: BluetoothHidDevice? = null
    private var connectedHost: BluetoothDevice? = null
    private var isAppRegistered = false

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _hostDeviceName = MutableStateFlow<String?>(null)
    val hostDeviceName: StateFlow<String?> = _hostDeviceName.asStateFlow()

    // Pre-allocated reusable buffers
    private val mouseBuffer = ByteArray(5)
    private val keyboardBuffer = ByteArray(8)
    private val gamepadBuffer = ByteArray(8)
    private val consumerBuffer = ByteArray(1)
    private val executor = Executors.newSingleThreadExecutor()

    private val serviceListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                Log.d(TAG, "HID Device Proxy connected")
                hidDevice = proxy as BluetoothHidDevice
                registerHidApp()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                Log.d(TAG, "HID Device Proxy disconnected")
                hidDevice = null
                isAppRegistered = false
                _connectionStatus.value = ConnectionStatus.DISCONNECTED
                _hostDeviceName.value = null
            }
        }
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            Log.d(TAG, "onAppStatusChanged: registered=$registered, device=${pluggedDevice?.name}")
            isAppRegistered = registered
            if (registered) {
                if (_connectionStatus.value == ConnectionStatus.DISCONNECTED) {
                    _connectionStatus.value = ConnectionStatus.WAITING_FOR_HOST
                }
            } else {
                _connectionStatus.value = ConnectionStatus.DISCONNECTED
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            Log.d(TAG, "onConnectionStateChanged: device=${device?.name}, state=$state")
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedHost = device
                    _hostDeviceName.value = device?.name ?: device?.address ?: "Connected PC"
                    _connectionStatus.value = ConnectionStatus.CONNECTED
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (connectedHost == device) {
                        connectedHost = null
                        _hostDeviceName.value = null
                    }
                    _connectionStatus.value = if (isAppRegistered) ConnectionStatus.WAITING_FOR_HOST else ConnectionStatus.DISCONNECTED
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    _connectionStatus.value = ConnectionStatus.WAITING_FOR_HOST
                }
            }
        }

        override fun onGetReport(device: BluetoothDevice?, type: Byte, id: Byte, bufferSize: Int) {
            when (id.toInt()) {
                HidConstants.REPORT_ID_MOUSE -> {
                    synchronized(mouseBuffer) {
                        hidDevice?.replyReport(device, type, id, mouseBuffer)
                    }
                }
                HidConstants.REPORT_ID_KEYBOARD -> {
                    synchronized(keyboardBuffer) {
                        hidDevice?.replyReport(device, type, id, keyboardBuffer)
                    }
                }
                HidConstants.REPORT_ID_GAMEPAD -> {
                    synchronized(gamepadBuffer) {
                        hidDevice?.replyReport(device, type, id, gamepadBuffer)
                    }
                }
                HidConstants.REPORT_ID_CONSUMER -> {
                    synchronized(consumerBuffer) {
                        hidDevice?.replyReport(device, type, id, consumerBuffer)
                    }
                }
            }
        }

        override fun onSetReport(device: BluetoothDevice?, type: Byte, id: Byte, data: ByteArray?) {
            hidDevice?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
        }
    }

    fun start() {
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            Log.w(TAG, "Bluetooth adapter not enabled or unavailable")
            return
        }
        bluetoothAdapter.getProfileProxy(context, serviceListener, BluetoothProfile.HID_DEVICE)
    }

    fun stop() {
        unregisterHidApp()
        hidDevice?.let { proxy ->
            bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy)
            hidDevice = null
        }
    }

    private fun registerHidApp() {
        val proxy = hidDevice ?: return
        if (isAppRegistered) return

        val sdp = BluetoothHidDeviceAppSdpSettings(
            HidConstants.SDP_NAME,
            HidConstants.SDP_DESCRIPTION,
            HidConstants.SDP_PROVIDER,
            HidConstants.SUBCLASS_COMBO,
            HidConstants.COMPOSITE_REPORT_DESCRIPTOR
        )

        val success = proxy.registerApp(
            sdp,
            null,
            HidConstants.QOS_SETTINGS,
            executor,
            hidCallback
        )
        Log.d(TAG, "registerApp (Combo Keyboard+Mouse) initiated, result=$success")
    }

    private fun unregisterHidApp() {
        if (isAppRegistered) {
            hidDevice?.unregisterApp()
            isAppRegistered = false
        }
    }

    /**
     * Send low-latency relative mouse report.
     */
    fun sendMouseReport(buttons: Byte, dx: Int, dy: Int, vWheel: Int = 0, hWheel: Int = 0): Boolean {
        val device = connectedHost ?: return false
        val proxy = hidDevice ?: return false

        val clampedDx = dx.coerceIn(-127, 127).toByte()
        val clampedDy = dy.coerceIn(-127, 127).toByte()
        val clampedVWheel = vWheel.coerceIn(-127, 127).toByte()
        val clampedHWheel = hWheel.coerceIn(-127, 127).toByte()

        synchronized(mouseBuffer) {
            mouseBuffer[0] = buttons
            mouseBuffer[1] = clampedDx
            mouseBuffer[2] = clampedDy
            mouseBuffer[3] = clampedVWheel
            mouseBuffer[4] = clampedHWheel

            return proxy.sendReport(device, HidConstants.REPORT_ID_MOUSE, mouseBuffer)
        }
    }

    /**
     * Send raw keyboard report (modifiers + scancodes).
     */
    fun sendKeyboardReport(modifiers: Byte, key: Byte): Boolean {
        val device = connectedHost ?: return false
        val proxy = hidDevice ?: return false

        synchronized(keyboardBuffer) {
            keyboardBuffer[0] = modifiers
            keyboardBuffer[1] = 0 // reserved
            keyboardBuffer[2] = key
            keyboardBuffer[3] = 0
            keyboardBuffer[4] = 0
            keyboardBuffer[5] = 0
            keyboardBuffer[6] = 0
            keyboardBuffer[7] = 0

            return proxy.sendReport(device, HidConstants.REPORT_ID_KEYBOARD, keyboardBuffer)
        }
    }

    /**
     * Send low-latency Gamepad report (16 buttons, 2D analog stick X & Y, brake, throttle).
     */
    fun sendGamepadReport(
        stickX: Short,
        stickY: Short,
        throttle: Byte,
        brake: Byte,
        buttons: Int
    ): Boolean {
        val device = connectedHost ?: return false
        val proxy = hidDevice ?: return false

        synchronized(gamepadBuffer) {
            gamepadBuffer[0] = (buttons and 0xFF).toByte()
            gamepadBuffer[1] = ((buttons shr 8) and 0xFF).toByte()
            gamepadBuffer[2] = (stickX.toInt() and 0xFF).toByte()
            gamepadBuffer[3] = ((stickX.toInt() shr 8) and 0xFF).toByte()
            gamepadBuffer[4] = (stickY.toInt() and 0xFF).toByte()
            gamepadBuffer[5] = ((stickY.toInt() shr 8) and 0xFF).toByte()
            gamepadBuffer[6] = brake
            gamepadBuffer[7] = throttle

            return proxy.sendReport(device, HidConstants.REPORT_ID_GAMEPAD, gamepadBuffer)
        }
    }

    /**
     * Backward-compatible 1D steering overload (maps steering to stickX, stickY=0).
     */
    fun sendGamepadReport(
        steering: Short,
        throttle: Byte,
        brake: Byte,
        buttons: Int
    ): Boolean = sendGamepadReport(stickX = steering, stickY = 0, throttle = throttle, brake = brake, buttons = buttons)

    /**
     * Helper to press and release a shortcut combo asynchronously on the worker thread.
     */
    fun sendKeyPress(modifiers: Byte, key: Byte, holdDurationMs: Long = 20L) {
        executor.execute {
            sendKeyboardReport(modifiers, key)
            try {
                Thread.sleep(holdDurationMs)
            } catch (_: InterruptedException) {}
            sendKeyboardReport(HidConstants.MODIFIER_NONE, HidConstants.KEY_NONE)
        }
    }

    fun sendMicToggle() {
        val mod = (HidConstants.MODIFIER_LEFT_CTRL.toInt() or HidConstants.MODIFIER_LEFT_GUI.toInt()).toByte()
        sendKeyPress(mod, HidConstants.KEY_NONE)
    }

    fun sendAltTabStart() {
        executor.execute {
            sendKeyboardReport(HidConstants.MODIFIER_LEFT_ALT, HidConstants.KEY_TAB)
            try { Thread.sleep(25) } catch (_: InterruptedException) {}
            sendKeyboardReport(HidConstants.MODIFIER_LEFT_ALT, HidConstants.KEY_NONE)
        }
    }

    fun sendAltTabStep(forward: Boolean) {
        executor.execute {
            val mod = if (forward) HidConstants.MODIFIER_LEFT_ALT else (HidConstants.MODIFIER_LEFT_ALT.toInt() or HidConstants.MODIFIER_LEFT_SHIFT.toInt()).toByte()
            sendKeyboardReport(mod, HidConstants.KEY_TAB)
            try { Thread.sleep(20) } catch (_: InterruptedException) {}
            sendKeyboardReport(HidConstants.MODIFIER_LEFT_ALT, HidConstants.KEY_NONE)
        }
    }

    fun sendAltTabEnd() {
        executor.execute {
            sendKeyboardReport(HidConstants.MODIFIER_NONE, HidConstants.KEY_NONE)
        }
    }

    fun sendDirectKey(hidKeyCode: Byte, modifiers: Byte = 0) {
        sendKeyPress(modifiers, hidKeyCode)
    }

    fun sendText(text: String) {
        if (text.isEmpty()) return
        executor.execute {
            for (ch in text) {
                val pair = charToHid(ch)
                if (pair != null) {
                    val (hidCode, mods) = pair
                    sendKeyboardReport(mods, hidCode)
                    try { Thread.sleep(12) } catch (_: InterruptedException) {}
                    sendKeyboardReport(HidConstants.MODIFIER_NONE, HidConstants.KEY_NONE)
                    try { Thread.sleep(12) } catch (_: InterruptedException) {}
                }
            }
        }
    }

    fun charToHid(ch: Char): Pair<Byte, Byte>? {
        return when (ch) {
            in 'a'..'z' -> Pair((HidConstants.KEY_A + (ch - 'a')).toByte(), HidConstants.MODIFIER_NONE)
            in 'A'..'Z' -> Pair((HidConstants.KEY_A + (ch - 'A')).toByte(), HidConstants.MODIFIER_LEFT_SHIFT)
            in '1'..'9' -> Pair((HidConstants.KEY_1 + (ch - '1')).toByte(), HidConstants.MODIFIER_NONE)
            '0' -> Pair(HidConstants.KEY_0, HidConstants.MODIFIER_NONE)
            '!' -> Pair(HidConstants.KEY_1, HidConstants.MODIFIER_LEFT_SHIFT)
            '@' -> Pair(HidConstants.KEY_2, HidConstants.MODIFIER_LEFT_SHIFT)
            '#' -> Pair(HidConstants.KEY_3, HidConstants.MODIFIER_LEFT_SHIFT)
            '$' -> Pair(HidConstants.KEY_4, HidConstants.MODIFIER_LEFT_SHIFT)
            '%' -> Pair(HidConstants.KEY_5, HidConstants.MODIFIER_LEFT_SHIFT)
            '^' -> Pair(HidConstants.KEY_6, HidConstants.MODIFIER_LEFT_SHIFT)
            '&' -> Pair(HidConstants.KEY_7, HidConstants.MODIFIER_LEFT_SHIFT)
            '*' -> Pair(HidConstants.KEY_8, HidConstants.MODIFIER_LEFT_SHIFT)
            '(' -> Pair(HidConstants.KEY_9, HidConstants.MODIFIER_LEFT_SHIFT)
            ')' -> Pair(HidConstants.KEY_0, HidConstants.MODIFIER_LEFT_SHIFT)
            ' ' -> Pair(HidConstants.KEY_SPACEBAR, HidConstants.MODIFIER_NONE)
            '\n' -> Pair(HidConstants.KEY_ENTER, HidConstants.MODIFIER_NONE)
            '\t' -> Pair(HidConstants.KEY_TAB, HidConstants.MODIFIER_NONE)
            '\b' -> Pair(HidConstants.KEY_BACKSPACE, HidConstants.MODIFIER_NONE)
            '-' -> Pair(HidConstants.KEY_MINUS, HidConstants.MODIFIER_NONE)
            '_' -> Pair(HidConstants.KEY_MINUS, HidConstants.MODIFIER_LEFT_SHIFT)
            '=' -> Pair(HidConstants.KEY_EQUAL, HidConstants.MODIFIER_NONE)
            '+' -> Pair(HidConstants.KEY_EQUAL, HidConstants.MODIFIER_LEFT_SHIFT)
            '[' -> Pair(HidConstants.KEY_LEFT_BRACKET, HidConstants.MODIFIER_NONE)
            '{' -> Pair(HidConstants.KEY_LEFT_BRACKET, HidConstants.MODIFIER_LEFT_SHIFT)
            ']' -> Pair(HidConstants.KEY_RIGHT_BRACKET, HidConstants.MODIFIER_NONE)
            '}' -> Pair(HidConstants.KEY_RIGHT_BRACKET, HidConstants.MODIFIER_LEFT_SHIFT)
            '\\' -> Pair(HidConstants.KEY_BACKSLASH, HidConstants.MODIFIER_NONE)
            '|' -> Pair(HidConstants.KEY_BACKSLASH, HidConstants.MODIFIER_LEFT_SHIFT)
            ';' -> Pair(HidConstants.KEY_SEMICOLON, HidConstants.MODIFIER_NONE)
            ':' -> Pair(HidConstants.KEY_SEMICOLON, HidConstants.MODIFIER_LEFT_SHIFT)
            '\'' -> Pair(HidConstants.KEY_QUOTE, HidConstants.MODIFIER_NONE)
            '"' -> Pair(HidConstants.KEY_QUOTE, HidConstants.MODIFIER_LEFT_SHIFT)
            '`' -> Pair(HidConstants.KEY_GRAVE, HidConstants.MODIFIER_NONE)
            '~' -> Pair(HidConstants.KEY_GRAVE, HidConstants.MODIFIER_LEFT_SHIFT)
            ',' -> Pair(HidConstants.KEY_COMMA, HidConstants.MODIFIER_NONE)
            '<' -> Pair(HidConstants.KEY_COMMA, HidConstants.MODIFIER_LEFT_SHIFT)
            '.' -> Pair(HidConstants.KEY_PERIOD, HidConstants.MODIFIER_NONE)
            '>' -> Pair(HidConstants.KEY_PERIOD, HidConstants.MODIFIER_LEFT_SHIFT)
            '/' -> Pair(HidConstants.KEY_SLASH, HidConstants.MODIFIER_NONE)
            '?' -> Pair(HidConstants.KEY_SLASH, HidConstants.MODIFIER_LEFT_SHIFT)
            else -> null
        }
    }

    fun sendConsumerControl(mask: Byte) {
        executor.execute {
            val device = connectedHost ?: return@execute
            val proxy = hidDevice ?: return@execute
            synchronized(consumerBuffer) {
                consumerBuffer[0] = mask
                proxy.sendReport(device, HidConstants.REPORT_ID_CONSUMER, consumerBuffer)
            }
            try {
                Thread.sleep(25)
            } catch (_: InterruptedException) {}
            synchronized(consumerBuffer) {
                consumerBuffer[0] = 0
                proxy.sendReport(device, HidConstants.REPORT_ID_CONSUMER, consumerBuffer)
            }
        }
    }

    fun getBondedDevices(): List<BluetoothDevice> {
        return bluetoothAdapter?.bondedDevices?.toList() ?: emptyList()
    }

    fun connectDevice(device: BluetoothDevice) {
        hidDevice?.connect(device)
    }

    fun disconnect() {
        connectedHost?.let {
            hidDevice?.disconnect(it)
        }
    }
}
