package com.yuvaranjan.trackpad.network

import android.content.Context
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Base64
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.nio.ByteBuffer
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class TransportMode {
    WIFI_UDP,
    USB_TCP
}

class NetworkStreamManager(private var appContext: Context? = null) {

    companion object {
        private const val TAG = "NetworkStreamManager"
        const val DEFAULT_PORT = 8989
        const val USB_HOST = "127.0.0.1"

        private const val PREFS_NAME = "trackpad_network_prefs"
        private const val KEY_SAVED_IP = "saved_wifi_ip"
        private const val KEY_SAVED_HOST = "saved_wifi_host"

        const val PKT_MOVE: Byte = 1
        const val PKT_WHEEL: Byte = 2
        const val PKT_CLICK: Byte = 3
        const val PKT_SHORTCUT: Byte = 4
        const val PKT_STYLUS: Byte = 5
        const val PKT_KEY: Byte = 7
        const val PKT_TEXT: Byte = 8
        const val PKT_GAMEPAD: Byte = 9
        const val PKT_RUMBLE: Byte = 10
        const val PKT_MEDIA_CMD: Byte = 11
        const val PKT_RPC: Byte = 12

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
        private const val BEACON_PREFIX = "TRACKPAD_BEACON:"
    }

    var transportMode: TransportMode = TransportMode.WIFI_UDP
        private set

    var targetHost: String = ""
    var targetPort: Int = DEFAULT_PORT

    private val _serverHostName = MutableStateFlow<String?>("Searching for PC...")
    val serverHostName: StateFlow<String?> = _serverHostName.asStateFlow()

    private val _discoveredHost = MutableStateFlow<String?>(null)
    val discoveredHost: StateFlow<String?> = _discoveredHost.asStateFlow()

    private val _discoveredIp = MutableStateFlow<String?>(null)
    val discoveredIp: StateFlow<String?> = _discoveredIp.asStateFlow()

    private val _isDiscovered = MutableStateFlow(false)
    val isDiscovered: StateFlow<Boolean> = _isDiscovered.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val isDiscoveringActive = AtomicBoolean(false)

    // UDP resources (for Wi-Fi)
    private var udpSocket: DatagramSocket? = null
    private var resolvedAddress: InetAddress? = null

    // TCP resources (for USB ADB reverse)
    private var tcpSocket: Socket? = null
    private var tcpOutputStream: OutputStream? = null

    // Secondary Control TCP resources (for Wi-Fi RPC: Windows Dashboard & Media State)
    private var controlTcpSocket: Socket? = null
    private var controlTcpOutputStream: OutputStream? = null
    private var controlReceiverThread: Thread? = null
    private val tcpWriteLock = Any()

    private val _openWindows = MutableStateFlow<List<RemoteWindowInfo>>(emptyList())
    val openWindows: StateFlow<List<RemoteWindowInfo>> = _openWindows.asStateFlow()

    private val iconCache = LruCache<String, ImageBitmap>(96)
    private val requestedIcons = Collections.synchronizedSet(mutableSetOf<String>())
    private val _windowIcons = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val windowIcons: StateFlow<Map<String, ImageBitmap>> = _windowIcons.asStateFlow()

    private val _mediaState = MutableStateFlow(RemoteMediaState())
    val mediaState: StateFlow<RemoteMediaState> = _mediaState.asStateFlow()

    private val _isControlConnected = MutableStateFlow(false)
    val isControlConnected: StateFlow<Boolean> = _isControlConnected.asStateFlow()

    private var wifiLock: WifiManager.WifiLock? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    var onRumbleReceived: ((largeMotor: Int, smallMotor: Int) -> Unit)? = null
    private var udpReceiverThread: Thread? = null
    private var tcpReceiverThread: Thread? = null

    private val executor = Executors.newSingleThreadExecutor()
    private val rpcExecutor = Executors.newSingleThreadExecutor()
    private val discoveryExecutor = Executors.newSingleThreadExecutor()

    // Pre-allocated buffers to prevent GC during 240Hz streaming
    private val buffer = ByteArray(32)
    private val byteBuffer = ByteBuffer.wrap(buffer)
    private val udpPacket = DatagramPacket(buffer, buffer.size)

    init {
        appContext?.let { attachContext(it) }
    }

    fun attachContext(context: Context) {
        val appCtx = context.applicationContext
        this.appContext = appCtx
        loadSavedPreferences()
        acquireWifiLocks(appCtx)
        registerNetworkCallback(appCtx)
        startAutoDiscovery()
    }

    private fun loadSavedPreferences() {
        val ctx = appContext ?: return
        try {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedIp = prefs.getString(KEY_SAVED_IP, null)
            val savedHost = prefs.getString(KEY_SAVED_HOST, null)
            if (!savedIp.isNullOrBlank()) {
                _discoveredIp.value = savedIp
                _discoveredHost.value = savedHost
                if (transportMode == TransportMode.WIFI_UDP) {
                    targetHost = savedIp
                    _serverHostName.value = "${savedHost ?: "PC"} ($savedIp)"
                    _isDiscovered.value = true
                    reconnect()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error loading saved network preferences: ${e.message}")
        }
    }

    private fun persistDiscovered(ip: String, host: String) {
        val ctx = appContext ?: return
        try {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_SAVED_IP, ip)
                .putString(KEY_SAVED_HOST, host)
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Error persisting discovered host: ${e.message}")
        }
    }

    private fun registerNetworkCallback(context: Context) {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()

            networkCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    Log.d(TAG, "Wi-Fi network connected. Triggering auto-discovery...")
                    startAutoDiscovery()
                }

                override fun onLost(network: Network) {
                    Log.d(TAG, "Wi-Fi network disconnected.")
                }
            }
            cm.registerNetworkCallback(request, networkCallback!!)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register network callback: ${e.message}")
        }
    }

    fun acquireWifiLocks(context: Context) {
        try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifiLock == null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    wifiLock = wifiManager?.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "TrackPad:WifiLowLatencyLock")
                } else {
                    @Suppress("DEPRECATION")
                    wifiLock = wifiManager?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "TrackPad:WifiHighPerfLock")
                }
                wifiLock?.setReferenceCounted(false)
                wifiLock?.acquire()
            }

            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("TrackPad:MulticastLock")
                multicastLock?.setReferenceCounted(false)
                multicastLock?.acquire()
            }
            Log.d(TAG, "Low-latency Wi-Fi and multicast locks active")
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
                targetHost = ""
                _serverHostName.value = "Searching for PC..."
                startAutoDiscovery()
            }
        }
    }

    fun setManualWifiIp(ip: String, port: Int = DEFAULT_PORT) {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank()) return
        targetHost = cleanIp
        targetPort = port
        _discoveredIp.value = cleanIp
        _serverHostName.value = "Wi-Fi ($cleanIp)"
        _isDiscovered.value = true
        persistDiscovered(cleanIp, "PC")
        transportMode = TransportMode.WIFI_UDP
        reconnect()
    }

    private fun getBroadcastAddresses(): List<InetAddress> {
        val list = mutableListOf<InetAddress>()
        try {
            list.add(InetAddress.getByName("255.255.255.255"))
            val interfaces = NetworkInterface.getNetworkInterfaces()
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

    private fun getLocalWifiIp(): String? {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (iface.isLoopback || !iface.isUp) continue
                for (addr in iface.inetAddresses) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val host = addr.hostAddress ?: continue
                        if (!host.startsWith("127.")) {
                            return host
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun sweepSubnet(discSocket: DatagramSocket, pingData: ByteArray, localIp: String) {
        try {
            val dotIndex = localIp.lastIndexOf('.')
            if (dotIndex <= 0) return
            val prefix = localIp.substring(0, dotIndex + 1)
            val localNum = localIp.substring(dotIndex + 1).toIntOrNull() ?: -1

            // Sweep /24 subnet addresses 1..254 to bypass router AP broadcast filtering
            for (i in 1..254) {
                if (i == localNum) continue
                try {
                    val targetAddr = InetAddress.getByName("$prefix$i")
                    val packet = DatagramPacket(pingData, pingData.size, targetAddr, DEFAULT_PORT)
                    discSocket.send(packet)
                } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            Log.w(TAG, "Subnet sweep encountered error: ${e.message}")
        }
    }

    fun startAutoDiscovery() {
        if (isDiscoveringActive.getAndSet(true)) {
            return
        }

        _isScanning.value = true
        if (transportMode == TransportMode.WIFI_UDP && !_isDiscovered.value) {
            _serverHostName.value = "Searching for PC..."
        }

        discoveryExecutor.execute {
            var discSocket: DatagramSocket? = null
            try {
                discSocket = DatagramSocket().apply {
                    broadcast = true
                    soTimeout = 1200
                }

                val pingData = DISCOVER_REQ.toByteArray(Charsets.UTF_8)
                val recvBuf = ByteArray(256)
                val respPacket = DatagramPacket(recvBuf, recvBuf.size)

                var found = false
                // Multi-round discovery cycle (Broadcast + Subnet Sweep + Beacon Listen)
                for (round in 1..5) {
                    if (!isDiscoveringActive.get()) break

                    // 1. Send broadcast pings
                    val broadcastAddrs = getBroadcastAddresses()
                    for (bAddr in broadcastAddrs) {
                        try {
                            val pingPacket = DatagramPacket(pingData, pingData.size, bAddr, DEFAULT_PORT)
                            discSocket.send(pingPacket)
                        } catch (_: Exception) {}
                    }

                    // 2. Perform unicast subnet sweep (crucial for routers that block UDP broadcasts)
                    val localIp = getLocalWifiIp()
                    if (localIp != null) {
                        sweepSubnet(discSocket, pingData, localIp)
                    }

                    // 3. Listen for responses (OFFER or BEACON)
                    val roundDeadline = System.currentTimeMillis() + 1500L
                    while (System.currentTimeMillis() < roundDeadline) {
                        try {
                            discSocket.receive(respPacket)
                            val msg = String(respPacket.data, 0, respPacket.length, Charsets.UTF_8).trim()
                            if (msg.startsWith(DISCOVER_ACK_PREFIX) || msg.startsWith(BEACON_PREFIX)) {
                                val hostName = when {
                                    msg.startsWith(DISCOVER_ACK_PREFIX) -> msg.substringAfter(DISCOVER_ACK_PREFIX).trim()
                                    msg.startsWith(BEACON_PREFIX) -> msg.substringAfter(BEACON_PREFIX).substringBefore(":").trim()
                                    else -> "PC"
                                }
                                val pcIp = respPacket.address.hostAddress ?: ""
                                if (pcIp.isNotBlank() && !pcIp.startsWith("127.")) {
                                    Log.d(TAG, "Auto-discovered PC: $hostName at $pcIp (Round $round)")
                                    _discoveredHost.value = hostName
                                    _discoveredIp.value = pcIp
                                    _isDiscovered.value = true
                                    persistDiscovered(pcIp, hostName)

                                    if (transportMode == TransportMode.WIFI_UDP) {
                                        targetHost = pcIp
                                        resolvedAddress = respPacket.address
                                        _serverHostName.value = "$hostName ($pcIp)"
                                        reconnect()
                                    }
                                    found = true
                                    break
                                }
                            }
                        } catch (_: Exception) {
                            // Socket timeout on receive, advance deadline check
                            break
                        }
                    }

                    if (found) break
                    Thread.sleep(800)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Auto-discovery failed: ${e.message}")
            } finally {
                try {
                    discSocket?.close()
                } catch (_: Exception) {}
                isDiscoveringActive.set(false)
                _isScanning.value = false
                if (transportMode == TransportMode.WIFI_UDP && !_isDiscovered.value) {
                    _serverHostName.value = "PC Not Found (Tap Rescan)"
                }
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
                readTcpStreamLoop(socket, isControlChannel = false)
            } catch (_: Exception) {
            } finally {
                _isControlConnected.value = false
            }
        }.apply {
            isDaemon = true
            name = "TrackPad-TcpReceiver"
            start()
        }
    }

    private fun readTcpStreamLoop(socket: Socket, isControlChannel: Boolean) {
        val input = socket.getInputStream()
        while (!socket.isClosed && !Thread.currentThread().isInterrupted) {
            val typeByte = input.read()
            if (typeByte < 0) return
            when (typeByte.toByte()) {
                PKT_RUMBLE -> {
                    val payload = readExact(input, 2) ?: return
                    val large = payload[0].toInt() and 0xFF
                    val small = payload[1].toInt() and 0xFF
                    onRumbleReceived?.invoke(large, small)
                }
                PKT_RPC -> {
                    val lenBytes = readExact(input, 4) ?: return
                    val len = ByteBuffer.wrap(lenBytes).int
                    if (len <= 0 || len > 2_000_000) return
                    val jsonBytes = readExact(input, len) ?: return
                    handleRpcReply(String(jsonBytes, Charsets.UTF_8))
                }
            }
        }
    }

    private fun readExact(input: InputStream, count: Int): ByteArray? {
        val buf = ByteArray(count)
        var read = 0
        while (read < count) {
            val n = input.read(buf, read, count - read)
            if (n < 0) return null
            read += n
        }
        return buf
    }

    private fun handleRpcReply(jsonStr: String) {
        try {
            val obj = JSONObject(jsonStr)
            when (obj.optString("type")) {
                "windows_list" -> {
                    val arr = obj.optJSONArray("windows") ?: return
                    val list = ArrayList<RemoteWindowInfo>(arr.length())
                    for (i in 0 until arr.length()) {
                        val w = arr.getJSONObject(i)
                        list.add(
                            RemoteWindowInfo(
                                hwnd = w.optLong("hwnd", 0L),
                                title = w.optString("title", ""),
                                app = w.optString("app", ""),
                                iconKey = w.optString("iconKey", ""),
                                isActive = w.optBoolean("active", false),
                                isMinimized = w.optBoolean("minimized", false)
                            )
                        )
                    }
                    _openWindows.value = list
                }
                "icon_data" -> {
                    val key = obj.optString("key", "")
                    val b64 = obj.optString("pngBase64", "")
                    requestedIcons.remove(key)
                    if (key.isNotBlank() && b64.isNotBlank()) {
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bmp != null) {
                            val imgBmp = bmp.asImageBitmap()
                            synchronized(iconCache) {
                                iconCache.put(key, imgBmp)
                            }
                            _windowIcons.value = _windowIcons.value + (key to imgBmp)
                        }
                    }
                }
                "media_state" -> {
                    val vol = if (obj.isNull("volume")) null else obj.optInt("volume")
                    _mediaState.value = RemoteMediaState(
                        title = obj.optString("title", ""),
                        artist = obj.optString("artist", ""),
                        app = obj.optString("app", ""),
                        isPlaying = obj.optBoolean("playing", false),
                        volume = vol,
                        isMuted = obj.optBoolean("muted", false)
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "RPC parse error: ${e.message}")
        }
    }

    private fun ensureControlConnected(): OutputStream? {
        if (transportMode == TransportMode.USB_TCP) {
            if (tcpSocket == null || tcpSocket?.isClosed == true || tcpOutputStream == null) {
                connectTcp()
            }
            val out = tcpOutputStream
            _isControlConnected.value = out != null
            return out
        }

        val host = targetHost
        if (host.isBlank()) {
            _isControlConnected.value = false
            return null
        }

        val existing = controlTcpSocket
        val existingOut = controlTcpOutputStream
        if (existing != null && !existing.isClosed && existingOut != null) {
            _isControlConnected.value = true
            return existingOut
        }

        return try {
            val sock = Socket()
            sock.connect(InetSocketAddress(host, targetPort), 1500)
            sock.tcpNoDelay = true
            val out = sock.getOutputStream()
            controlTcpSocket = sock
            controlTcpOutputStream = out
            _isControlConnected.value = true
            controlReceiverThread?.interrupt()
            controlReceiverThread = Thread {
                try {
                    readTcpStreamLoop(sock, isControlChannel = true)
                } catch (_: Exception) {
                } finally {
                    _isControlConnected.value = false
                    requestedIcons.clear()
                    try { sock.close() } catch (_: Exception) {}
                }
            }.apply {
                isDaemon = true
                name = "TrackPad-ControlTcpReceiver"
                start()
            }
            out
        } catch (e: Exception) {
            _isControlConnected.value = false
            null
        }
    }

    private fun sendRpc(payload: JSONObject) {
        rpcExecutor.execute {
            val out = ensureControlConnected() ?: return@execute
            try {
                val raw = payload.toString().toByteArray(Charsets.UTF_8)
                val pkt = ByteBuffer.allocate(5 + raw.size)
                    .put(PKT_RPC)
                    .putInt(raw.size)
                    .put(raw)
                    .array()
                synchronized(tcpWriteLock) {
                    out.write(pkt)
                    out.flush()
                }
            } catch (e: Exception) {
                _isControlConnected.value = false
                try { controlTcpSocket?.close() } catch (_: Exception) {}
                controlTcpSocket = null
                controlTcpOutputStream = null
            }
        }
    }

    fun sendMediaCommand(cmd: Byte, value: Byte = 0) {
        executor.execute {
            ensureConnected()
            synchronized(buffer) {
                byteBuffer.clear()
                byteBuffer.put(PKT_MEDIA_CMD)
                byteBuffer.put(cmd)
                byteBuffer.put(value)
                dispatchPayload(3)
            }
        }
    }

    fun requestWindowsList() {
        sendRpc(JSONObject().put("type", "list_windows"))
    }

    fun requestWindowIcon(key: String) {
        if (key.isBlank()) return
        synchronized(iconCache) {
            if (iconCache.get(key) != null) return
        }
        if (!requestedIcons.add(key)) return
        sendRpc(JSONObject().put("type", "get_icon").put("key", key))
    }

    fun sendWindowAction(hwnd: Long, action: String) {
        sendRpc(
            JSONObject()
                .put("type", "window_action")
                .put("hwnd", hwnd)
                .put("action", action)
        )
    }

    fun requestMediaState() {
        sendRpc(JSONObject().put("type", "get_media_state"))
    }

    fun setSystemVolume(level: Int) {
        sendRpc(JSONObject().put("type", "set_volume").put("level", level.coerceIn(0, 100)))
    }

    fun toggleSystemMute() {
        sendRpc(JSONObject().put("type", "toggle_mute"))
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
            controlReceiverThread?.interrupt()
        } catch (_: Exception) {}
        controlReceiverThread = null

        try {
            controlTcpOutputStream?.close()
            controlTcpSocket?.close()
        } catch (_: Exception) {}
        controlTcpOutputStream = null
        controlTcpSocket = null
        _isControlConnected.value = false
        requestedIcons.clear()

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
        isDiscoveringActive.set(false)
        try {
            val cm = appContext?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            networkCallback?.let { cm?.unregisterNetworkCallback(it) }
        } catch (_: Exception) {}
        networkCallback = null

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
