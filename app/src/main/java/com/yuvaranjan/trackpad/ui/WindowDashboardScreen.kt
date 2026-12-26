package com.yuvaranjan.trackpad.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvaranjan.trackpad.input.HapticHelper
import com.yuvaranjan.trackpad.input.RemoteType
import com.yuvaranjan.trackpad.input.TrackpadMode
import com.yuvaranjan.trackpad.network.NetworkStreamManager
import com.yuvaranjan.trackpad.network.RemoteWindowInfo
import com.yuvaranjan.trackpad.ui.components.ModeMenuPill
import com.yuvaranjan.trackpad.ui.components.TrackPadIcons
import com.yuvaranjan.trackpad.ui.theme.OledTokens
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WindowDashboardScreen(
    networkManager: NetworkStreamManager,
    transportMode: TrackpadMode,
    statusColor: Color,
    hasUpdate: Boolean,
    onSwitchToWifi: () -> Unit,
    onOpenModeMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val vibrator = remember { HapticHelper.getVibrator(context) }

    val windows by networkManager.openWindows.collectAsState()
    val icons by networkManager.windowIcons.collectAsState()
    var optimisticActiveHwnd by remember { mutableLongStateOf(0L) }
    var actionTargetWindow by remember { mutableStateOf<RemoteWindowInfo?>(null) }

    LaunchedEffect(transportMode) {
        if (transportMode != TrackpadMode.BLUETOOTH_HID) {
            while (true) {
                networkManager.requestWindowsList()
                delay(1500)
            }
        }
    }

    LaunchedEffect(windows) {
        optimisticActiveHwnd = 0L
        windows.forEach { win ->
            if (win.iconKey.isNotBlank() && !icons.containsKey(win.iconKey)) {
                networkManager.requestWindowIcon(win.iconKey)
            }
        }
    }

    val appCounts = remember(windows) {
        windows.groupingBy { it.app }.eachCount()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OledTokens.Canvas)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
                .border(1.dp, OledTokens.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar: Minimal count + refresh on left, ModeMenuPill on right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (windows.isEmpty()) "Windows" else "Windows · ${windows.size}",
                            color = OledTokens.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        if (transportMode != TrackpadMode.BLUETOOTH_HID) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(OledTokens.SurfaceElevated, CircleShape)
                                    .border(1.dp, OledTokens.BorderSubtle, CircleShape)
                                    .clickable {
                                        HapticHelper.click(vibrator)
                                        networkManager.requestWindowsList()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = TrackPadIcons.Refresh,
                                    contentDescription = "Refresh",
                                    tint = OledTokens.TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    ModeMenuPill(
                        currentMode = RemoteType.WINDOWS,
                        statusColor = statusColor,
                        hasUpdate = hasUpdate,
                        onClick = onOpenModeMenu
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (transportMode == TrackpadMode.BLUETOOTH_HID) {
                    // Minimalist Bluetooth fallback
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = TrackPadIcons.Windows,
                                contentDescription = null,
                                tint = OledTokens.TextMuted,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Requires Wi-Fi or USB",
                                color = OledTokens.TextSecondary,
                                fontSize = 13.sp
                            )
                            Button(
                                onClick = onSwitchToWifi,
                                colors = ButtonDefaults.buttonColors(containerColor = OledTokens.Accent),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Switch to Wi-Fi", color = Color.White, fontSize = 13.sp)
                            }
                        }
                    }
                } else if (windows.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = TrackPadIcons.Windows,
                            contentDescription = null,
                            tint = OledTokens.TextMuted,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 82.dp),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(windows, key = { it.hwnd }) { win ->
                            val isActive = if (optimisticActiveHwnd != 0L) {
                                win.hwnd == optimisticActiveHwnd
                            } else {
                                win.isActive
                            }
                            val hasDuplicateApp = (appCounts[win.app] ?: 0) > 1
                            val label = if (hasDuplicateApp && win.title.isNotBlank()) {
                                win.title
                            } else {
                                win.app.ifBlank { win.title }
                            }

                            WindowIconTile(
                                label = label,
                                iconBitmap = icons[win.iconKey],
                                isActive = isActive,
                                isMinimized = win.isMinimized,
                                onTap = {
                                    HapticHelper.click(vibrator)
                                    optimisticActiveHwnd = win.hwnd
                                    networkManager.sendWindowAction(win.hwnd, "focus")
                                },
                                onLongPress = {
                                    HapticHelper.click(vibrator)
                                    actionTargetWindow = win
                                }
                            )
                        }
                    }
                }
            }
        }

        actionTargetWindow?.let { target ->
            AlertDialog(
                onDismissRequest = { actionTargetWindow = null },
                containerColor = OledTokens.SurfaceElevated,
                titleContentColor = OledTokens.TextPrimary,
                title = {
                    Text(
                        text = target.app.ifBlank { target.title },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        WindowActionButton(
                            icon = TrackPadIcons.FocusWindow,
                            label = "Focus",
                            tint = OledTokens.Accent,
                            onClick = {
                                HapticHelper.click(vibrator)
                                networkManager.sendWindowAction(target.hwnd, "focus")
                                actionTargetWindow = null
                            }
                        )
                        WindowActionButton(
                            icon = TrackPadIcons.MinimizeWindow,
                            label = "Minimize",
                            tint = OledTokens.TextPrimary,
                            onClick = {
                                HapticHelper.click(vibrator)
                                networkManager.sendWindowAction(target.hwnd, "minimize")
                                actionTargetWindow = null
                            }
                        )
                        WindowActionButton(
                            icon = TrackPadIcons.CloseWindow,
                            label = "Close",
                            tint = OledTokens.Danger,
                            onClick = {
                                HapticHelper.click(vibrator)
                                networkManager.sendWindowAction(target.hwnd, "close")
                                actionTargetWindow = null
                            }
                        )
                    }
                },
                confirmButton = {}
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WindowIconTile(
    label: String,
    iconBitmap: ImageBitmap?,
    isActive: Boolean,
    isMinimized: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.92f)
            .clip(shape)
            .background(
                if (isActive) OledTokens.Accent.copy(alpha = 0.12f) else OledTokens.SurfaceElevated,
                shape
            )
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) OledTokens.Accent else OledTokens.BorderSubtle,
                shape = shape
            )
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress
            )
            .alpha(if (isMinimized) 0.55f else 1f)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = label,
                modifier = Modifier.size(42.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(OledTokens.SurfacePressed),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label.take(1).uppercase(),
                    color = OledTokens.TextSecondary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = label,
            color = if (isActive) OledTokens.TextPrimary else OledTokens.TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .size(5.dp)
                .background(
                    if (isActive) OledTokens.Accent else Color.Transparent,
                    CircleShape
                )
        )
    }
}

@Composable
private fun WindowActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .clip(shape)
            .background(OledTokens.Surface, shape)
            .border(1.dp, OledTokens.BorderSubtle, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
