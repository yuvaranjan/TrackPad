package com.yuvaranjan.trackpad.input

enum class RemoteType(val title: String, val icon: String, val description: String) {
    TRACKPAD(
        title = "Trackpad Slate",
        icon = "🖱️",
        description = "Precision multi-touch touchpad with gestures, S Pen digitizer & keyboards"
    ),
    STEERING_WHEEL(
        title = "Steering Wheel",
        icon = "🏎️",
        description = "Motion tilt racing wheel with analog pedals, paddle shifters & haptics"
    ),
    GAMEPAD(
        title = "Game Controller",
        icon = "🎮",
        description = "Dual analog thumbsticks, D-Pad, ABXY buttons & triggers"
    )
}
