"""
Windows Open-Window Enumerator, Native Icon Extractor (64x64 RGBA PNG),
and Focus/Minimize/Close Controller using pure ctypes + Pillow.
"""

import base64
import ctypes
from ctypes import wintypes
import hashlib
import io
from pathlib import Path
import threading

from PIL import Image

user32 = ctypes.windll.user32
kernel32 = ctypes.windll.kernel32
gdi32 = ctypes.windll.gdi32
shell32 = ctypes.windll.shell32
dwmapi = ctypes.windll.dwmapi

# 64-bit safe pointer/handle types
HWND = wintypes.HWND
HDC = wintypes.HDC
HICON = wintypes.HICON
HBITMAP = wintypes.HBITMAP
HANDLE = wintypes.HANDLE
LRESULT = ctypes.c_ssize_t

# Constants
GW_OWNER = 4
GWL_EXSTYLE = -20
WS_EX_TOOLWINDOW = 0x00000080
WS_EX_APPWINDOW = 0x00040000
WS_EX_NOACTIVATE = 0x08000000
DWMWA_CLOAKED = 14
PROCESS_QUERY_LIMITED_INFORMATION = 0x1000

WM_GETICON = 0x007F
ICON_SMALL = 0
ICON_BIG = 1
ICON_SMALL2 = 2
SMTO_ABORTIFHUNG = 0x0002
GCLP_HICON = -14
GCLP_HICONSM = -34
SHGFI_ICON = 0x000000100
SHGFI_LARGEICON = 0x000000000
DIB_RGB_COLORS = 0
BI_RGB = 0

SW_MINIMIZE = 6
SW_RESTORE = 9
WM_CLOSE = 0x0010

IGNORED_CLASSES = {
    "Progman",
    "WorkerW",
    "Shell_TrayWnd",
    "Shell_SecondaryTrayWnd",
    "Windows.UI.Core.CoreWindow",
}

APP_NAME_OVERRIDES = {
    "code": "VS Code",
    "msedge": "Edge",
    "chrome": "Chrome",
    "firefox": "Firefox",
    "brave": "Brave",
    "explorer": "Explorer",
    "windowsterminal": "Terminal",
    "wt": "Terminal",
    "powershell": "PowerShell",
    "pwsh": "PowerShell",
    "cmd": "CMD",
    "spotify": "Spotify",
    "discord": "Discord",
    "slack": "Slack",
    "notion": "Notion",
    "obsidian": "Obsidian",
    "vlc": "VLC",
    "steam": "Steam",
    "studio64": "Android Studio",
    "pycharm64": "PyCharm",
    "idea64": "IntelliJ",
    "phoneexperiencehost": "Phone Link",
}


class ICONINFO(ctypes.Structure):
    _fields_ = [
        ("fIcon", wintypes.BOOL),
        ("xHotspot", wintypes.DWORD),
        ("yHotspot", wintypes.DWORD),
        ("hbmMask", HBITMAP),
        ("hbmColor", HBITMAP),
    ]


class BITMAP(ctypes.Structure):
    _fields_ = [
        ("bmType", wintypes.LONG),
        ("bmWidth", wintypes.LONG),
        ("bmHeight", wintypes.LONG),
        ("bmWidthBytes", wintypes.LONG),
        ("bmPlanes", wintypes.WORD),
        ("bmBitsPixel", wintypes.WORD),
        ("bmBits", ctypes.c_void_p),
    ]


class BITMAPINFOHEADER(ctypes.Structure):
    _fields_ = [
        ("biSize", wintypes.DWORD),
        ("biWidth", wintypes.LONG),
        ("biHeight", wintypes.LONG),
        ("biPlanes", wintypes.WORD),
        ("biBitCount", wintypes.WORD),
        ("biCompression", wintypes.DWORD),
        ("biSizeImage", wintypes.DWORD),
        ("biXPelsPerMeter", wintypes.LONG),
        ("biYPelsPerMeter", wintypes.LONG),
        ("biClrUsed", wintypes.DWORD),
        ("biClrImportant", wintypes.DWORD),
    ]


class BITMAPINFO(ctypes.Structure):
    _fields_ = [
        ("bmiHeader", BITMAPINFOHEADER),
        ("bmiColors", wintypes.DWORD * 3),
    ]


class SHFILEINFOW(ctypes.Structure):
    _fields_ = [
        ("hIcon", HICON),
        ("iIcon", ctypes.c_int),
        ("dwAttributes", wintypes.DWORD),
        ("szDisplayName", wintypes.WCHAR * 260),
        ("szTypeName", wintypes.WCHAR * 80),
    ]


# Function signatures (64-bit safe)
WNDENUMPROC = ctypes.WINFUNCTYPE(wintypes.BOOL, HWND, wintypes.LPARAM)

user32.EnumWindows.argtypes = [WNDENUMPROC, wintypes.LPARAM]
user32.EnumWindows.restype = wintypes.BOOL
user32.EnumChildWindows.argtypes = [HWND, WNDENUMPROC, wintypes.LPARAM]
user32.EnumChildWindows.restype = wintypes.BOOL
user32.IsWindowVisible.argtypes = [HWND]
user32.IsWindowVisible.restype = wintypes.BOOL
user32.IsIconic.argtypes = [HWND]
user32.IsIconic.restype = wintypes.BOOL
user32.GetWindowTextLengthW.argtypes = [HWND]
user32.GetWindowTextLengthW.restype = ctypes.c_int
user32.GetWindowTextW.argtypes = [HWND, wintypes.LPWSTR, ctypes.c_int]
user32.GetWindowTextW.restype = ctypes.c_int
user32.GetClassNameW.argtypes = [HWND, wintypes.LPWSTR, ctypes.c_int]
user32.GetClassNameW.restype = ctypes.c_int
user32.GetWindow.argtypes = [HWND, wintypes.UINT]
user32.GetWindow.restype = HWND
user32.GetWindowLongW.argtypes = [HWND, ctypes.c_int]
user32.GetWindowLongW.restype = wintypes.LONG
user32.GetForegroundWindow.argtypes = []
user32.GetForegroundWindow.restype = HWND
user32.GetWindowThreadProcessId.argtypes = [HWND, ctypes.POINTER(wintypes.DWORD)]
user32.GetWindowThreadProcessId.restype = wintypes.DWORD
user32.SendMessageTimeoutW.argtypes = [
    HWND, wintypes.UINT, ctypes.c_size_t, ctypes.c_ssize_t,
    wintypes.UINT, wintypes.UINT, ctypes.POINTER(ctypes.c_size_t)
]
user32.SendMessageTimeoutW.restype = LRESULT
user32.GetClassLongPtrW.argtypes = [HWND, ctypes.c_int]
user32.GetClassLongPtrW.restype = ctypes.c_size_t
user32.GetIconInfo.argtypes = [HICON, ctypes.POINTER(ICONINFO)]
user32.GetIconInfo.restype = wintypes.BOOL
user32.DestroyIcon.argtypes = [HICON]
user32.DestroyIcon.restype = wintypes.BOOL
user32.ShowWindow.argtypes = [HWND, ctypes.c_int]
user32.ShowWindow.restype = wintypes.BOOL
user32.SetForegroundWindow.argtypes = [HWND]
user32.SetForegroundWindow.restype = wintypes.BOOL
user32.BringWindowToTop.argtypes = [HWND]
user32.BringWindowToTop.restype = wintypes.BOOL
user32.AllowSetForegroundWindow.argtypes = [wintypes.DWORD]
user32.AllowSetForegroundWindow.restype = wintypes.BOOL
user32.AttachThreadInput.argtypes = [wintypes.DWORD, wintypes.DWORD, wintypes.BOOL]
user32.AttachThreadInput.restype = wintypes.BOOL
user32.PostMessageW.argtypes = [HWND, wintypes.UINT, ctypes.c_size_t, ctypes.c_ssize_t]
user32.PostMessageW.restype = wintypes.BOOL
user32.GetDC.argtypes = [HWND]
user32.GetDC.restype = HDC
user32.ReleaseDC.argtypes = [HWND, HDC]
user32.ReleaseDC.restype = ctypes.c_int

kernel32.OpenProcess.argtypes = [wintypes.DWORD, wintypes.BOOL, wintypes.DWORD]
kernel32.OpenProcess.restype = HANDLE
kernel32.CloseHandle.argtypes = [HANDLE]
kernel32.CloseHandle.restype = wintypes.BOOL
kernel32.GetCurrentThreadId.argtypes = []
kernel32.GetCurrentThreadId.restype = wintypes.DWORD
kernel32.QueryFullProcessImageNameW.argtypes = [
    HANDLE, wintypes.DWORD, wintypes.LPWSTR, ctypes.POINTER(wintypes.DWORD)
]
kernel32.QueryFullProcessImageNameW.restype = wintypes.BOOL

gdi32.GetObjectW.argtypes = [HANDLE, ctypes.c_int, ctypes.c_void_p]
gdi32.GetObjectW.restype = ctypes.c_int
gdi32.GetDIBits.argtypes = [
    HDC, HBITMAP, wintypes.UINT, wintypes.UINT,
    ctypes.c_void_p, ctypes.POINTER(BITMAPINFO), wintypes.UINT
]
gdi32.GetDIBits.restype = ctypes.c_int
gdi32.DeleteObject.argtypes = [HANDLE]
gdi32.DeleteObject.restype = wintypes.BOOL

shell32.SHGetFileInfoW.argtypes = [
    wintypes.LPCWSTR, wintypes.DWORD, ctypes.POINTER(SHFILEINFOW),
    wintypes.UINT, wintypes.UINT
]
shell32.SHGetFileInfoW.restype = ctypes.c_size_t

dwmapi.DwmGetWindowAttribute.argtypes = [
    HWND, wintypes.DWORD, ctypes.c_void_p, wintypes.DWORD
]
dwmapi.DwmGetWindowAttribute.restype = ctypes.HRESULT

_icon_cache: dict[str, str] = {}
_cache_lock = threading.Lock()


def _get_window_text(hwnd: int) -> str:
    length = user32.GetWindowTextLengthW(hwnd)
    if length <= 0:
        return ""
    buf = ctypes.create_unicode_buffer(length + 1)
    user32.GetWindowTextW(hwnd, buf, length + 1)
    return buf.value.strip()


def _get_class_name(hwnd: int) -> str:
    buf = ctypes.create_unicode_buffer(256)
    user32.GetClassNameW(hwnd, buf, 256)
    return buf.value


def _is_cloaked(hwnd: int) -> bool:
    cloaked = wintypes.DWORD(0)
    hr = dwmapi.DwmGetWindowAttribute(
        hwnd, DWMWA_CLOAKED, ctypes.byref(cloaked), ctypes.sizeof(cloaked)
    )
    return hr == 0 and cloaked.value != 0


def _get_process_path_for_pid(pid: int) -> str:
    if not pid:
        return ""
    proc = kernel32.OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, False, pid)
    if not proc:
        return ""
    try:
        size = wintypes.DWORD(1024)
        buf = ctypes.create_unicode_buffer(1024)
        if kernel32.QueryFullProcessImageNameW(proc, 0, buf, ctypes.byref(size)):
            return buf.value
        return ""
    finally:
        kernel32.CloseHandle(proc)


def _get_exe_path(hwnd: int) -> str:
    pid = wintypes.DWORD(0)
    user32.GetWindowThreadProcessId(hwnd, ctypes.byref(pid))
    path = _get_process_path_for_pid(pid.value)

    if path.lower().endswith("applicationframehost.exe"):
        child_paths: list[str] = []

        @WNDENUMPROC
        def _child_cb(child_hwnd, _lparam):
            cpid = wintypes.DWORD(0)
            user32.GetWindowThreadProcessId(child_hwnd, ctypes.byref(cpid))
            if cpid.value and cpid.value != pid.value:
                cpath = _get_process_path_for_pid(cpid.value)
                if cpath and not cpath.lower().endswith("applicationframehost.exe"):
                    child_paths.append(cpath)
                    return False
            return True

        user32.EnumChildWindows(hwnd, _child_cb, 0)
        if child_paths:
            return child_paths[0]
    return path


def _friendly_app_name(exe_path: str, title: str) -> str:
    if exe_path:
        stem = Path(exe_path).stem
        key = stem.lower()
        if key in APP_NAME_OVERRIDES:
            return APP_NAME_OVERRIDES[key]
        return stem.replace("_", " ").strip().title()
    return title[:24]


def _extract_hicon_png_base64(hicon: int) -> str | None:
    if not hicon:
        return None
    info = ICONINFO()
    if not user32.GetIconInfo(hicon, ctypes.byref(info)):
        return None

    hdc = user32.GetDC(None)
    try:
        bmp = BITMAP()
        target_bmp = info.hbmColor or info.hbmMask
        if not target_bmp or not gdi32.GetObjectW(target_bmp, ctypes.sizeof(BITMAP), ctypes.byref(bmp)):
            return None

        w = abs(bmp.bmWidth)
        h = abs(bmp.bmHeight)
        if w <= 0 or h <= 0 or w > 512 or h > 512:
            return None

        bmi = BITMAPINFO()
        bmi.bmiHeader.biSize = ctypes.sizeof(BITMAPINFOHEADER)
        bmi.bmiHeader.biWidth = w
        bmi.bmiHeader.biHeight = -h  # top-down DIB
        bmi.bmiHeader.biPlanes = 1
        bmi.bmiHeader.biBitCount = 32
        bmi.bmiHeader.biCompression = BI_RGB

        buf_size = w * h * 4
        pixels = (ctypes.c_ubyte * buf_size)()

        if info.hbmColor:
            lines = gdi32.GetDIBits(hdc, info.hbmColor, 0, h, pixels, ctypes.byref(bmi), DIB_RGB_COLORS)
            if lines <= 0:
                return None
            raw = bytes(pixels)
            # Check if alpha channel is completely zero (legacy icon without alpha)
            has_alpha = any(raw[i] != 0 for i in range(3, len(raw), 4))
            img = Image.frombuffer("RGBA", (w, h), raw, "raw", "BGRA", 0, 1).copy()
            if not has_alpha and info.hbmMask:
                mask_pixels = (ctypes.c_ubyte * buf_size)()
                if gdi32.GetDIBits(hdc, info.hbmMask, 0, h, mask_pixels, ctypes.byref(bmi), DIB_RGB_COLORS) > 0:
                    mask_raw = bytes(mask_pixels)
                    alpha_bytes = bytes(0 if mask_raw[i] > 0 else 255 for i in range(0, len(mask_raw), 4))
                    alpha_img = Image.frombytes("L", (w, h), alpha_bytes)
                    img.putalpha(alpha_img)
        else:
            # Monochrome icon
            lines = gdi32.GetDIBits(hdc, info.hbmMask, 0, h, pixels, ctypes.byref(bmi), DIB_RGB_COLORS)
            if lines <= 0:
                return None
            img = Image.frombuffer("RGBA", (w, h), bytes(pixels), "raw", "BGRA", 0, 1).copy()

        if img.size != (64, 64):
            img = img.resize((64, 64), Image.Resampling.LANCZOS)

        out = io.BytesIO()
        img.save(out, format="PNG", optimize=True)
        return base64.b64encode(out.getvalue()).decode("ascii")
    except Exception:
        return None
    finally:
        if hdc:
            user32.ReleaseDC(None, hdc)
        if info.hbmColor:
            gdi32.DeleteObject(info.hbmColor)
        if info.hbmMask:
            gdi32.DeleteObject(info.hbmMask)


def _get_window_hicon(hwnd: int, exe_path: str) -> tuple[int, bool]:
    """Returns (hicon, should_destroy)."""
    res = ctypes.c_size_t(0)
    for icon_type in (ICON_BIG, ICON_SMALL2, ICON_SMALL):
        if user32.SendMessageTimeoutW(
            hwnd, WM_GETICON, icon_type, 0, SMTO_ABORTIFHUNG, 80, ctypes.byref(res)
        ) and res.value:
            return res.value, False

    for cls_idx in (GCLP_HICON, GCLP_HICONSM):
        h = user32.GetClassLongPtrW(hwnd, cls_idx)
        if h:
            return h, False

    if exe_path:
        shinfo = SHFILEINFOW()
        if shell32.SHGetFileInfoW(
            exe_path, 0, ctypes.byref(shinfo), ctypes.sizeof(SHFILEINFOW),
            SHGFI_ICON | SHGFI_LARGEICON
        ) and shinfo.hIcon:
            return shinfo.hIcon, True

    return 0, False


def get_icon_base64(icon_key: str, hwnd: int | None = None, exe_path: str = "") -> str | None:
    with _cache_lock:
        if icon_key in _icon_cache:
            return _icon_cache[icon_key]

    if hwnd is None:
        return None

    hicon, owned = _get_window_hicon(hwnd, exe_path)
    if not hicon:
        return None
    try:
        b64 = _extract_hicon_png_base64(hicon)
    finally:
        if owned:
            user32.DestroyIcon(hicon)

    if b64:
        with _cache_lock:
            _icon_cache[icon_key] = b64
    return b64


def list_open_windows() -> list[dict]:
    fg_hwnd = user32.GetForegroundWindow()
    results: list[dict] = []

    @WNDENUMPROC
    def _enum_cb(hwnd, _lparam):
        if not user32.IsWindowVisible(hwnd):
            return True
        if user32.GetWindow(hwnd, GW_OWNER):
            return True

        ex_style = user32.GetWindowLongW(hwnd, GWL_EXSTYLE)
        if (ex_style & (WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE)) and not (ex_style & WS_EX_APPWINDOW):
            return True

        title = _get_window_text(hwnd)
        if not title:
            return True

        cls_name = _get_class_name(hwnd)
        if cls_name in IGNORED_CLASSES:
            return True

        if _is_cloaked(hwnd):
            return True

        exe_path = _get_exe_path(hwnd)
        key_seed = exe_path.lower() if exe_path else f"hwnd:{hwnd}"
        icon_key = hashlib.sha1(key_seed.encode("utf-8", errors="ignore")).hexdigest()[:12]

        # Pre-warm icon cache in memory if not yet cached
        with _cache_lock:
            cached = icon_key in _icon_cache
        if not cached:
            get_icon_base64(icon_key, hwnd=hwnd, exe_path=exe_path)

        results.append({
            "hwnd": int(hwnd),
            "title": title,
            "app": _friendly_app_name(exe_path, title),
            "iconKey": icon_key,
            "active": bool(hwnd == fg_hwnd),
            "minimized": bool(user32.IsIconic(hwnd)),
        })
        return True

    user32.EnumWindows(_enum_cb, 0)
    return results


def get_cached_icon(icon_key: str) -> str | None:
    with _cache_lock:
        return _icon_cache.get(icon_key)


def perform_window_action(hwnd: int, action: str) -> bool:
    if not hwnd:
        return False
    if action == "minimize":
        return bool(user32.ShowWindow(hwnd, SW_MINIMIZE))
    if action == "close":
        return bool(user32.PostMessageW(hwnd, WM_CLOSE, 0, 0))
    if action == "focus":
        if user32.IsIconic(hwnd):
            user32.ShowWindow(hwnd, SW_RESTORE)
        fg_hwnd = user32.GetForegroundWindow()
        fg_tid = user32.GetWindowThreadProcessId(fg_hwnd, None) if fg_hwnd else 0
        cur_tid = kernel32.GetCurrentThreadId()
        attached = False
        try:
            if fg_tid and fg_tid != cur_tid:
                attached = bool(user32.AttachThreadInput(cur_tid, fg_tid, True))
            user32.AllowSetForegroundWindow(-1)
            user32.BringWindowToTop(hwnd)
            return bool(user32.SetForegroundWindow(hwnd))
        finally:
            if attached:
                user32.AttachThreadInput(cur_tid, fg_tid, False)
    return False
