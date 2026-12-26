package com.yuvaranjan.trackpad.hid

import android.bluetooth.BluetoothHidDeviceAppQosSettings

object HidConstants {
    const val REPORT_ID_MOUSE: Int = 1
    const val REPORT_ID_KEYBOARD: Int = 2
    const val REPORT_ID_GAMEPAD: Int = 3
    const val REPORT_ID_CONSUMER: Int = 4

    // Consumer Control Bitmasks (Report ID 4)
    const val CONSUMER_PLAY_PAUSE: Byte = 0x01
    const val CONSUMER_NEXT_TRACK: Byte = 0x02
    const val CONSUMER_PREV_TRACK: Byte = 0x04
    const val CONSUMER_STOP: Byte = 0x08
    const val CONSUMER_MUTE: Byte = 0x10
    const val CONSUMER_VOL_UP: Byte = 0x20
    const val CONSUMER_VOL_DOWN: Byte = 0x40

    // Gamepad Button Bitmasks
    const val GAMEPAD_BTN_A: Int = 1 shl 0
    const val GAMEPAD_BTN_B: Int = 1 shl 1
    const val GAMEPAD_BTN_X: Int = 1 shl 2
    const val GAMEPAD_BTN_Y: Int = 1 shl 3
    const val GAMEPAD_BTN_LB: Int = 1 shl 4       // Paddle Left (Shift Down)
    const val GAMEPAD_BTN_RB: Int = 1 shl 5       // Paddle Right (Shift Up)
    const val GAMEPAD_BTN_LT: Int = 1 shl 6
    const val GAMEPAD_BTN_RT: Int = 1 shl 7
    const val GAMEPAD_BTN_SELECT: Int = 1 shl 8
    const val GAMEPAD_BTN_START: Int = 1 shl 9
    const val GAMEPAD_BTN_HANDBRAKE: Int = 1 shl 10
    const val GAMEPAD_BTN_NITRO: Int = 1 shl 11
    const val GAMEPAD_BTN_RECENTER: Int = 1 shl 12

    const val BUTTON_NONE: Byte = 0x00
    const val BUTTON_LEFT: Byte = 0x01
    const val BUTTON_RIGHT: Byte = 0x02
    const val BUTTON_MIDDLE: Byte = 0x04

    // Keyboard Modifiers
    const val MODIFIER_NONE: Byte = 0x00
    const val MODIFIER_LEFT_CTRL: Byte = 0x01
    const val MODIFIER_LEFT_SHIFT: Byte = 0x02
    const val MODIFIER_LEFT_ALT: Byte = 0x04
    const val MODIFIER_LEFT_GUI: Byte = 0x08   // Windows Key
    const val MODIFIER_RIGHT_CTRL: Byte = 0x10
    const val MODIFIER_RIGHT_SHIFT: Byte = 0x20
    const val MODIFIER_RIGHT_ALT: Byte = 0x40
    const val MODIFIER_RIGHT_GUI: Byte = -0x80 // 0x80

    // USB HID Keyboard Scancodes
    const val KEY_NONE: Byte = 0x00
    const val KEY_A: Byte = 0x04
    const val KEY_C: Byte = 0x06
    const val KEY_D: Byte = 0x07              // Win + D (Show Desktop)
    const val KEY_S: Byte = 0x16              // Win + S (Search)
    const val KEY_V: Byte = 0x19              // Ctrl + V (Paste)
    const val KEY_1: Byte = 0x1E
    const val KEY_2: Byte = 0x1F
    const val KEY_3: Byte = 0x20
    const val KEY_4: Byte = 0x21
    const val KEY_5: Byte = 0x22
    const val KEY_6: Byte = 0x23
    const val KEY_7: Byte = 0x24
    const val KEY_8: Byte = 0x25
    const val KEY_9: Byte = 0x26
    const val KEY_0: Byte = 0x27
    const val KEY_ENTER: Byte = 0x28
    const val KEY_ESCAPE: Byte = 0x29
    const val KEY_BACKSPACE: Byte = 0x2A
    const val KEY_TAB: Byte = 0x2B            // Win + Tab (Task View), Alt + Tab
    const val KEY_SPACEBAR: Byte = 0x2C
    const val KEY_MINUS: Byte = 0x2D
    const val KEY_EQUAL: Byte = 0x2E
    const val KEY_LEFT_BRACKET: Byte = 0x2F
    const val KEY_RIGHT_BRACKET: Byte = 0x30
    const val KEY_BACKSLASH: Byte = 0x31
    const val KEY_SEMICOLON: Byte = 0x33
    const val KEY_QUOTE: Byte = 0x34
    const val KEY_GRAVE: Byte = 0x35
    const val KEY_COMMA: Byte = 0x36
    const val KEY_PERIOD: Byte = 0x37
    const val KEY_SLASH: Byte = 0x38          // Slash '/' and '?'
    const val KEY_RIGHT_ARROW: Byte = 0x4F     // Win + Ctrl + Right (Next Desktop)
    const val KEY_LEFT_ARROW: Byte = 0x50      // Win + Ctrl + Left (Prev Desktop)
    const val KEY_DOWN_ARROW: Byte = 0x51
    const val KEY_UP_ARROW: Byte = 0x52

    // Subclass: 0xC0 = Combo Keyboard + Pointing Device
    val SUBCLASS_COMBO: Byte = 0xC0.toByte()

    // Composite USB HID Report Descriptor (Mouse + Precision Wheel + Keyboard for Multi-Finger Windows Gestures)
    val COMPOSITE_REPORT_DESCRIPTOR = byteArrayOf(
        // ================= MOUSE (Report ID 1) =================
        0x05.toByte(), 0x01.toByte(),       // USAGE_PAGE (Generic Desktop)
        0x09.toByte(), 0x02.toByte(),       // USAGE (Mouse)
        0xA1.toByte(), 0x01.toByte(),       // COLLECTION (Application)
        0x85.toByte(), REPORT_ID_MOUSE.toByte(), //   REPORT_ID (1)
        0x09.toByte(), 0x01.toByte(),       //   USAGE (Pointer)
        0xA1.toByte(), 0x00.toByte(),       //   COLLECTION (Physical)
        // Buttons (3 buttons: Left, Right, Middle)
        0x05.toByte(), 0x09.toByte(),       //     USAGE_PAGE (Button)
        0x19.toByte(), 0x01.toByte(),       //     USAGE_MINIMUM (Button 1)
        0x29.toByte(), 0x03.toByte(),       //     USAGE_MAXIMUM (Button 3)
        0x15.toByte(), 0x00.toByte(),       //     LOGICAL_MINIMUM (0)
        0x25.toByte(), 0x01.toByte(),       //     LOGICAL_MAXIMUM (1)
        0x95.toByte(), 0x03.toByte(),       //     REPORT_COUNT (3)
        0x75.toByte(), 0x01.toByte(),       //     REPORT_SIZE (1)
        0x81.toByte(), 0x02.toByte(),       //     INPUT (Data,Var,Abs)
        // Button padding (5 bits to complete byte 0)
        0x95.toByte(), 0x01.toByte(),       //     REPORT_COUNT (1)
        0x75.toByte(), 0x05.toByte(),       //     REPORT_SIZE (5)
        0x81.toByte(), 0x03.toByte(),       //     INPUT (Cnst,Var,Abs)
        // X, Y displacement (Signed 8-bit, -127 to 127)
        0x05.toByte(), 0x01.toByte(),       //     USAGE_PAGE (Generic Desktop)
        0x09.toByte(), 0x30.toByte(),       //     USAGE (X)
        0x09.toByte(), 0x31.toByte(),       //     USAGE (Y)
        0x15.toByte(), 0x81.toByte(),       //     LOGICAL_MINIMUM (-127)
        0x25.toByte(), 0x7F.toByte(),       //     LOGICAL_MAXIMUM (127)
        0x75.toByte(), 0x08.toByte(),       //     REPORT_SIZE (8)
        0x95.toByte(), 0x02.toByte(),       //     REPORT_COUNT (2)
        0x81.toByte(), 0x06.toByte(),       //     INPUT (Data,Var,Rel)
        // Vertical Scroll Wheel (Signed 8-bit, -127 to 127)
        0x09.toByte(), 0x38.toByte(),       //     USAGE (Wheel)
        0x15.toByte(), 0x81.toByte(),       //     LOGICAL_MINIMUM (-127)
        0x25.toByte(), 0x7F.toByte(),       //     LOGICAL_MAXIMUM (127)
        0x75.toByte(), 0x08.toByte(),       //     REPORT_SIZE (8)
        0x95.toByte(), 0x01.toByte(),       //     REPORT_COUNT (1)
        0x81.toByte(), 0x06.toByte(),       //     INPUT (Data,Var,Rel)
        // Horizontal Wheel (AC Pan, Consumer Page)
        0x05.toByte(), 0x0C.toByte(),       //     USAGE_PAGE (Consumer Devices)
        0x0A.toByte(), 0x38.toByte(), 0x02.toByte(), // USAGE (AC Pan)
        0x15.toByte(), 0x81.toByte(),       //     LOGICAL_MINIMUM (-127)
        0x25.toByte(), 0x7F.toByte(),       //     LOGICAL_MAXIMUM (127)
        0x75.toByte(), 0x08.toByte(),       //     REPORT_SIZE (8)
        0x95.toByte(), 0x01.toByte(),       //     REPORT_COUNT (1)
        0x81.toByte(), 0x06.toByte(),       //     INPUT (Data,Var,Rel)
        0xC0.toByte(),                      //   END_COLLECTION
        0xC0.toByte(),                      // END_COLLECTION

        // ================= KEYBOARD (Report ID 2) for Gestures =================
        0x05.toByte(), 0x01.toByte(),       // USAGE_PAGE (Generic Desktop)
        0x09.toByte(), 0x06.toByte(),       // USAGE (Keyboard)
        0xA1.toByte(), 0x01.toByte(),       // COLLECTION (Application)
        0x85.toByte(), REPORT_ID_KEYBOARD.toByte(), // REPORT_ID (2)
        // 8 Modifier bits
        0x05.toByte(), 0x07.toByte(),       //   USAGE_PAGE (Keyboard/Keypad)
        0x19.toByte(), 0xE0.toByte(),       //   USAGE_MINIMUM (Keyboard LeftControl)
        0x29.toByte(), 0xE7.toByte(),       //   USAGE_MAXIMUM (Keyboard Right GUI)
        0x15.toByte(), 0x00.toByte(),       //   LOGICAL_MINIMUM (0)
        0x25.toByte(), 0x01.toByte(),       //   LOGICAL_MAXIMUM (1)
        0x75.toByte(), 0x01.toByte(),       //   REPORT_SIZE (1)
        0x95.toByte(), 0x08.toByte(),       //   REPORT_COUNT (8)
        0x81.toByte(), 0x02.toByte(),       //   INPUT (Data,Var,Abs)
        // Reserved 1 byte
        0x95.toByte(), 0x01.toByte(),       //   REPORT_COUNT (1)
        0x75.toByte(), 0x08.toByte(),       //   REPORT_SIZE (8)
        0x81.toByte(), 0x03.toByte(),       //   INPUT (Cnst,Var,Abs)
        // 6 Key array
        0x95.toByte(), 0x06.toByte(),       //   REPORT_COUNT (6)
        0x75.toByte(), 0x08.toByte(),       //   REPORT_SIZE (8)
        0x15.toByte(), 0x00.toByte(),       //   LOGICAL_MINIMUM (0)
        0x25.toByte(), 0x65.toByte(),       //   LOGICAL_MAXIMUM (101)
        0x05.toByte(), 0x07.toByte(),       //   USAGE_PAGE (Keyboard/Keypad)
        0x19.toByte(), 0x00.toByte(),       //   USAGE_MINIMUM (Reserved)
        0x29.toByte(), 0x65.toByte(),       //   USAGE_MAXIMUM (Keyboard Application)
        0x81.toByte(), 0x00.toByte(),       //   INPUT (Data,Ary,Abs)
        0xC0.toByte(),                      // END_COLLECTION

        // ================= GAMEPAD / RACING WHEEL (Report ID 3) =================
        0x05.toByte(), 0x01.toByte(),       // USAGE_PAGE (Generic Desktop)
        0x09.toByte(), 0x05.toByte(),       // USAGE (Gamepad)
        0xA1.toByte(), 0x01.toByte(),       // COLLECTION (Application)
        0x85.toByte(), REPORT_ID_GAMEPAD.toByte(), // REPORT_ID (3)
        // 16 Buttons (A, B, X, Y, LB, RB, LT, RT, Select, Start, Handbrake, Nitro, Recenter...)
        0x05.toByte(), 0x09.toByte(),       //   USAGE_PAGE (Button)
        0x19.toByte(), 0x01.toByte(),       //   USAGE_MINIMUM (Button 1)
        0x29.toByte(), 0x10.toByte(),       //   USAGE_MAXIMUM (Button 16)
        0x15.toByte(), 0x00.toByte(),       //   LOGICAL_MINIMUM (0)
        0x25.toByte(), 0x01.toByte(),       //   LOGICAL_MAXIMUM (1)
        0x75.toByte(), 0x01.toByte(),       //   REPORT_SIZE (1)
        0x95.toByte(), 0x10.toByte(),       //   REPORT_COUNT (16)
        0x81.toByte(), 0x02.toByte(),       //   INPUT (Data,Var,Abs)
        // Left Stick: X and Y (-32767 to 32767, signed 16-bit)
        0x05.toByte(), 0x01.toByte(),       //   USAGE_PAGE (Generic Desktop)
        0x09.toByte(), 0x30.toByte(),       //   USAGE (X)
        0x09.toByte(), 0x31.toByte(),       //   USAGE (Y)
        0x16.toByte(), 0x01.toByte(), 0x80.toByte(), // LOGICAL_MINIMUM (-32767)
        0x26.toByte(), 0xFF.toByte(), 0x7F.toByte(), // LOGICAL_MAXIMUM (32767)
        0x75.toByte(), 0x10.toByte(),       //   REPORT_SIZE (16)
        0x95.toByte(), 0x02.toByte(),       //   REPORT_COUNT (2)
        0x81.toByte(), 0x02.toByte(),       //   INPUT (Data,Var,Abs)
        // Brake / Left Trigger: Z (0 to 255, unsigned 8-bit)
        0x09.toByte(), 0x32.toByte(),       //   USAGE (Z)
        0x15.toByte(), 0x00.toByte(),       //   LOGICAL_MINIMUM (0)
        0x26.toByte(), 0xFF.toByte(), 0x00.toByte(), // LOGICAL_MAXIMUM (255)
        0x75.toByte(), 0x08.toByte(),       //   REPORT_SIZE (8)
        0x95.toByte(), 0x01.toByte(),       //   REPORT_COUNT (1)
        0x81.toByte(), 0x02.toByte(),       //   INPUT (Data,Var,Abs)
        // Accelerator / Right Trigger: Rz (0 to 255, unsigned 8-bit)
        0x09.toByte(), 0x35.toByte(),       //   USAGE (Rz)
        0x15.toByte(), 0x00.toByte(),       //   LOGICAL_MINIMUM (0)
        0x26.toByte(), 0xFF.toByte(), 0x00.toByte(), // LOGICAL_MAXIMUM (255)
        0x75.toByte(), 0x08.toByte(),       //   REPORT_SIZE (8)
        0x95.toByte(), 0x01.toByte(),       //   REPORT_COUNT (1)
        0x81.toByte(), 0x02.toByte(),       //   INPUT (Data,Var,Abs)
        0xC0.toByte(),                      // END_COLLECTION

        // ================= CONSUMER CONTROL (Report ID 4) for Media =================
        0x05.toByte(), 0x0C.toByte(),       // USAGE_PAGE (Consumer Devices)
        0x09.toByte(), 0x01.toByte(),       // USAGE (Consumer Control)
        0xA1.toByte(), 0x01.toByte(),       // COLLECTION (Application)
        0x85.toByte(), REPORT_ID_CONSUMER.toByte(), // REPORT_ID (4)
        0x15.toByte(), 0x00.toByte(),       //   LOGICAL_MINIMUM (0)
        0x25.toByte(), 0x01.toByte(),       //   LOGICAL_MAXIMUM (1)
        0x75.toByte(), 0x01.toByte(),       //   REPORT_SIZE (1)
        0x95.toByte(), 0x07.toByte(),       //   REPORT_COUNT (7)
        0x09.toByte(), 0xCD.toByte(),       //   USAGE (Play/Pause)
        0x09.toByte(), 0xB5.toByte(),       //   USAGE (Scan Next Track)
        0x09.toByte(), 0xB6.toByte(),       //   USAGE (Scan Previous Track)
        0x09.toByte(), 0xB7.toByte(),       //   USAGE (Stop)
        0x09.toByte(), 0xE2.toByte(),       //   USAGE (Mute)
        0x09.toByte(), 0xE9.toByte(),       //   USAGE (Volume Increment)
        0x09.toByte(), 0xEA.toByte(),       //   USAGE (Volume Decrement)
        0x81.toByte(), 0x02.toByte(),       //   INPUT (Data,Var,Abs)
        0x95.toByte(), 0x01.toByte(),       //   REPORT_COUNT (1)
        0x81.toByte(), 0x03.toByte(),       //   INPUT (Cnst,Var,Abs) - 1 bit padding
        0xC0.toByte()                       // END_COLLECTION
    )

    val QOS_SETTINGS: BluetoothHidDeviceAppQosSettings = BluetoothHidDeviceAppQosSettings(
        BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
        800,
        9,
        0,
        11250,
        BluetoothHidDeviceAppQosSettings.MAX
    )

    const val SDP_NAME = "OLED Wireless Trackpad"
    const val SDP_DESCRIPTION = "Precision Centroid Trackpad & Gestures"
    const val SDP_PROVIDER = "TrackPad"
}
