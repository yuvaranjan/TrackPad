package com.yuvaranjan.trackpad.network

data class RemoteWindowInfo(
    val hwnd: Long,
    val title: String,
    val app: String,
    val iconKey: String,
    val isActive: Boolean,
    val isMinimized: Boolean
)

data class RemoteMediaState(
    val title: String = "",
    val artist: String = "",
    val app: String = "",
    val isPlaying: Boolean = false,
    val volume: Int? = null,
    val isMuted: Boolean = false
)

object MediaCommands {
    const val PLAY_PAUSE: Byte = 1
    const val NEXT: Byte = 2
    const val PREV: Byte = 3
    const val STOP: Byte = 4
    const val VOL_UP: Byte = 5
    const val VOL_DOWN: Byte = 6
    const val MUTE: Byte = 7
    const val SEEK_BACK: Byte = 8
    const val SEEK_FWD: Byte = 9
    const val FULLSCREEN: Byte = 10
    const val CAPTIONS: Byte = 11
}
