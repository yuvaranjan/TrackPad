"""
Windows Media Controls, Master Volume (Core Audio COM via ctypes),
and Now Playing Metadata (GSMTC background cache).
Zero external pip dependencies.
"""

import ctypes
from ctypes import wintypes
import json
import subprocess
import threading
import time

user32 = ctypes.windll.user32
ole32 = ctypes.windll.ole32

KEYEVENTF_KEYUP = 0x0002

# Media Command IDs (matching Android MediaCommands)
MEDIA_PLAY_PAUSE = 1
MEDIA_NEXT = 2
MEDIA_PREV = 3
MEDIA_STOP = 4
MEDIA_VOL_UP = 5
MEDIA_VOL_DOWN = 6
MEDIA_MUTE = 7
MEDIA_SEEK_BACK = 8
MEDIA_SEEK_FWD = 9
MEDIA_FULLSCREEN = 10
MEDIA_CAPTIONS = 11

# Virtual Keys
VK_MEDIA_NEXT_TRACK = 0xB0
VK_MEDIA_PREV_TRACK = 0xB1
VK_MEDIA_STOP = 0xB2
VK_MEDIA_PLAY_PAUSE = 0xB3
VK_VOLUME_MUTE = 0xAD
VK_VOLUME_DOWN = 0xAE
VK_VOLUME_UP = 0xAF
VK_LEFT = 0x25
VK_RIGHT = 0x27
VK_F = 0x46
VK_C = 0x43


def _tap_vk(vk: int):
    user32.keybd_event(vk, 0, 0, 0)
    time.sleep(0.015)
    user32.keybd_event(vk, 0, KEYEVENTF_KEYUP, 0)


def handle_media_command(cmd_id: int, value: int = 0):
    if cmd_id == MEDIA_PLAY_PAUSE:
        _tap_vk(VK_MEDIA_PLAY_PAUSE)
    elif cmd_id == MEDIA_NEXT:
        _tap_vk(VK_MEDIA_NEXT_TRACK)
    elif cmd_id == MEDIA_PREV:
        _tap_vk(VK_MEDIA_PREV_TRACK)
    elif cmd_id == MEDIA_STOP:
        _tap_vk(VK_MEDIA_STOP)
    elif cmd_id == MEDIA_VOL_UP:
        _tap_vk(VK_VOLUME_UP)
    elif cmd_id == MEDIA_VOL_DOWN:
        _tap_vk(VK_VOLUME_DOWN)
    elif cmd_id == MEDIA_MUTE:
        _tap_vk(VK_VOLUME_MUTE)
    elif cmd_id == MEDIA_SEEK_BACK:
        _tap_vk(VK_LEFT)
    elif cmd_id == MEDIA_SEEK_FWD:
        _tap_vk(VK_RIGHT)
    elif cmd_id == MEDIA_FULLSCREEN:
        _tap_vk(VK_F)
    elif cmd_id == MEDIA_CAPTIONS:
        _tap_vk(VK_C)


# --- Windows Core Audio COM (IAudioEndpointVolume) ---

class GUID(ctypes.Structure):
    _fields_ = [
        ("Data1", wintypes.DWORD),
        ("Data2", wintypes.WORD),
        ("Data3", wintypes.WORD),
        ("Data4", ctypes.c_ubyte * 8),
    ]

    @classmethod
    def from_str(cls, s: str) -> "GUID":
        s = s.strip("{}")
        parts = s.split("-")
        d1 = int(parts[0], 16)
        d2 = int(parts[1], 16)
        d3 = int(parts[2], 16)
        d4_hex = parts[3] + parts[4]
        d4 = (ctypes.c_ubyte * 8)(*[int(d4_hex[i:i + 2], 16) for i in range(0, 16, 2)])
        return cls(d1, d2, d3, d4)


CLSID_MMDeviceEnumerator = GUID.from_str("{BCDE0395-E52F-467C-8E3D-C4579291692E}")
IID_IMMDeviceEnumerator = GUID.from_str("{A95664D2-9614-4F35-A746-DE8DB63617E6}")
IID_IAudioEndpointVolume = GUID.from_str("{5CDF2C82-841E-4546-9722-0CF74078229A}")
CLSCTX_ALL = 23
E_RENDER = 0
E_MULTIMEDIA = 1


def _com_call(obj_ptr: ctypes.c_void_p, vtable_index: int, restype, argtypes, *args):
    vtable = ctypes.cast(obj_ptr, ctypes.POINTER(ctypes.POINTER(ctypes.c_void_p))).contents
    fn_type = ctypes.WINFUNCTYPE(restype, ctypes.c_void_p, *argtypes)
    fn = fn_type(vtable[vtable_index])
    return fn(obj_ptr, *args)


def _with_endpoint_volume(callback):
    ole32.CoInitialize(None)
    enumerator = ctypes.c_void_p()
    device = ctypes.c_void_p()
    endpoint = ctypes.c_void_p()
    try:
        hr = ole32.CoCreateInstance(
            ctypes.byref(CLSID_MMDeviceEnumerator),
            None,
            CLSCTX_ALL,
            ctypes.byref(IID_IMMDeviceEnumerator),
            ctypes.byref(enumerator),
        )
        if hr != 0 or not enumerator.value:
            return None

        # IMMDeviceEnumerator::GetDefaultAudioEndpoint = index 4
        hr = _com_call(
            enumerator, 4, ctypes.HRESULT,
            [wintypes.INT, wintypes.INT, ctypes.POINTER(ctypes.c_void_p)],
            E_RENDER, E_MULTIMEDIA, ctypes.byref(device)
        )
        if hr != 0 or not device.value:
            return None

        # IMMDevice::Activate = index 3
        hr = _com_call(
            device, 3, ctypes.HRESULT,
            [ctypes.POINTER(GUID), wintypes.DWORD, ctypes.c_void_p, ctypes.POINTER(ctypes.c_void_p)],
            ctypes.byref(IID_IAudioEndpointVolume), CLSCTX_ALL, None, ctypes.byref(endpoint)
        )
        if hr != 0 or not endpoint.value:
            return None

        return callback(endpoint)
    except Exception:
        return None
    finally:
        for ptr in (endpoint, device, enumerator):
            if ptr.value:
                try:
                    _com_call(ptr, 2, wintypes.ULONG, [])  # IUnknown::Release
                except Exception:
                    pass
        ole32.CoUninitialize()


def get_volume_state() -> tuple[int | None, bool]:
    def _read(ep):
        level = ctypes.c_float(0.0)
        muted = wintypes.BOOL(False)
        # GetMasterVolumeLevelScalar = index 9
        _com_call(ep, 9, ctypes.HRESULT, [ctypes.POINTER(ctypes.c_float)], ctypes.byref(level))
        # GetMute = index 15
        _com_call(ep, 15, ctypes.HRESULT, [ctypes.POINTER(wintypes.BOOL)], ctypes.byref(muted))
        return max(0, min(100, round(level.value * 100))), bool(muted.value)

    res = _with_endpoint_volume(_read)
    return res if res is not None else (None, False)


def set_volume(level: int) -> bool:
    clamped = max(0, min(100, int(level))) / 100.0

    def _write(ep):
        # SetMasterVolumeLevelScalar = index 7
        hr = _com_call(ep, 7, ctypes.HRESULT, [ctypes.c_float, ctypes.c_void_p], ctypes.c_float(clamped), None)
        return hr == 0

    return bool(_with_endpoint_volume(_write))


def toggle_mute() -> bool:
    def _toggle(ep):
        muted = wintypes.BOOL(False)
        _com_call(ep, 15, ctypes.HRESULT, [ctypes.POINTER(wintypes.BOOL)], ctypes.byref(muted))
        new_mute = 0 if muted.value else 1
        # SetMute = index 14
        _com_call(ep, 14, ctypes.HRESULT, [wintypes.BOOL, ctypes.c_void_p], new_mute, None)
        return bool(new_mute)

    res = _with_endpoint_volume(_toggle)
    if res is None:
        _tap_vk(VK_VOLUME_MUTE)
        return False
    return res


# --- Now Playing Metadata (Windows GSMTC, background-cached) ---

_GSMTC_PS_SCRIPT = r"""
$ErrorActionPreference = 'SilentlyContinue'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
Function Await($WinRtTask, $ResultType) {
    $asTask = $asTaskGeneric.MakeGenericMethod($ResultType)
    $netTask = $asTask.Invoke($null, @($WinRtTask))
    $netTask.Wait(-1) | Out-Null
    $netTask.Result
}
[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime] | Out-Null
$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
$session = $mgr.GetCurrentSession()
if ($null -eq $session) {
    Write-Output '{"title":"","artist":"","app":"","playing":false}'
    exit 0
}
$info = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
$pb = $session.GetPlaybackInfo()
$playing = ($pb.PlaybackStatus -eq 4)
$obj = @{
    title = [string]$info.Title
    artist = [string]$info.Artist
    app = [string]$session.SourceAppUserModelId
    playing = [bool]$playing
}
$obj | ConvertTo-Json -Compress
"""

_now_playing_cache = {"title": "", "artist": "", "app": "", "playing": False}
_now_playing_ts = 0.0
_now_playing_fetching = False
_np_lock = threading.Lock()


def _refresh_now_playing_async():
    global _now_playing_fetching, _now_playing_ts, _now_playing_cache
    try:
        creation_flags = getattr(subprocess, "CREATE_NO_WINDOW", 0x08000000)
        proc = subprocess.run(
            ["powershell", "-NoProfile", "-NonInteractive", "-Command", _GSMTC_PS_SCRIPT],
            capture_output=True,
            text=True,
            timeout=2.5,
            creationflags=creation_flags,
        )
        if proc.returncode == 0 and proc.stdout.strip():
            parsed = json.loads(proc.stdout.strip())
            app_id = str(parsed.get("app", ""))
            if "!" in app_id:
                app_id = app_id.split("!")[0]
            app_id = app_id.split(".")[-1] if "." in app_id else app_id
            with _np_lock:
                _now_playing_cache = {
                    "title": str(parsed.get("title", "")).strip(),
                    "artist": str(parsed.get("artist", "")).strip(),
                    "app": app_id.strip(),
                    "playing": bool(parsed.get("playing", False)),
                }
    except Exception:
        pass
    finally:
        with _np_lock:
            _now_playing_ts = time.time()
            _now_playing_fetching = False


def get_media_state() -> dict:
    global _now_playing_fetching
    now = time.time()
    with _np_lock:
        if (now - _now_playing_ts > 2.5) and not _now_playing_fetching:
            _now_playing_fetching = True
            threading.Thread(target=_refresh_now_playing_async, daemon=True).start()
        np = dict(_now_playing_cache)

    vol, muted = get_volume_state()
    return {
        "title": np["title"],
        "artist": np["artist"],
        "app": np["app"],
        "playing": np["playing"],
        "volume": vol,
        "muted": muted,
    }
