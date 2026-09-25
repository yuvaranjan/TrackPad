package com.yuvaranjan.trackpad

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.yuvaranjan.trackpad.hid.BluetoothHidService
import com.yuvaranjan.trackpad.input.CentroidGestureEngine
import com.yuvaranjan.trackpad.input.GyroSteeringEngine
import com.yuvaranjan.trackpad.input.HapticHelper
import com.yuvaranjan.trackpad.input.RemoteType
import com.yuvaranjan.trackpad.network.NetworkStreamManager
import com.yuvaranjan.trackpad.ui.GamepadControllerScreen
import com.yuvaranjan.trackpad.ui.RemoteSettingsSheet
import com.yuvaranjan.trackpad.ui.SteeringWheelScreen
import com.yuvaranjan.trackpad.ui.TrackpadSlate
import com.yuvaranjan.trackpad.ui.theme.TrackPadTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val networkManager = NetworkStreamManager()
    private var hidService: BluetoothHidService? by mutableStateOf(null)
    private var gestureEngine: CentroidGestureEngine? by mutableStateOf(null)
    private var steeringEngine: GyroSteeringEngine? by mutableStateOf(null)
    private var hasPermissions by mutableStateOf(false)
    private var currentRemoteType by mutableStateOf(RemoteType.TRACKPAD)
    private var isSettingsVisible by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.entries.all { it.value }
        hasPermissions = allGranted
        if (allGranted) {
            bindAndStartService()
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as BluetoothHidService.LocalBinder
            val boundService = binder.getService()
            hidService = boundService
            gestureEngine = CentroidGestureEngine(
                context = this@MainActivity,
                hidManager = boundService.hidManager,
                networkManager = networkManager,
                scope = lifecycleScope
            )
            steeringEngine = GyroSteeringEngine(
                context = this@MainActivity,
                hidManager = boundService.hidManager,
                networkManager = networkManager,
                scope = lifecycleScope
            )
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            hidService = null
            gestureEngine = null
            steeringEngine?.stop()
            steeringEngine = null
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep screen on while trackpad is active
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Enable immersive full-screen mode to hide status & navigation bars
        setupImmersiveFullscreen()

        // Acquire Android low-latency Wi-Fi and multicast locks for zero-jitter wireless streaming
        networkManager.acquireWifiLocks(this)

        val vibrator = HapticHelper.getVibrator(this)
        networkManager.onRumbleReceived = { largeMotor, smallMotor ->
            val intensity = maxOf(largeMotor, smallMotor)
            if (intensity > 0) {
                val durationMs = (intensity * 120L / 255L).coerceIn(30L, 140L)
                HapticHelper.rumble(vibrator, durationMs = durationMs)
            }
        }

        checkAndRequestPermissions()

        setContent {
            TrackPadTheme {
                val service = hidService
                val engine = gestureEngine
                val sEngine = steeringEngine

                if (hasPermissions && service != null && engine != null && sEngine != null) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    val scope = rememberCoroutineScope()

                    Box(modifier = Modifier.fillMaxSize()) {
                        when (currentRemoteType) {
                            RemoteType.TRACKPAD -> {
                                TrackpadSlate(
                                    hidManager = service.hidManager,
                                    gestureEngine = engine,
                                    onOpenSettings = { isSettingsVisible = true }
                                )
                            }
                            RemoteType.STEERING_WHEEL -> {
                                SteeringWheelScreen(
                                    steeringEngine = sEngine,
                                    onOpenSettings = { isSettingsVisible = true }
                                )
                            }
                            RemoteType.GAMEPAD -> {
                                GamepadControllerScreen(
                                    hidManager = service.hidManager,
                                    networkManager = networkManager,
                                    onOpenSettings = { isSettingsVisible = true }
                                )
                            }
                        }

                        if (isSettingsVisible) {
                            val connectionStatus by service.hidManager.connectionStatus.collectAsState()
                            val hostDeviceName by service.hidManager.hostDeviceName.collectAsState()
                            val serverHostName by engine.networkManager.serverHostName.collectAsState()
                            val isDiscovered by engine.networkManager.isDiscovered.collectAsState()

                            ModalBottomSheet(
                                onDismissRequest = { isSettingsVisible = false },
                                sheetState = sheetState,
                                containerColor = Color(0xFF101012),
                                contentColor = Color.White
                            ) {
                                RemoteSettingsSheet(
                                    connectionStatus = connectionStatus,
                                    btHostName = hostDeviceName,
                                    serverHostName = serverHostName,
                                    isDiscovered = isDiscovered,
                                    gestureEngine = engine,
                                    steeringEngine = sEngine,
                                    currentRemoteType = currentRemoteType,
                                    onRemoteTypeChange = { newType ->
                                        setRemoteType(newType)
                                    },
                                    currentTransportMode = engine.mode,
                                    onTransportModeChange = { newMode ->
                                        engine.mode = newMode
                                    },
                                    onClose = {
                                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                                            if (!sheetState.isVisible) {
                                                isSettingsVisible = false
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                } else if (!hasPermissions) {
                    PermissionRequestScreen(
                        onRequestPermissions = { checkAndRequestPermissions() }
                    )
                } else {
                    // Minimalist OLED loading state
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Initializing Trackpad Engine...",
                            color = Color(0xFF555555),
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }

    private fun setRemoteType(newType: RemoteType) {
        currentRemoteType = newType
        requestedOrientation = when (newType) {
            RemoteType.TRACKPAD -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            RemoteType.STEERING_WHEEL, RemoteType.GAMEPAD -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun setupImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun checkAndRequestPermissions() {
        val requiredPermissions = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            requiredPermissions.add(Manifest.permission.BLUETOOTH_CONNECT)
            requiredPermissions.add(Manifest.permission.BLUETOOTH_ADVERTISE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requiredPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val allGranted = requiredPermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

        hasPermissions = allGranted
        if (allGranted) {
            bindAndStartService()
        } else {
            permissionLauncher.launch(requiredPermissions.toTypedArray())
        }
    }

    private fun bindAndStartService() {
        val intent = Intent(this, BluetoothHidService::class.java)
        startForegroundService(intent)
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    override fun onDestroy() {
        steeringEngine?.stop()
        networkManager.close()
        if (hidService != null) {
            unbindService(serviceConnection)
        }
        super.onDestroy()
    }
}

@Composable
private fun PermissionRequestScreen(
    onRequestPermissions: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "OLED Trackpad",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "To turn your phone into a driverless Bluetooth trackpad, grant Bluetooth Connect and Advertise permissions.",
                fontSize = 14.sp,
                color = Color(0xFF8E8E93),
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
            Spacer(modifier = Modifier.height(32.dp))
            Button(
                onClick = onRequestPermissions,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF30D158)),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(
                    text = "Enable Bluetooth Trackpad",
                    color = Color.Black,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}