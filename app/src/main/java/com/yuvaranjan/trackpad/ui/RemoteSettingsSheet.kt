package com.yuvaranjan.trackpad.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvaranjan.trackpad.BuildConfig
import com.yuvaranjan.trackpad.hid.ConnectionStatus
import com.yuvaranjan.trackpad.input.CentroidGestureEngine
import com.yuvaranjan.trackpad.input.GyroSteeringEngine
import com.yuvaranjan.trackpad.input.PedalInputMode
import com.yuvaranjan.trackpad.input.RemoteType
import com.yuvaranjan.trackpad.input.TrackpadMode
import com.yuvaranjan.trackpad.update.AppUpdateManager
import com.yuvaranjan.trackpad.update.UpdateState
import kotlinx.coroutines.launch

@Composable
fun RemoteSettingsSheet(
    connectionStatus: ConnectionStatus,
    btHostName: String?,
    serverHostName: String?,
    isDiscovered: Boolean,
    gestureEngine: CentroidGestureEngine,
    steeringEngine: GyroSteeringEngine,
    currentRemoteType: RemoteType,
    onRemoteTypeChange: (RemoteType) -> Unit,
    currentTransportMode: TrackpadMode,
    onTransportModeChange: (TrackpadMode) -> Unit,
    updateManager: AppUpdateManager,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val updateState by updateManager.state.collectAsState()
    var haptics by remember { mutableStateOf(gestureEngine.hapticsEnabled) }
    var naturalScroll by remember { mutableStateOf(gestureEngine.naturalScroll) }
    var pointerSpeed by remember { mutableFloatStateOf(gestureEngine.pointerSensitivity) }
    var scrollSpeed by remember { mutableFloatStateOf(gestureEngine.scrollSensitivity) }
    var desktopSwitchEnabled by remember { mutableStateOf(gestureEngine.desktopSwitchGestureEnabled) }
    var altTabSensitivity by remember { mutableFloatStateOf(gestureEngine.altTabSensitivityDp) }
    
    val discoveredIp by gestureEngine.networkManager.discoveredIp.collectAsState()
    val isScanning by gestureEngine.networkManager.isScanning.collectAsState()
    val initialIp = remember {
        val currentTarget = gestureEngine.networkManager.targetHost
        if (currentTarget.isNotBlank() && currentTarget != "127.0.0.1") {
            currentTarget
        } else {
            gestureEngine.networkManager.discoveredIp.value ?: ""
        }
    }
    var manualIp by remember { mutableStateOf(initialIp) }

    androidx.compose.runtime.LaunchedEffect(discoveredIp) {
        if (!discoveredIp.isNullOrBlank() && manualIp.isBlank()) {
            manualIp = discoveredIp!!
        }
    }

    var edgeScrollEnabled by remember { mutableStateOf(gestureEngine.edgeScrollingEnabled) }

    // Steering wheel settings
    var steeringLock by remember { mutableFloatStateOf(steeringEngine.steeringLockDegrees) }
    var pedalMode by remember { mutableStateOf(steeringEngine.pedalMode) }
    var wheelHaptics by remember { mutableStateOf(steeringEngine.hapticsEnabled) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "TrackPad Hub",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                val statusText = when (currentTransportMode) {
                    TrackpadMode.WIFI -> "Wi-Fi: ${serverHostName ?: "Scanning..."}"
                    TrackpadMode.USB -> "USB Cable: 127.0.0.1:8989"
                    TrackpadMode.BLUETOOTH_HID -> when (connectionStatus) {
                        ConnectionStatus.CONNECTED -> "Bluetooth: ${btHostName ?: "PC"}"
                        ConnectionStatus.WAITING_FOR_HOST -> "Advertising Bluetooth..."
                        ConnectionStatus.DISCONNECTED -> "Bluetooth disconnected"
                    }
                }
                val statusColor = when (currentTransportMode) {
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

        // SECTION 1: REMOTE CONTROLLER PROFILE
        Text(
            text = "REMOTE PROFILE",
            color = Color(0xFF8E8E93),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp
        )
        Spacer(modifier = Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF19191C), RoundedCornerShape(14.dp))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RemoteType.values().forEach { type ->
                val isSelected = currentRemoteType == type
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) Color(0xFF2C2C34) else Color.Transparent)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) Color(0xFF0A84FF) else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onRemoteTypeChange(type) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = type.icon, fontSize = 20.sp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = type.title,
                                    color = if (isSelected) Color.White else Color(0xFFCCCCCC),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = type.description,
                                    color = Color(0xFF77777E),
                                    fontSize = 11.sp
                                )
                            }
                        }
                        if (isSelected) {
                            Text(text = "✓", color = Color(0xFF0A84FF), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION 2: TRANSPORT MODE
        Text(
            text = "CONNECTION TRANSPORT",
            color = Color(0xFF8E8E93),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF19191C), RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            val isWifi = currentTransportMode == TrackpadMode.WIFI
            Button(
                onClick = { onTransportModeChange(TrackpadMode.WIFI) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isWifi) Color(0xFF0A84FF) else Color.Transparent
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Wi-Fi",
                    color = if (isWifi) Color.White else Color(0xFF8E8E93),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            val isUsb = currentTransportMode == TrackpadMode.USB
            Button(
                onClick = { onTransportModeChange(TrackpadMode.USB) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isUsb) Color(0xFFFF9F0A) else Color.Transparent
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "USB Cable",
                    color = if (isUsb) Color.White else Color(0xFF8E8E93),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            val isBt = currentTransportMode == TrackpadMode.BLUETOOTH_HID
            Button(
                onClick = { onTransportModeChange(TrackpadMode.BLUETOOTH_HID) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isBt) Color(0xFF30D158) else Color.Transparent
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1.1f)
            ) {
                Text(
                    text = "Bluetooth",
                    color = if (isBt) Color.Black else Color(0xFF8E8E93),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // SECTION 3: STEERING WHEEL SPECIFIC SETTINGS
        if (currentRemoteType == RemoteType.STEERING_WHEEL) {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "STEERING WHEEL CONFIGURATION",
                color = Color(0xFF8E8E93),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF19191C), RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Steering Lock Range: 90° | 180° (Default) | 270°
                Column {
                    Text("Steering Lock Range: ${steeringLock.toInt()}°", color = Color.White, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(90f, 180f, 270f).forEach { angle ->
                            val isSelected = steeringLock == angle
                            Button(
                                onClick = {
                                    steeringLock = angle
                                    steeringEngine.steeringLockDegrees = angle
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSelected) Color(0xFF0A84FF) else Color(0xFF24242A)
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (angle == 180f) "180° (Def)" else "${angle.toInt()}°",
                                    fontSize = 12.sp,
                                    color = if (isSelected) Color.White else Color(0xFF8E8E93)
                                )
                            }
                        }
                    }
                }

                // Pedal Control Mode: Analog Slide vs Digital Tap
                Column {
                    Text("Pedal Input Mode", color = Color.White, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isAnalog = pedalMode == PedalInputMode.ANALOG_SLIDE
                        Button(
                            onClick = {
                                pedalMode = PedalInputMode.ANALOG_SLIDE
                                steeringEngine.pedalMode = PedalInputMode.ANALOG_SLIDE
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isAnalog) Color(0xFF30D158) else Color(0xFF24242A)
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Analog Slide",
                                color = if (isAnalog) Color.Black else Color(0xFF8E8E93),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        val isDigital = pedalMode == PedalInputMode.DIGITAL_TAP
                        Button(
                            onClick = {
                                pedalMode = PedalInputMode.DIGITAL_TAP
                                steeringEngine.pedalMode = PedalInputMode.DIGITAL_TAP
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDigital) Color(0xFF30D158) else Color(0xFF24242A)
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Digital Tap",
                                color = if (isDigital) Color.Black else Color(0xFF8E8E93),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Vibration Feedback Toggle (Center Snap & Shifts)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Vibration & Haptics", color = Color.White, fontSize = 14.sp)
                        Text("Haptic click at center 0° & gear shifts", color = Color(0xFF8E8E93), fontSize = 12.sp)
                    }
                    Switch(
                        checked = wheelHaptics,
                        onCheckedChange = {
                            wheelHaptics = it
                            steeringEngine.hapticsEnabled = it
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF30D158))
                    )
                }

                // Recenter Steering Wheel Button
                Button(
                    onClick = { steeringEngine.recenterWheel() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF24242C)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("⟳ Recenter Wheel Reference to 0°", color = Color(0xFF0A84FF), fontSize = 13.sp)
                }
            }
        }

        // SECTION 4: TRACKPAD SETTINGS (when in Trackpad mode)
        if (currentRemoteType == RemoteType.TRACKPAD) {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "TRACKPAD CONFIGURATION",
                color = Color(0xFF8E8E93),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF19191C), RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Pointer sensitivity slider
                Column {
                    Text("Pointer Speed: ${String.format("%.1f", pointerSpeed)}x", color = Color.White, fontSize = 14.sp)
                    Slider(
                        value = pointerSpeed,
                        onValueChange = {
                            pointerSpeed = it
                            gestureEngine.pointerSensitivity = it
                        },
                        valueRange = 0.5f..3.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF0A84FF),
                            activeTrackColor = Color(0xFF0A84FF)
                        )
                    )
                }

                // Scroll sensitivity slider
                Column {
                    Text("Scroll Speed: ${String.format("%.1f", scrollSpeed)}x", color = Color.White, fontSize = 14.sp)
                    Slider(
                        value = scrollSpeed,
                        onValueChange = {
                            scrollSpeed = it
                            gestureEngine.scrollSensitivity = it
                        },
                        valueRange = 0.5f..3.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF0A84FF),
                            activeTrackColor = Color(0xFF0A84FF)
                        )
                    )
                }

                // Natural scrolling toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Natural Scrolling", color = Color.White, fontSize = 14.sp)
                        Text("Content moves with finger", color = Color(0xFF8E8E93), fontSize = 12.sp)
                    }
                    Switch(
                        checked = naturalScroll,
                        onCheckedChange = {
                            naturalScroll = it
                            gestureEngine.naturalScroll = it
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF30D158))
                    )
                }

                // Haptic feedback toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Haptic Clicks", color = Color.White, fontSize = 14.sp)
                        Text("Vibration ticks on gestures & taps", color = Color(0xFF8E8E93), fontSize = 12.sp)
                    }
                    Switch(
                        checked = haptics,
                        onCheckedChange = {
                            haptics = it
                            gestureEngine.hapticsEnabled = it
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF30D158))
                    )
                }

                // Edge scrolling toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Edge Scroll Rail", color = Color.White, fontSize = 14.sp)
                        Text("Slide finger along screen edge to scroll", color = Color(0xFF8E8E93), fontSize = 12.sp)
                    }
                    Switch(
                        checked = edgeScrollEnabled,
                        onCheckedChange = {
                            edgeScrollEnabled = it
                            gestureEngine.edgeScrollingEnabled = it
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF30D158))
                    )
                }

                // S Pen Digitizer Toggle
                val isDigitizerActive by gestureEngine.isDigitizerActive.collectAsState()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("S Pen Digitizer Mode", color = Color.White, fontSize = 14.sp)
                        Text(
                            "Turn phone into a 1:1 graphics tablet with hover tracking, 4096 pressure levels, and palm rejection",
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
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF00E5FF))
                    )
                }

                // Alt-Tab Scrubber Travel Sensitivity Slider
                Column {
                    Text(
                        text = "Alt-Tab Scrubber Travel (${altTabSensitivity.toInt()} dp/window)",
                        color = Color.White,
                        fontSize = 14.sp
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
                            thumbColor = Color(0xFFFF9F0A),
                            activeTrackColor = Color(0xFFFF9F0A)
                        )
                    )
                }
            }
        }

        // SECTION 5: WI-FI MANUAL IP (when in Wi-Fi mode)
        if (currentTransportMode == TrackpadMode.WIFI) {
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "WI-FI SERVER ADDRESS",
                    color = Color(0xFF8E8E93),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp
                )
                Button(
                    onClick = { gestureEngine.networkManager.startAutoDiscovery() },
                    enabled = !isScanning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF24242A),
                        disabledContainerColor = Color(0xFF1E1E22)
                    ),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isScanning) "Searching..." else "⟳ Rescan",
                        color = if (isScanning) Color(0xFF8E8E93) else Color(0xFF0A84FF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF19191C), RoundedCornerShape(12.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(Color(0xFF121215), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (manualIp.isEmpty()) {
                        Text(
                            text = "Auto-discovering (or enter IP)",
                            color = Color(0xFF55555C),
                            fontSize = 13.sp
                        )
                    }
                    BasicTextField(
                        value = manualIp,
                        onValueChange = { manualIp = it },
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(Color(0xFF0A84FF)),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Button(
                    onClick = {
                        if (manualIp.isNotBlank()) {
                            gestureEngine.networkManager.setManualWifiIp(manualIp.trim())
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Connect", color = Color.White, fontSize = 13.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // APP UPDATES SECTION
        Text(
            text = "APP UPDATES",
            color = Color(0xFF8E8E93),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF19191C), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TrackPad v${BuildConfig.VERSION_NAME}",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                val statusLabel = when (val s = updateState) {
                    is UpdateState.Idle -> "Auto-updates from GitHub Releases"
                    is UpdateState.Checking -> "Checking GitHub Releases..."
                    is UpdateState.UpToDate -> "You're on the latest version"
                    is UpdateState.Available -> "Update available: v${s.release.versionName}"
                    is UpdateState.Downloading -> "Downloading ${(s.progress * 100).toInt()}%..."
                    is UpdateState.ReadyToInstall -> "v${s.release.versionName} ready to install"
                    is UpdateState.Error -> s.message
                }
                Text(
                    text = statusLabel,
                    color = if (updateState is UpdateState.Error) Color(0xFFFF453A) else Color(0xFF77777E),
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            val isBusy = updateState is UpdateState.Checking || updateState is UpdateState.Downloading
            Button(
                onClick = {
                    when (val s = updateState) {
                        is UpdateState.Available -> coroutineScope.launch {
                            updateManager.downloadAndInstall(context, s.release)
                        }
                        is UpdateState.ReadyToInstall -> updateManager.installApk(context, s.apkFile)
                        else -> coroutineScope.launch {
                            updateManager.checkForUpdate(silent = false)
                        }
                    }
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0A84FF),
                    disabledContainerColor = Color(0xFF24242A)
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                val btnText = when (updateState) {
                    is UpdateState.Checking -> "Checking..."
                    is UpdateState.Available -> "Update"
                    is UpdateState.Downloading -> "Downloading..."
                    is UpdateState.ReadyToInstall -> "Install"
                    else -> "Check"
                }
                Text(text = btnText, color = Color.White, fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}
