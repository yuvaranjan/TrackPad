package com.yuvaranjan.trackpad.ui.components

import android.graphics.RectF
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvaranjan.trackpad.input.RemoteType
import com.yuvaranjan.trackpad.ui.theme.OledTokens

fun RemoteType.iconVector(): ImageVector = when (this) {
    RemoteType.TRACKPAD -> TrackPadIcons.Trackpad
    RemoteType.SPEN -> TrackPadIcons.SPen
    RemoteType.MEDIA -> TrackPadIcons.Media
    RemoteType.WINDOWS -> TrackPadIcons.Windows
    RemoteType.GAMEPAD -> TrackPadIcons.Gamepad
    RemoteType.STEERING_WHEEL -> TrackPadIcons.SteeringWheel
}

@Composable
fun ModeMenuPill(
    currentMode: RemoteType,
    statusColor: Color,
    hasUpdate: Boolean = false,
    alpha: Float = 1f,
    onBoundsChanged: ((RectF) -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .alpha(alpha)
            .onGloballyPositioned { coords ->
                if (onBoundsChanged != null) {
                    val pos = coords.positionInRoot()
                    val sz = coords.size
                    onBoundsChanged(RectF(pos.x, pos.y, pos.x + sz.width, pos.y + sz.height))
                }
            }
    ) {
        Row(
            modifier = Modifier
                .height(36.dp)
                .clip(shape)
                .background(OledTokens.SurfaceElevated.copy(alpha = 0.9f), shape)
                .border(1.dp, OledTokens.Border, shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(statusColor, CircleShape)
            )
            Icon(
                imageVector = currentMode.iconVector(),
                contentDescription = currentMode.title,
                tint = OledTokens.TextPrimary,
                modifier = Modifier.size(17.dp)
            )
        }

        if (hasUpdate) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 1.dp, y = (-1).dp)
                    .size(8.dp)
                    .background(OledTokens.Accent, CircleShape)
                    .border(1.dp, OledTokens.Canvas, CircleShape)
            )
        }
    }
}

@Composable
fun ModeSwitcherSheetContent(
    currentMode: RemoteType,
    statusLabel: String,
    statusColor: Color,
    hasUpdate: Boolean,
    onSelectMode: (RemoteType) -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        // Top utility row: connection pill + settings button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(OledTokens.SurfaceElevated)
                    .border(1.dp, OledTokens.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(statusColor, CircleShape)
                )
                Text(
                    text = statusLabel,
                    color = OledTokens.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(OledTokens.SurfaceElevated, CircleShape)
                        .border(1.dp, OledTokens.Border, CircleShape)
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = TrackPadIcons.Settings,
                        contentDescription = "Settings",
                        tint = OledTokens.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (hasUpdate) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(9.dp)
                            .background(OledTokens.Accent, CircleShape)
                            .border(1.5.dp, OledTokens.Surface, CircleShape)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 3x2 Mode Tile Grid
        val modes = RemoteType.entries
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            modes.chunked(3).forEach { rowModes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowModes.forEach { mode ->
                        val isSelected = mode == currentMode
                        val tileShape = RoundedCornerShape(16.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(84.dp)
                                .clip(tileShape)
                                .background(
                                    if (isSelected) OledTokens.Accent.copy(alpha = 0.14f)
                                    else OledTokens.SurfaceElevated,
                                    tileShape
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) OledTokens.Accent else OledTokens.BorderSubtle,
                                    shape = tileShape
                                )
                                .clickable { onSelectMode(mode) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = mode.iconVector(),
                                contentDescription = mode.title,
                                tint = if (isSelected) OledTokens.Accent else OledTokens.TextPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = mode.title,
                                color = if (isSelected) OledTokens.TextPrimary else OledTokens.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}
