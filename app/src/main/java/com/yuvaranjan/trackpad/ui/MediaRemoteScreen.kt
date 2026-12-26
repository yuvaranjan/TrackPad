package com.yuvaranjan.trackpad.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvaranjan.trackpad.hid.BluetoothHidManager
import com.yuvaranjan.trackpad.hid.HidConstants
import com.yuvaranjan.trackpad.input.HapticHelper
import com.yuvaranjan.trackpad.input.RemoteType
import com.yuvaranjan.trackpad.input.TrackpadMode
import com.yuvaranjan.trackpad.network.MediaCommands
import com.yuvaranjan.trackpad.network.NetworkStreamManager
import com.yuvaranjan.trackpad.ui.components.ModeMenuPill
import com.yuvaranjan.trackpad.ui.components.TrackPadIcons
import com.yuvaranjan.trackpad.ui.theme.OledTokens
import kotlinx.coroutines.delay

@Composable
fun MediaRemoteScreen(
    hidManager: BluetoothHidManager,
    networkManager: NetworkStreamManager,
    transportMode: TrackpadMode,
    statusColor: Color,
    hasUpdate: Boolean,
    onOpenModeMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val vibrator = remember { HapticHelper.getVibrator(context) }
    val mediaState by networkManager.mediaState.collectAsState()

    var optimisticPlaying by remember(mediaState.isPlaying) { mutableStateOf(mediaState.isPlaying) }
    var localVolume by remember(mediaState.volume) { mutableIntStateOf(mediaState.volume ?: 50) }
    var isDraggingVolume by remember { mutableStateOf(false) }

    LaunchedEffect(transportMode) {
        if (transportMode != TrackpadMode.BLUETOOTH_HID) {
            while (true) {
                networkManager.requestMediaState()
                delay(2000)
            }
        }
    }

    fun sendAction(cmd: Byte, btMask: Byte? = null) {
        HapticHelper.click(vibrator)
        if (transportMode == TrackpadMode.BLUETOOTH_HID) {
            if (btMask != null) {
                hidManager.sendConsumerControl(btMask)
            }
        } else {
            networkManager.sendMediaCommand(cmd)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OledTokens.Canvas)
    ) {
        // Inset OLED frame
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
                .border(1.dp, OledTokens.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            // Top-right universal mode switcher pill
            ModeMenuPill(
                currentMode = RemoteType.MEDIA,
                statusColor = statusColor,
                hasUpdate = hasUpdate,
                onClick = onOpenModeMenu,
                modifier = Modifier.align(Alignment.TopEnd)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 48.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Upper Now Playing slot (collapses cleanly when idle)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = mediaState.title.isNotBlank(),
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth(0.9f)
                        ) {
                            Text(
                                text = mediaState.title,
                                color = OledTokens.TextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            val sub = listOf(mediaState.artist, mediaState.app)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = sub,
                                    color = OledTokens.TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Centerpiece Transport Cluster
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        TransportCircleButton(
                            icon = TrackPadIcons.SkipPrevious,
                            contentDescription = "Previous",
                            sizeDp = 58,
                            iconSizeDp = 24,
                            onClick = {
                                sendAction(MediaCommands.PREV, HidConstants.CONSUMER_PREV_TRACK)
                            }
                        )

                        // Primary Play / Pause button
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .clip(CircleShape)
                                .background(
                                    if (optimisticPlaying) OledTokens.Accent.copy(alpha = 0.16f)
                                    else OledTokens.SurfaceElevated,
                                    CircleShape
                                )
                                .border(
                                    width = if (optimisticPlaying) 1.5.dp else 1.dp,
                                    color = if (optimisticPlaying) OledTokens.Accent else OledTokens.Border,
                                    shape = CircleShape
                                )
                                .clickable {
                                    optimisticPlaying = !optimisticPlaying
                                    sendAction(MediaCommands.PLAY_PAUSE, HidConstants.CONSUMER_PLAY_PAUSE)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (optimisticPlaying) TrackPadIcons.Pause else TrackPadIcons.Play,
                                contentDescription = "Play/Pause",
                                tint = OledTokens.TextPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        TransportCircleButton(
                            icon = TrackPadIcons.SkipNext,
                            contentDescription = "Next",
                            sizeDp = 58,
                            iconSizeDp = 24,
                            onClick = {
                                sendAction(MediaCommands.NEXT, HidConstants.CONSUMER_NEXT_TRACK)
                            }
                        )
                    }

                    // Seek -10s / +10s
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactPillButton(
                            icon = TrackPadIcons.Replay10,
                            label = "10s",
                            onClick = { sendAction(MediaCommands.SEEK_BACK) }
                        )
                        CompactPillButton(
                            icon = TrackPadIcons.Forward10,
                            label = "10s",
                            onClick = { sendAction(MediaCommands.SEEK_FWD) }
                        )
                    }
                }

                // Lower Volume Bar + Bottom Utility Row
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (transportMode == TrackpadMode.BLUETOOTH_HID) {
                        // Driverless BT HID volume steppers
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            VolumeStepPill(
                                icon = TrackPadIcons.VolumeMuted,
                                label = "Mute",
                                modifier = Modifier.weight(1f),
                                onClick = { sendAction(MediaCommands.MUTE, HidConstants.CONSUMER_MUTE) }
                            )
                            VolumeStepPill(
                                icon = TrackPadIcons.VolumeHigh,
                                label = "Vol −",
                                modifier = Modifier.weight(1f),
                                onClick = { sendAction(MediaCommands.VOL_DOWN, HidConstants.CONSUMER_VOL_DOWN) }
                            )
                            VolumeStepPill(
                                icon = TrackPadIcons.VolumeHigh,
                                label = "Vol +",
                                modifier = Modifier.weight(1f),
                                onClick = { sendAction(MediaCommands.VOL_UP, HidConstants.CONSUMER_VOL_UP) }
                            )
                        }
                    } else {
                        // Tactile Windows Master Volume Scrub Bar
                        VolumeScrubBar(
                            volume = if (isDraggingVolume) localVolume else (mediaState.volume ?: localVolume),
                            isMuted = mediaState.isMuted,
                            onToggleMute = {
                                HapticHelper.click(vibrator)
                                networkManager.toggleSystemMute()
                            },
                            onVolumeDrag = { newVol, isFinal ->
                                isDraggingVolume = !isFinal
                                if (newVol != localVolume) {
                                    if (newVol / 5 != localVolume / 5) {
                                        HapticHelper.click(vibrator)
                                    }
                                    localVolume = newVol
                                    networkManager.setSystemVolume(newVol)
                                }
                            }
                        )
                    }

                    // Bottom minimal utility row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UtilityIconPill(
                            icon = TrackPadIcons.Fullscreen,
                            contentDescription = "Fullscreen",
                            onClick = { sendAction(MediaCommands.FULLSCREEN) }
                        )
                        UtilityIconPill(
                            icon = TrackPadIcons.Captions,
                            contentDescription = "Captions",
                            onClick = { sendAction(MediaCommands.CAPTIONS) }
                        )
                        UtilityIconPill(
                            icon = TrackPadIcons.Stop,
                            contentDescription = "Stop",
                            onClick = { sendAction(MediaCommands.STOP, HidConstants.CONSUMER_STOP) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransportCircleButton(
    icon: ImageVector,
    contentDescription: String,
    sizeDp: Int,
    iconSizeDp: Int,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(OledTokens.SurfaceElevated, CircleShape)
            .border(1.dp, OledTokens.Border, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = OledTokens.TextPrimary,
            modifier = Modifier.size(iconSizeDp.dp)
        )
    }
}

@Composable
private fun CompactPillButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(OledTokens.Surface, shape)
            .border(1.dp, OledTokens.BorderSubtle, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = OledTokens.TextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = OledTokens.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun VolumeStepPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(OledTokens.SurfaceElevated, shape)
            .border(1.dp, OledTokens.Border, shape)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = OledTokens.TextPrimary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = OledTokens.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun VolumeScrubBar(
    volume: Int,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    onVolumeDrag: (Int, Boolean) -> Unit
) {
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val shape = RoundedCornerShape(16.dp)
    val fraction = if (isMuted) 0f else (volume.coerceIn(0, 100) / 100f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(OledTokens.Surface, shape)
            .border(1.dp, OledTokens.Border, shape),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Mute toggle button
        Box(
            modifier = Modifier
                .size(52.dp)
                .clickable(onClick = onToggleMute),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isMuted || volume == 0) TrackPadIcons.VolumeMuted else TrackPadIcons.VolumeHigh,
                contentDescription = "Mute",
                tint = if (isMuted) OledTokens.Danger else OledTokens.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        // Draggable volume track
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 10.dp)
                .onGloballyPositioned { coords ->
                    trackWidthPx = coords.size.width.toFloat().coerceAtLeast(1f)
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val pct = ((offset.x / trackWidthPx) * 100f).toInt().coerceIn(0, 100)
                        onVolumeDrag(pct, true)
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val pct = ((offset.x / trackWidthPx) * 100f).toInt().coerceIn(0, 100)
                            onVolumeDrag(pct, false)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val pct = ((change.position.x / trackWidthPx) * 100f).toInt().coerceIn(0, 100)
                            onVolumeDrag(pct, false)
                        },
                        onDragEnd = { onVolumeDrag(volume, true) },
                        onDragCancel = { onVolumeDrag(volume, true) }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(OledTokens.SurfacePressed)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(if (isMuted) OledTokens.TextMuted else OledTokens.Accent)
                )
            }
        }

        // Volume percentage readout
        Text(
            text = if (isMuted) "MUTE" else "$volume%",
            color = if (isMuted) OledTokens.Danger else OledTokens.TextSecondary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier
                .width(56.dp)
                .padding(end = 14.dp)
        )
    }
}

@Composable
private fun UtilityIconPill(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 40.dp)
            .clip(shape)
            .background(OledTokens.SurfaceElevated, shape)
            .border(1.dp, OledTokens.BorderSubtle, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = OledTokens.TextSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}
