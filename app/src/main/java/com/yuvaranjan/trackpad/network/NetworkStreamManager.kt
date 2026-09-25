package com.yuvaranjan.trackpad.network

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.Executors

enum class TransportMode {
    WIFI_UDP,
    USB_TCP
}

class NetworkStreamManager {

    companion object {
        private const val TAG = "NetworkStreamManager"
        const val DEFAULT_PORT = 8989
        const val USB_HOST = "127.0.0.1"

        const val PKT_MOVE: Byte = 1
        const val PKT_WHEEL: Byte = 2
        const val PKT_CLICK: Byte = 3
        const val PKT_SHORTCUT: Byte = 4
        const val PKT_STYLUS: Byte = 5
        const val PKT_KEY: Byte = 7
        const val PKT_TEXT: Byte = 8
        const val PKT_GAMEPAD: Byte = 9
        const val PKT_RUMBLE: Byte = 10

        const val SHORTCUT_WIN_TAB: Byte = 1
        const val SHORTCUT_WIN_D: Byte = 2
        const val SHORTCUT_DESKTOP_LEFT: Byte = 3
        const val SHORTCUT_DESKTOP_RIGHT: Byte = 4
        const val SHORTCUT_ZOOM: Byte = 5
        const val SHORTCUT_MIC_TOGGLE: Byte = 6
        const val SHORTCUT_ALTTAB_START: Byte = 7
        const val SHORTCUT_ALTTAB_STEP: Byte = 8
        const val SHORTCUT_ALTTAB_END: Byte = 9

        private const val DISCOVER_REQ = "TRACKPAD_DISCOVER"
        private const val DISCOVER_ACK_PREFIX = "TRACKPAD_OFFER:"
    }

    var transportMode: TransportMode = TransportMode.WIFI_UDP
        private set

    var targetHost: String = USB_HOST
    var targetPort: Int = DEFAULT_PORT

    private val _serverHostName = MutableStateFlow<String?>("Searching for PC...")
    val serverHostName: StateFlow<String?> = _serverHostName.asStateFlow()

    private val _discoveredHost = MutableStateFlow<String?>(null)
    val discoveredHost: StateFlow<String?> = _discoveredHost.asStateFlow()

    private val _discoveredIp = MutableStateFlow<String?>(null)
    val discoveredIp: StateFlow<String?> = _discoveredIp.asStateFlow()

    private val _isDiscovered = MutableStateFlow(false)
    val isDiscovered: StateFlow<Boolean> = _isDiscovered.asStateFlow()

    // UDP resources (for Wi-Fi)
    private var udpSocket: DatagramSocket? = null
    private var resolvedAddress: InetAddress? = null

    // TCP resources (for USB ADB reverse)
    private var tcpSocket: Socket? = null
    private var tcpOutputStream: OutputStream? = null

    private var wifiLock: WifiManager.WifiLock? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    var onRumbleReceived: ((largeMotor: Int, smallMotor: Int) -> Unit)? = null
    private var udpReceiverThread: Thread? = null
    private var tcpReceiverThread: Thread? = null

    private val executor = Executors.newSingleThreadExecutor()
    private val discoveryExecutor = Executors.newSingleThreadExecutor()

    // Pre-allocated buffers to prevent GC during 240Hz streaming
    private val buffer = ByteArray(32)
    private val byteBuffer = ByteBuffer.wrap(buffer)
    private val udpPacket = DatagramPacket(buffer, buffer.size)

    init {
        // Start in Wi-Fi UDP mode with auto-discovery
        startAutoDiscovery()
    }

    fun acquireWifiLocks(context: Context) {
        try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                wifiLock = wifiManager?.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "TrackPad:WifiLowLatencyLock")
            } else {
                @Suppress("DEPRECATION")
                wifiLock = wifiManager?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "TrackPad:WifiHighPerfLock")
            }
            wifiLock?.setReferenceCounted(false)
            wifiLock?.acquire()

            multicastLock = wifiManager?.createMulticastLock("TrackPad:MulticastLock")
            multicastLock?.setReferenceCounted(false)
            multicastLock?.acquire()
            Log.d(TAG, "Low-latency Wi-Fi and multicast locks acquired")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to acquire wifi locks: ${e.message}")
        }
    }

    fun switchTransport(mode: TransportMode) {
        transportMode = mode
        if (mode == TransportMode.USB_TCP) {
            targetHost = USB_HOST
            _serverHostName.value = "USB Cable (127.0.0.1)"
            reconnect()
        } else {
            val savedIp = _discoveredIp.value
            if (!savedIp.isNullOrBlank()) {
                targetHost = savedIp
                val host = _discoveredHost.value ?: "PC"
                _serverHostName.value = "$host ($savedIp)"
                reconnect()
            } else {
                _serverHostName.value = "Searching for PC..."
                startAutoDiscovery()
            }
        }
    }

    fun setManualWifiIp(ip: String, port: Int = DEFAULT_PORT) {
        targetHost = ip.trim()
        targetPort = port
        _discoveredIp.value = targetHost
        _serverHostName.value = "Wi-Fi ($targetHost)"
        transportMode = TransportMode.WIFI_UDP
        reconnect()
    }

    private fun getBroadcastAddresses(): List<InetAddress> {
        val list = mutableListOf<InetAddress>()
        try {
            list.add(InetAddress.getByName("255.255.255.255"))
            val interfaces = java.net.NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (iface.isLoopback || !iface.isUp) continue
                for (interfaceAddress in iface.interfaceAddresses) {
                    val broadcast = interfaceAddress.broadcast
                    if (broadcast != null) {
                        list.add(broadcast)
                    }
                }
            }
        } catch (_: Exception) {}
        return list.distinct()
    }

    fun startAutoDiscovery() {
        discoveryExecutor.execute {
            try {
                val discSocket = DatagramSocket().apply {
                    broadcast = true
                    soTimeout = 1200
                }
                val pingData = DISCOVER_REQ.toByteArray(Charsets.UTF_8)
                val broadcastAddrs = getBroadcastAddresses()

                val recvBuf = ByteArray(128)
                val respPacket = DatagramPacket(recvBuf, recvBuf.size)

                for (attempt in 1..4) {
                    try {
                        for (bAddr in broadcastAddrs) {
                            val pingPacket = DatagramPacket(pingData, pingData.size, bAddr, DEFAULT_PORT)
                            discSocket.send(pingPacket)
                        }

                        discSocket.receive(respPacket)
                        val msg = String(respPacket.data, 0, respPacket.length, Charsets.UTF_8)
                        if (msg.startsWith(DISCOVER_ACK_PREFIX)) {
                            val hostName = msg.substringAfter(DISCOVER_ACK_PREFIX).trim()
                            val pcIp = respPacket.address.hostAddress ?: ""
                            Log.d(TAG, "Auto-discovered PC: $hostName at $pcIp")

                            _discoveredHost.value = hostName
                            _discoveredIp.value = pcIp
                            _isDiscovered.value = true

                            if (transportMode == TransportMode.WIFI_UDP) {
                                targetHost = pcIp
                                resolvedAddress = respPacket.address
                                _serverHostName.value = "$hostName ($pcIp)"
                                reconnect()
                            }
                            break
                        }
                    } catch (_: Exception) {
                        // Timeout on this attempt, retry
                    }
                }
                discSocket.close()
            } catch (e: Exception) {
                Log.w(TAG, "Discovery broadcast failed: ${e.message}")
            }
        }
    }

    private fun reconnect() {
        executor.execute {
            closeSockets()
            if (transportMode == TransportMode.USB_TCP) {
                connectTcp()
            } else {
                connectUdp()
            }
        }
    }

    private fun connectTcp() {
        try {
            val sock = Socket(USB_HOST, targetPort)
            sock.tcpNoDelay = true
            sock.sendBufferSize = 65536
            tcpSocket = sock
            tcpOutputStream = sock.getOutputStream()
            startTcpReceiver(sock)
            _serverHostName.value = "Connected via USB (127.0.0.1)"
            Log.d(TAG, "Connected to Windows PC via USB Cable (TCP 127.0.0.1:$targetPort)")
        } catch (e: Exception) {
            Log.w(TAG, "TCP connection to 127.0.0.1 failed: ${e.message}")
        }
    }

    private fun startTcpReceiver(socket: Socket) {
        tcpReceiverThread?.interrupt()
        tcpReceiverThread = Thread {
            try {
                val input = socket.getInputStream()
                val header = ByteArray(3)
                while (!socket.isClosed && !Thread.currentThread().isInterrupted) {
                    var read = 0
                    while (read < 3) {
                        val count = input.read(header, read, 3 - read)
                        if (count < 0) return@Thread
                        read += count
                    }
                    if (header[0] == PKT_RUMBLE) {
                        val large = header[1].toInt() and 0xFF
                        val small = header[2].toInt() and 0xFF
                        onRumbleReceived?.invoke(large, small)
                    }
                }
            } catch (_: Exception) {}
        }.apply {
            isDaemon = true
            name = "TrackPad-TcpReceiver"
            start()
        }
    }

    private fun connectUdp() {
        try {
            val sock = DatagramSocket().apply {
                sendBufferSize = 65536
            }
            udpSocket = sock
            resolvedAddress = InetAddress.getByName(targetHost)
            startUdpReceiver(sock)
            Log.d(TAG, "Configured UDP socket to $targetHost:$targetPort")
        } catch (e: Exception) {
            Log.e(TAG, "UDP address resolution failed: ${e.message}")
        }
    }

    private fun startUdpReceiver(socket: DatagramSocket) {
        udpReceiverThread?.interrupt()
        udpReceiverThread = Thread {
            val recvBuf = ByteArray(32)
            val packet = DatagramPacket(recvBuf, recvBuf.size)
            try {
                while (!socket.isClosed && !Thread.currentThread().isInterrupted) {
                    socket.receive(packet)
                    if (packet.length >= 3 && recvBuf[0] == PKT_RUMBLE) {
                        val large = recvBuf[1].toInt() and 0xFF
                        val small = recvBuf[2].toInt() and 0xFF
                        onRumbleReceived?.invoke(large, small)
                    }
                }
            } catch (_: Exception) {}
        }.apply {
            isDaemon = true
            name = "TrackPad-UdpReceiver"
            start()
        }
    }

    private fun ensureConnected() {
        if (transportMode == TransportMode.USB_TCP) {
            if (tcpSocket == null || tcpSocket?.isClosed == true || tcpOutputStream == null) {
                connectTcp()
            }
        } else {
            if (udpSocket == null || udpSocket?.isClosed == true || resolvedAddress == null) {
                connectUdp()
            }
        }
    }

    fun sendMove(buttons: Byte, dx: Int, dy: Int) {
        executor.execute {
            ensureConnected()
            synchronized(buffer) {
                byteBuffer.clear()
                byteBuffer.put(PKT_MOVE)
                byteBuffer.put(buttons)
                byteBuffer.putShort(dx.coerceIn(-32767, 32767).toShort())
                byteBuffer.putShort(dy.coerceIn(-32767, 32767).toShort())
                dispatchPayload(6)
            }
        }
    }

    fun sendWheel(vWheel: Int, hWheel: Int) {
        executor.execute {
            ensureConnected()
            synchronized(buffer) {
                byteBuffer.clear()
                byteBuffer.put(PKT_WHEEL)
                byteBuffer.putShort(vWheel.coerceIn(-32767, 32767).toShort())
                byteBuffer.putShort(hWheel.coerceIn(-32767, 32767).toShort())
                dispatchPayload(5)
            }
        }
    }

    fun sendClick(button: Byte, isDown: Boolean) {
        executor.execute {
            ensureConnected()
            synchronized(buffer) {
                byteBuffer.clear()
                byteBuffer.put(PKT_CLICK)
                byteBuffer.put(button)
                byteBuffer.put(if (isDown) 1.toByte() else 0.toByte())
                dispatchPayload(3)
            }
        }
    }

    fun sendShortcut(shortcutId: Byte, extra: Int = 0) {
        executor.execute {
            ensureConnected()
            synchronized(buffer) {
                byteBuffer.clear()
                byteBuffer.put(PKT_SHORTCUT)
                byteBuffer.put(shortcutId)
                byteBuffer.putShort(extra.toShort())
                dispatchPayload(4)
            }
        }
    }

    fun sendMicToggle() {
        sendShortcut(SHORTCUT_MIC_TOGGLE)
    }

    fun sendAltTabStart() {
        sendShortcut(SHORTCUT_ALTTAB_START)
    }

    fun sendAltTabStep(forward: Boolean) {
        sendShortcut(SHORTCUT_ALTTAB_STEP, if (forward) 1 else -1)
    }

    fun sendAltTabEnd() {
        sendShortcut(SHORTCUT_ALTTAB_END)
    }

    fun sendKey(vkCode: Int, modifiers: Int = 0) {
        executor.execute {
            ensureConnected()
            synchronized(buffer) {
                byteBuffer.clear()
                byteBuffer.put(PKT_KEY)
                byteBuffer.put(modifiers.toByte())
                byteBuffer.putShort(vkCode.toShort())
                dispatchPayload(4)
            }
        }
    }

    fun sendText(text: String) {
        if (text.isEmpty()) return
        executor.execute {
            ensureConnected()
            try {
                val bytes = text.toByteArray(Charsets.UTF_8)
                val totalLen = 3 + bytes.size
                val packetBuf = ByteArray(totalLen)
                val buf = ByteBuffer.wrap(packetBuf)
                buf.put(PKT_TEXT)
                buf.putShort(bytes.size.toShort())
                buf.put(bytes)

                if (transportMode == TransportMode.USB_TCP) {
                    val out = tcpOutputStream
                    if (out != null) {
                        out.write(packetBuf, 0, totalLen)
                        out.flush()
                    }
                } else {
                    val sock = udpSocket
                    val addr = resolvedAddress
                    if (sock != null && addr != null) {
                        val pkt = DatagramPacket(packetBuf, totalLen, addr, targetPort)
                        sock.send(pkt)
                    }
                }
            } catch (e: Exception) {
                closeSockets()
            }
        }
    }

    fun sendStylus(
        normX: Int,
        normY: Int,
        pressure: Int,
        isDown: Boolean,
        isBarrel: Boolean = false,
        isAbsolute: Boolean = true
    ) {
        executor.execute {
            ensureConnected()
            synchronized(buffer) {
                byteBuffer.clear()
                byteBuffer.put(PKT_STYLUS)
                byteBuffer.putShort(normX.toShort())
                byteBuffer.putShort(normY.toShort())
                byteBuffer.putShort(pressure.toShort())
                var flags = 0
                if (isDown) flags = flags or 0x01
                if (isBarrel) flags = flags or 0x02
                if (isAbsolute) flags = flags or 0x08
                byteBuffer.put(flags.toByte())
                dispatchPayload(8)
            }
        }
    }

    fun sendGamepad(stickX: Float, stickY: Float, throttle: Float, brake: Float, buttons: Int) {
        executor.execute {
            ensureConnected()
            synchronized(buffer) {
                byteBuffer.clear()
                byteBuffer.put(PKT_GAMEPAD)
                val clampedX = (stickX.coerceIn(-1.0f, 1.0f) * 32767f).toInt().toShort()
                val clampedY = (stickY.coerceIn(-1.0f, 1.0f) * 32767f).toInt().toShort()
                val clampedThrottle = (throttle.coerceIn(0.0f, 1.0f) * 255f).toInt().toByte()
                val clampedBrake = (brake.coerceIn(0.0f, 1.0f) * 255f).toInt().toByte()
                byteBuffer.putShort(clampedX)
                byteBuffer.putShort(clampedY)
                byteBuffer.put(clampedThrottle)
                byteBuffer.put(clampedBrake)
                byteBuffer.putShort(buttons.toShort())
                dispatchPayload(9)
            }
        }
    }

    fun sendGamepad(steering: Float, throttle: Float, brake: Float, buttons: Int) {
        sendGamepad(stickX = steering, stickY = 0f, throttle = throttle, brake = brake, buttons = buttons)
    }

    private fun dispatchPayload(length: Int) {
        try {
            if (transportMode == TransportMode.USB_TCP) {
                val out = tcpOutputStream
                if (out != null) {
                    out.write(buffer, 0, length)
                    out.flush()
                }
            } else {
                val sock = udpSocket
                val addr = resolvedAddress
                if (sock != null && addr != null) {
                    udpPacket.address = addr
                    udpPacket.port = targetPort
                    udpPacket.length = length
                    sock.send(udpPacket)
                }
            }
        } catch (e: Exception) {
            closeSockets()
        }
    }

    private fun closeSockets() {
        try {
            tcpReceiverThread?.interrupt()
        } catch (_: Exception) {}
        tcpReceiverThread = null

        try {
            udpReceiverThread?.interrupt()
        } catch (_: Exception) {}
        udpReceiverThread = null

        try {
            tcpOutputStream?.close()
            tcpSocket?.close()
        } catch (_: Exception) {}
        tcpOutputStream = null
        tcpSocket = null

        try {
            udpSocket?.close()
        } catch (_: Exception) {}
        udpSocket = null
    }

    fun close() {
        wifiLock?.let {
            if (it.isHeld) it.release()
        }
        multicastLock?.let {
            if (it.isHeld) it.release()
        }
        executor.execute {
            closeSockets()
        }
    }
}
