package com.yuvaranjan.trackpad.ui

import android.graphics.RectF
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvaranjan.trackpad.input.VibeKey
import kotlinx.coroutines.delay

/**
 * Full QWERTY Phone Keyboard Companion Bar
 *
 * Activates the phone's native default software keyboard (IME, e.g. Gboard)
 * for full typing capability (words, symbols, swipe-typing, voice dictation).
 *
 * Sits comfortably above the software keyboard using imePadding(), with:
 *  - Real-time keystroke & text streaming to PC
 *  - Essential quick keys (Esc, Tab, Copy, Paste, Arrows)
 *  - Seamless switcher back to floating Vibe Coding pad
 */
@Composable
fun PhoneKeyboardInputBar(
    visible: Boolean,
    onSendText: (String) -> Unit,
    onKeyPress: (VibeKey) -> Unit,
    onOpenVibeKeyboard: () -> Unit,
    onClose: () -> Unit,
    onBoundsChanged: (RectF?) -> Unit,
    modifier: Modifier = Modifier
) {
    var textState by remember { mutableStateOf(TextFieldValue("")) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(visible) {
        if (visible) {
            delay(150)
            focusRequester.requestFocus()
            keyboardController?.show()
        } else {
            keyboardController?.hide()
            onBoundsChanged(null)
            textState = TextFieldValue("")
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = modifier.imePadding()
    ) {
        val barShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInRoot()
                    val size = coords.size
                    onBoundsChanged(RectF(pos.x, pos.y, pos.x + size.width, pos.y + size.height))
                }
                .clip(barShape)
                .background(Color(0xF5121215), barShape)
                .border(1.dp, Color(0xFF2C2C34), barShape)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Top Header: Badge, Switch to Vibe Keys, and Close Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(Color(0xFF30D158), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "DEFAULT QWERTY KEYBOARD",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF8E8E93),
                            letterSpacing = 1.1.sp
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Switch to floating Vibe Coding pad
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1E1E24))
                                .border(1.dp, Color(0xFF2E2E36), RoundedCornerShape(12.dp))
                                .clickable {
                                    onBoundsChanged(null)
                                    onOpenVibeKeyboard()
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "⚡ Vibe Keys",
                                color = Color(0xFFFF9F0A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Close button
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(Color(0xFF202024), CircleShape)
                                .clickable {
                                    onBoundsChanged(null)
                                    onClose()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✕",
                                color = Color(0xFF8E8E93),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Quick Keys Strip (Horizontal Scrollable for Easy Access)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuickKeyPill(
                        label = "Esc",
                        textColor = Color(0xFFFF453A),
                        onClick = { onKeyPress(VibeKey.ESCAPE) }
                    )
                    QuickKeyPill(
                        label = "Tab",
                        textColor = Color.White,
                        onClick = { onKeyPress(VibeKey.TAB) }
                    )
                    QuickKeyPill(
                        label = "/",
                        textColor = Color(0xFF0A84FF),
                        onClick = { onKeyPress(VibeKey.SLASH) }
                    )

                    // Copy Icon Quick Button
                    QuickIconPill(onClick = { onKeyPress(VibeKey.CTRL_C) }) {
                        CopyIcon(color = Color(0xFFFF9F0A), modifier = Modifier.size(15.dp))
                    }

                    // Paste Icon Quick Button
                    QuickIconPill(onClick = { onKeyPress(VibeKey.CTRL_V) }) {
                        PasteIcon(color = Color(0xFFFF9F0A), modifier = Modifier.size(15.dp))
                    }

                    // Laptop Arrow Keys Cluster in strip
                    QuickKeyPill(label = "←", textColor = Color.White, onClick = { onKeyPress(VibeKey.LEFT) })
                    QuickKeyPill(label = "↑", textColor = Color.White, onClick = { onKeyPress(VibeKey.UP) })
                    QuickKeyPill(label = "↓", textColor = Color.White, onClick = { onKeyPress(VibeKey.DOWN) })
                    QuickKeyPill(label = "→", textColor = Color.White, onClick = { onKeyPress(VibeKey.RIGHT) })
                }

                // Live Input Field + Clear + Send/Enter Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val inputShape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(inputShape)
                            .background(Color(0xFF18181C), inputShape)
                            .border(1.dp, Color(0xFF2A2A30), inputShape)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (textState.text.isEmpty()) {
                            Text(
                                text = "Type here (streams live to PC)...",
                                color = Color(0xFF55555C),
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Default
                            )
                        }

                        BasicTextField(
                            value = textState,
                            onValueChange = { newValue ->
                                val old = textState.text
                                val new = newValue.text

                                if (new != old) {
                                    var common = 0
                                    while (common < old.length && common < new.length && old[common] == new[common]) {
                                        common++
                                    }
                                    // Ensure common prefix does not split a UTF-16 surrogate pair
                                    if (common > 0 && Character.isHighSurrogate(old[common - 1])) {
                                        common--
                                    }
                                    val deletedSubstr = old.substring(common)
                                    val backspaces = if (deletedSubstr.isNotEmpty()) {
                                        deletedSubstr.codePointCount(0, deletedSubstr.length)
                                    } else {
                                        0
                                    }
                                    val added = new.substring(common)

                                    if (backspaces > 0) {
                                        repeat(backspaces) {
                                            onKeyPress(VibeKey.BACKSPACE)
                                        }
                                    }
                                    if (added.isNotEmpty()) {
                                        onSendText(added)
                                    }
                                }
                                textState = newValue
                            },
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Default
                            ),
                            cursorBrush = SolidColor(Color(0xFF30D158)),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Send
                            ),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    onKeyPress(VibeKey.ENTER)
                                    textState = TextFieldValue("")
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }

                    // Clear button (if text present)
                    if (textState.text.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF222228), CircleShape)
                                .clickable {
                                    textState = TextFieldValue("")
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✕",
                                color = Color(0xFF8E8E93),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Enter / Send Key Button
                    val sendShape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(sendShape)
                            .background(Color(0xFF30D158), sendShape)
                            .clickable {
                                onKeyPress(VibeKey.ENTER)
                                textState = TextFieldValue("")
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "⏎ Enter",
                            color = Color.Black,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickKeyPill(
    label: String,
    textColor: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val shape = RoundedCornerShape(8.dp)
    val bgColor = if (isPressed) Color(0xFF2A2A32) else Color(0xFF1E1E24)

    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(shape)
            .background(bgColor, shape)
            .border(1.dp, Color(0xFF2E2E36), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun QuickIconPill(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val shape = RoundedCornerShape(8.dp)
    val bgColor = if (isPressed) Color(0xFF2A2A32) else Color(0xFF1E1E24)

    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(shape)
            .background(bgColor, shape)
            .border(1.dp, Color(0xFF2E2E36), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
