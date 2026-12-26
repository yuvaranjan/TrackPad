package com.yuvaranjan.trackpad.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import com.yuvaranjan.trackpad.ui.theme.OledTokens
import com.yuvaranjan.trackpad.update.AppUpdateManager
import com.yuvaranjan.trackpad.update.UpdateState
import kotlinx.coroutines.launch

@Composable
fun RemoteSettingsSheet(
    connectionStatus: ConnectionStatus,
    btHostName: String?,
    serverHostName: String?,
    gestureEngine: CentroidGestureEngine,
    steeringEngine: GyroSteeringEngine,
    currentRemoteType: RemoteType,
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
    var altTabSensitivity by remember { mutableFloatStateOf(gestureEngine.altTabSensitivityDp) }
    var edgeScrollEnabled by remember { mutableStateOf(gestureEngine.edgeScrollingEnabled) }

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

    LaunchedEffect(discoveredIp) {
        if (!discoveredIp.isNullOrBlank() && manualIp.isBlank()) {
            manualIp = discoveredIp!!
        }
    }

    var steeringLock by remember { mutableFloatStateOf(steeringEngine.steeringLockDegrees) }
    var pedalMode by remember { mutableStateOf(steeringEngine.pedalMode) }
    var wheelHaptics by remember { mutableStateOf(steeringEngine.hapticsEnabled) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 6.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Settings",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OledTokens.TextPrimary
                )
                val statusText = when (currentTransportMode) {
                    TrackpadMode.WIFI -> "Wi-Fi · ${serverHostName ?: "Scanning"}"
                    TrackpadMode.USB -> "USB · 127.0.0.1:8989"
                    TrackpadMode.BLUETOOTH_HID -> when (connectionStatus) {
                        ConnectionStatus.CONNECTED -> "Bluetooth · ${btHostName ?: "PC"}"
                        ConnectionStatus.WAITING_FOR_HOST -> "Bluetooth · Advertising"
                        ConnectionStatus.DISCONNECTED -> "Bluetooth · Disconnected"
                    }
                }
                val statusColor = when (currentTransportMode) {
                    TrackpadMode.WIFI -> OledTokens.Accent
                    TrackpadMode.USB -> OledTokens.Warning
                    TrackpadMode.BLUETOOTH_HID -> OledTokens.Success
                }
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    color = statusColor
                )
            }

            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = OledTokens.SurfacePressed),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(text = "Done", color = OledTokens.TextPrimary, fontSize = 13.sp)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // TRANSPORT
        SectionLabel("TRANSPORT")
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(OledTokens.SurfaceElevated, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TransportButton(
                label = "Wi-Fi",
                selected = currentTransportMode == TrackpadMode.WIFI,
                activeColor = OledTokens.Accent,
                modifier = Modifier.weight(1f),
                onClick = { onTransportModeChange(TrackpadMode.WIFI) }
            )
            TransportButton(
                label = "USB",
                selected = currentTransportMode == TrackpadMode.USB,
                activeColor = OledTokens.Warning,
                modifier = Modifier.weight(1f),
                onClick = { onTransportModeChange(TrackpadMode.USB) }
            )
            TransportButton(
                label = "Bluetooth",
                selected = currentTransportMode == TrackpadMode.BLUETOOTH_HID,
                activeColor = OledTokens.Success,
                activeTextColor = Color.Black,
                modifier = Modifier.weight(1f),
                onClick = { onTransportModeChange(TrackpadMode.BLUETOOTH_HID) }
            )
        }

        // STEERING WHEEL TUNING
        if (currentRemoteType == RemoteType.STEERING_WHEEL) {
            Spacer(modifier = Modifier.height(20.dp))
            SectionLabel("STEERING WHEEL")
            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OledTokens.SurfaceElevated, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column {
                    Text("Lock Range · ${steeringLock.toInt()}°", color = Color.White, fontSize = 13.sp)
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
                                    containerColor = if (isSelected) OledTokens.Accent else OledTokens.SurfacePressed
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "${angle.toInt()}°",
                                    fontSize = 12.sp,
                                    color = if (isSelected) Color.White else OledTokens.TextSecondary
                                )
                            }
                        }
                    }
                }

                Column {
                    Text("Pedals", color = Color.White, fontSize = 13.sp)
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
                                containerColor = if (isAnalog) OledTokens.Success else OledTokens.SurfacePressed
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Analog",
                                color = if (isAnalog) Color.Black else OledTokens.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        val isDigital = pedalMode == PedalInputMode.DIGITAL_TAP
                        Button(
                            onClick = {
                                pedalMode = PedalInputMode.DIGITAL_TAP
                                steeringEngine.pedalMode = PedalInputMode.DIGITAL_TAP
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDigital) OledTokens.Success else OledTokens.SurfacePressed
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Digital",
                                color = if (isDigital) Color.Black else OledTokens.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                SettingSwitchRow(
                    label = "Haptics",
                    checked = wheelHaptics,
                    onCheckedChange = {
                        wheelHaptics = it
                        steeringEngine.hapticsEnabled = it
                    }
                )

                Button(
                    onClick = { steeringEngine.recenterWheel() },
                    colors = ButtonDefaults.buttonColors(containerColor = OledTokens.SurfacePressed),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Recenter 0°", color = OledTokens.Accent, fontSize = 13.sp)
                }
            }
        }

        // TRACKPAD / SPEN TUNING
        if (currentRemoteType == RemoteType.TRACKPAD || currentRemoteType == RemoteType.SPEN) {
            Spacer(modifier = Modifier.height(20.dp))
            SectionLabel("TRACKPAD")
            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OledTokens.SurfaceElevated, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column {
                    Text(
                        "Pointer Speed · ${String.format("%.1f", pointerSpeed)}x",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = pointerSpeed,
                        onValueChange = {
                            pointerSpeed = it
                            gestureEngine.pointerSensitivity = it
                        },
                        valueRange = 0.5f..3.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = OledTokens.Accent,
                            activeTrackColor = OledTokens.Accent
                        )
                    )
                }

                Column {
                    Text(
                        "Scroll Speed · ${String.format("%.1f", scrollSpeed)}x",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = scrollSpeed,
                        onValueChange = {
                            scrollSpeed = it
                            gestureEngine.scrollSensitivity = it
                        },
                        valueRange = 0.5f..3.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = OledTokens.Accent,
                            activeTrackColor = OledTokens.Accent
                        )
                    )
                }

                SettingSwitchRow(
                    label = "Natural Scroll",
                    checked = naturalScroll,
                    onCheckedChange = {
                        naturalScroll = it
                        gestureEngine.naturalScroll = it
                    }
                )

                SettingSwitchRow(
                    label = "Haptics",
                    checked = haptics,
                    onCheckedChange = {
                        haptics = it
                        gestureEngine.hapticsEnabled = it
                    }
                )

                SettingSwitchRow(
                    label = "Edge Scroll",
                    checked = edgeScrollEnabled,
                    onCheckedChange = {
                        edgeScrollEnabled = it
                        gestureEngine.edgeScrollingEnabled = it
                    }
                )

                Column {
                    Text(
                        text = "Alt-Tab Step · ${altTabSensitivity.toInt()} dp",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = altTabSensitivity,
                        onValueChange = {
                            altTabSensitivity = it
                            gestureEngine.altTabSensitivityDp = it
                        },
                        valueRange = 16f..72f,
                        colors = SliderDefaults.colors(
                            thumbColor = OledTokens.Warning,
                            activeTrackColor = OledTokens.Warning
                        )
                    )
                }
            }
        }

        // WI-FI ADDRESS
        if (currentTransportMode == TrackpadMode.WIFI) {
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SectionLabel("WI-FI ADDRESS")
                Button(
                    onClick = { gestureEngine.networkManager.startAutoDiscovery() },
                    enabled = !isScanning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OledTokens.SurfacePressed,
                        disabledContainerColor = OledTokens.Surface
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isScanning) "Scanning..." else "Rescan",
                        color = if (isScanning) OledTokens.TextSecondary else OledTokens.Accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OledTokens.SurfaceElevated, RoundedCornerShape(12.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(OledTokens.Surface, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (manualIp.isEmpty()) {
                        Text(
                            text = "PC IP address",
                            color = OledTokens.TextMuted,
                            fontSize = 13.sp
                        )
                    }
                    BasicTextField(
                        value = manualIp,
                        onValueChange = { manualIp = it },
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(OledTokens.Accent),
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
                    colors = ButtonDefaults.buttonColors(containerColor = OledTokens.Accent),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Connect", color = Color.White, fontSize = 13.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // APP UPDATES
        SectionLabel("UPDATES")
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(OledTokens.SurfaceElevated, RoundedCornerShape(14.dp))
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
                    is UpdateState.Idle -> "GitHub Releases"
                    is UpdateState.Checking -> "Checking..."
                    is UpdateState.UpToDate -> "Up to date"
                    is UpdateState.Available -> "v${s.release.versionName} available"
                    is UpdateState.Downloading -> "Downloading ${(s.progress * 100).toInt()}%"
                    is UpdateState.ReadyToInstall -> "v${s.release.versionName} ready"
                    is UpdateState.Error -> s.message
                }
                Text(
                    text = statusLabel,
                    color = if (updateState is UpdateState.Error) OledTokens.Danger else OledTokens.TextSecondary,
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
                    containerColor = OledTokens.Accent,
                    disabledContainerColor = OledTokens.SurfacePressed
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                val btnText = when (updateState) {
                    is UpdateState.Checking -> "Checking"
                    is UpdateState.Available -> "Update"
                    is UpdateState.Downloading -> "Downloading"
                    is UpdateState.ReadyToInstall -> "Install"
                    else -> "Check"
                }
                Text(text = btnText, color = Color.White, fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(28.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = OledTokens.TextSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.1.sp
    )
}

@Composable
private fun TransportButton(
    label: String,
    selected: Boolean,
    activeColor: Color,
    activeTextColor: Color = Color.White,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) activeColor else Color.Transparent
        ),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            color = if (selected) activeTextColor else OledTokens.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 13.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = OledTokens.Success)
        )
    }
}
