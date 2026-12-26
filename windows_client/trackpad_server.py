"""
OLED Trackpad - Ultra-Low Latency Windows Companion Server & System Tray App
Supports:
  1. Wi-Fi Mode: UDP streaming (2-4ms latency) + Auto-Discovery
  2. USB Cable Mode: Sub-millisecond TCP streaming via 'adb reverse tcp:8989 tcp:8989'
  3. System Tray Icon with live connection status, IP copy, startup toggle, and Open Whisper safe mode
"""

import os
import sys
import time
import json
import socket
import struct
import ctypes
from ctypes import wintypes
import threading
import subprocess
from pathlib import Path

import media_controller
import updater
import window_manager

# Windows API for direct low-overhead input injection
user32 = ctypes.windll.user32
user32.mouse_event.argtypes = [wintypes.DWORD, ctypes.c_long, ctypes.c_long, ctypes.c_long, ctypes.c_ulonglong]
user32.mouse_event.restype = None
user32.keybd_event.argtypes = [wintypes.BYTE, wintypes.BYTE, wintypes.DWORD, ctypes.c_ulonglong]
user32.keybd_event.restype = None
user32.SetCursorPos.argtypes = [ctypes.c_int, ctypes.c_int]
user32.SetCursorPos.restype = wintypes.BOOL

# SendInput structures for robust Unicode character injection
class KEYBDINPUT(ctypes.Structure):
    _fields_ = [
        ("wVk", wintypes.WORD),
        ("wScan", wintypes.WORD),
        ("dwFlags", wintypes.DWORD),
        ("time", wintypes.DWORD),
        ("dwExtraInfo", ctypes.c_ulonglong)
    ]

class MOUSEINPUT(ctypes.Structure):
    _fields_ = [
        ("dx", wintypes.LONG),
        ("dy", wintypes.LONG),
        ("mouseData", wintypes.DWORD),
        ("dwFlags", wintypes.DWORD),
        ("time", wintypes.DWORD),
        ("dwExtraInfo", ctypes.c_ulonglong)
    ]

class HARDWAREINPUT(ctypes.Structure):
    _fields_ = [
        ("uMsg", wintypes.DWORD),
        ("wParamL", wintypes.WORD),
        ("wParamH", wintypes.WORD)
    ]

class INPUT_UNION(ctypes.Union):
    _fields_ = [("ki", KEYBDINPUT), ("mi", MOUSEINPUT), ("hi", HARDWAREINPUT)]

class INPUT(ctypes.Structure):
    _anonymous_ = ("_u",)
    _fields_ = [("type", wintypes.DWORD), ("_u", INPUT_UNION)]

INPUT_KEYBOARD = 1
KEYEVENTF_KEYUP = 0x0002
KEYEVENTF_UNICODE = 0x0004

user32.SendInput.argtypes = [wintypes.UINT, ctypes.POINTER(INPUT), ctypes.c_int]
user32.SendInput.restype = wintypes.UINT

def send_unicode_char(ch):
    if ch == '\n' or ch == '\r':
        user32.keybd_event(VK_RETURN, 0, 0, 0)
        time.sleep(0.005)
        user32.keybd_event(VK_RETURN, 0, KEYEVENTF_KEYUP, 0)
        return
    elif ch == '\t':
        user32.keybd_event(VK_TAB, 0, 0, 0)
        time.sleep(0.005)
        user32.keybd_event(VK_TAB, 0, KEYEVENTF_KEYUP, 0)
        return
    elif ch == '\b':
        user32.keybd_event(VK_BACK, 0, 0, 0)
        time.sleep(0.005)
        user32.keybd_event(VK_BACK, 0, KEYEVENTF_KEYUP, 0)
        return

    # Decompose into 16-bit UTF-16 LE code units.
    # BMP characters (<= 0xFFFF) produce 1 16-bit WORD.
    # Non-BMP characters (such as emojis U+10000..U+10FFFF) produce 2 16-bit WORDs (surrogate pair: high + low).
    utf16_bytes = ch.encode('utf-16le')
    num_units = len(utf16_bytes) // 2
    code_units = struct.unpack(f"<{num_units}H", utf16_bytes)

    inputs = []
    for cu in code_units:
        inp_down = INPUT(type=INPUT_KEYBOARD)
        inp_down.ki = KEYBDINPUT(wVk=0, wScan=cu, dwFlags=KEYEVENTF_UNICODE, time=0, dwExtraInfo=0)
        inputs.append(inp_down)

        inp_up = INPUT(type=INPUT_KEYBOARD)
        inp_up.ki = KEYBDINPUT(wVk=0, wScan=cu, dwFlags=KEYEVENTF_UNICODE | KEYEVENTF_KEYUP, time=0, dwExtraInfo=0)
        inputs.append(inp_up)

    if inputs:
        input_array = (INPUT * len(inputs))(*inputs)
        user32.SendInput(len(inputs), input_array, ctypes.sizeof(INPUT))

def send_unicode_text(text):
    if not text:
        return
    for ch in text:
        send_unicode_char(ch)
        time.sleep(0.001)

# Mouse event flags
MOUSEEVENTF_MOVE = 0x0001
MOUSEEVENTF_LEFTDOWN = 0x0002
MOUSEEVENTF_LEFTUP = 0x0004
MOUSEEVENTF_RIGHTDOWN = 0x0008
MOUSEEVENTF_RIGHTUP = 0x0010
MOUSEEVENTF_MIDDLEDOWN = 0x0020
MOUSEEVENTF_MIDDLEUP = 0x0040
MOUSEEVENTF_WHEEL = 0x0800
MOUSEEVENTF_HWHEEL = 0x1000

# Virtual Key Codes
KEYEVENTF_KEYUP = 0x0002
VK_LWIN = 0x5B
VK_TAB = 0x09
VK_CONTROL = 0x11
VK_MENU = 0x12  # ALT
VK_SHIFT = 0x10
VK_D = 0x44
VK_LEFT = 0x25
VK_RIGHT = 0x27
VK_UP = 0x26
VK_DOWN = 0x28
VK_RETURN = 0x0D
VK_ESCAPE = 0x1B
VK_BACK = 0x08
VK_SPACE = 0x20
VK_OEM_2 = 0xBF  # Forward Slash '/'
VK_C = 0x43
VK_V = 0x56

# Packet Types
PKT_MOVE = 1
PKT_WHEEL = 2
PKT_CLICK = 3
PKT_SHORTCUT = 4
PKT_STYLUS = 5
PKT_KEY = 7
PKT_TEXT = 8
PKT_GAMEPAD = 9
PKT_RUMBLE = 10
PKT_MEDIA_CMD = 11
PKT_RPC = 12

# Active client handles for bidirectional feedback (e.g. game force-feedback rumble & RPC)
active_udp_sock = None
active_client_addr = None
tcp_clients_lock = threading.Lock()
tcp_clients: dict[socket.socket, threading.Lock] = {}


def send_tcp_packet(conn: socket.socket, pkt: bytes) -> bool:
    with tcp_clients_lock:
        lock = tcp_clients.get(conn)
    if lock is None:
        return False
    try:
        with lock:
            conn.sendall(pkt)
        return True
    except Exception:
        return False


def send_rpc_reply(conn: socket.socket, payload: dict) -> bool:
    raw = json.dumps(payload, separators=(",", ":")).encode("utf-8")
    pkt = struct.pack(">BI", PKT_RPC, len(raw)) + raw
    return send_tcp_packet(conn, pkt)


def vigem_notification_callback(client, target, large_motor, small_motor, led_number, user_data):
    """Sends XInput force-feedback rumble to the phone over UDP/TCP."""
    pkt = struct.pack(">BBB", PKT_RUMBLE, large_motor, small_motor)
    with tcp_clients_lock:
        conns = list(tcp_clients.keys())
    for conn in conns:
        send_tcp_packet(conn, pkt)
    if active_client_addr and active_udp_sock:
        try:
            active_udp_sock.sendto(pkt, active_client_addr)
        except Exception:
            pass

# Virtual Gamepad Support (XInput / Xbox 360 emulation via vgamepad)
try:
    import vgamepad as vg
    virtual_gamepad = vg.VX360Gamepad()
    has_vgamepad = True
    virtual_gamepad.update()
    print("[+] Virtual Xbox 360 controller emulation loaded (via vgamepad)")
    try:
        virtual_gamepad.register_notification(callback_function=vigem_notification_callback)
        print("[+] Force-feedback rumble notification callback registered")
    except Exception as e:
        print(f"[*] Rumble notification notice: {e}")
except Exception as e:
    virtual_gamepad = None
    has_vgamepad = False

# Keyboard fallback state for racing / gamepad controls
gamepad_kb_state = {
    "throttle": False,
    "brake": False,
    "steer_left": False,
    "steer_right": False,
    "handbrake": False,
    "nitro": False,
    "shift_up": False,
    "shift_down": False
}

VK_W = 0x57
VK_S = 0x53
VK_A = 0x41
VK_D = 0x44
VK_E = 0x45
VK_Q = 0x51

def handle_gamepad_packet(data):
    if len(data) >= 9:
        _, stick_x, stick_y, throttle, brake, buttons = struct.unpack(">BhhBBH", data[:9])
    elif len(data) >= 7:
        _, stick_x, throttle, brake, buttons = struct.unpack(">BhBBH", data[:7])
        stick_y = 0
    else:
        return

    if has_vgamepad and virtual_gamepad:
        # Full 2D Left Joystick: X (-32767 to 32767) and Y (-32767 to 32767)
        virtual_gamepad.left_joystick(x_value=stick_x, y_value=stick_y)
        # Throttle mapped to Right Trigger (0 to 255)
        virtual_gamepad.right_trigger(value=throttle)
        # Brake mapped to Left Trigger (0 to 255)
        virtual_gamepad.left_trigger(value=brake)

        # Buttons bitmask
        btn_map = [
            (0x0001, vg.XUSB_BUTTON.XUSB_GAMEPAD_A),
            (0x0002, vg.XUSB_BUTTON.XUSB_GAMEPAD_B),
            (0x0004, vg.XUSB_BUTTON.XUSB_GAMEPAD_X),
            (0x0008, vg.XUSB_BUTTON.XUSB_GAMEPAD_Y),
            (0x0010, vg.XUSB_BUTTON.XUSB_GAMEPAD_LEFT_SHOULDER),
            (0x0020, vg.XUSB_BUTTON.XUSB_GAMEPAD_RIGHT_SHOULDER),
            (0x0100, vg.XUSB_BUTTON.XUSB_GAMEPAD_BACK),
            (0x0200, vg.XUSB_BUTTON.XUSB_GAMEPAD_START),
        ]
        for mask, xbtn in btn_map:
            if buttons & mask:
                virtual_gamepad.press_button(button=xbtn)
            else:
                virtual_gamepad.release_button(button=xbtn)
        virtual_gamepad.update()
    else:
        # Keyboard fallback mode (WASD + Space + Shift + Q/E)
        want_throttle = throttle > 50 or stick_y > 8000
        want_brake = brake > 50 or stick_y < -8000
        want_left = stick_x < -8000
        want_right = stick_x > 8000
        want_handbrake = (buttons & 0x0400) != 0
        want_nitro = (buttons & 0x0800) != 0
        want_shift_up = (buttons & 0x0020) != 0
        want_shift_down = (buttons & 0x0010) != 0

        def sync_key(key_vk, current_flag_name, desired_state):
            if desired_state != gamepad_kb_state[current_flag_name]:
                flags = 0 if desired_state else KEYEVENTF_KEYUP
                user32.keybd_event(key_vk, 0, flags, 0)
                gamepad_kb_state[current_flag_name] = desired_state

        sync_key(VK_W, "throttle", want_throttle)
        sync_key(VK_S, "brake", want_brake)
        sync_key(VK_A, "steer_left", want_left)
        sync_key(VK_D, "steer_right", want_right)
        sync_key(VK_SPACE, "handbrake", want_handbrake)
        sync_key(VK_SHIFT, "nitro", want_nitro)
        sync_key(VK_E, "shift_up", want_shift_up)
        sync_key(VK_Q, "shift_down", want_shift_down)

# Shortcut IDs
SHORTCUT_WIN_TAB = 1
SHORTCUT_WIN_D = 2
SHORTCUT_DESKTOP_LEFT = 3
SHORTCUT_DESKTOP_RIGHT = 4
SHORTCUT_ZOOM = 5
SHORTCUT_MIC_TOGGLE = 6
SHORTCUT_ALTTAB_START = 7
SHORTCUT_ALTTAB_STEP = 8
SHORTCUT_ALTTAB_END = 9

is_alt_held = False
last_alt_hold_time = 0.0

stylus_was_down = False
stylus_barrel_was_down = False

PORT = 8989
screen_w = user32.GetSystemMetrics(0)
screen_h = user32.GetSystemMetrics(1)

# Global State
stats = {
    "pkt_count": 0,
    "last_mode": "Idle",
    "last_stat_time": time.time(),
    "last_pkt_time": 0.0,
    "current_hz": 0.0,
    "client_ip": None,
    "status_text": "Waiting for phone..."
}

config = {
    "open_whisper_safe_mode": True  # Prevent Ctrl+Win shortcut conflict
}

tray_icon = None

def get_local_ip():
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(('8.8.8.8', 80))
        ip = s.getsockname()[0]
        s.close()
        if ip and not ip.startswith("127."):
            return ip
    except Exception:
        pass
    try:
        host = socket.gethostname()
        for ip in socket.gethostbyname_ex(host)[2]:
            if not ip.startswith("127.") and not ip.startswith("169.254."):
                return ip
    except Exception:
        pass
    return "127.0.0.1"

def get_broadcast_addresses():
    """Computes all possible broadcast addresses for the local networks."""
    addrs = {"255.255.255.255"}
    try:
        ip = get_local_ip()
        if ip and ip != "127.0.0.1":
            parts = ip.split(".")
            if len(parts) == 4:
                addrs.add(f"{parts[0]}.{parts[1]}.{parts[2]}.255")
    except Exception:
        pass
    return list(addrs)

def run_udp_beacon(port):
    """Periodically broadcasts a discovery announcement so phones on the network can discover the PC immediately."""
    b_sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    b_sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    b_sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    while True:
        try:
            now = time.time()
            # Broadcast announcement beacon every 2 seconds when idle
            if stats["last_mode"] != "Wi-Fi" or (now - stats["last_pkt_time"] > 3.0):
                beacon_msg = f"TRACKPAD_BEACON:{HOSTNAME}:{port}".encode("utf-8")
                for b_addr in get_broadcast_addresses():
                    try:
                        b_sock.sendto(beacon_msg, (b_addr, port))
                    except Exception:
                        pass
        except Exception:
            pass
        time.sleep(2.0)

LOCAL_IP = get_local_ip()
HOSTNAME = socket.gethostname()

def copy_to_clipboard(text):
    try:
        subprocess.run(["clip"], input=text.encode("utf-16le"), check=True)
        return True
    except Exception as e:
        print(f"Failed to copy to clipboard: {e}")
        return False

def get_startup_shortcut_path():
    appdata = os.environ.get("APPDATA")
    if not appdata:
        return None
    startup_dir = Path(appdata) / r"Microsoft\Windows\Start Menu\Programs\Startup"
    return startup_dir / "OLEDTrackpad.vbs"

def is_startup_enabled():
    path = get_startup_shortcut_path()
    return path.exists() if path else False

def toggle_startup():
    path = get_startup_shortcut_path()
    if not path:
        return
    if path.exists():
        try:
            path.unlink()
            print("[+] Removed from Windows Startup")
        except Exception as e:
            print(f"[!] Error removing startup shortcut: {e}")
    else:
        try:
            current_script = Path(__file__).resolve()
            vbs_content = f'Set WshShell = CreateObject("WScript.Shell")\r\nWshShell.Run "pythonw \""{current_script}\"\"", 0, False\r\n'
            path.write_text(vbs_content, encoding="utf-8")
            print("[+] Added to Windows Startup")
        except Exception as e:
            print(f"[!] Error creating startup shortcut: {e}")

def release_alt_tab_if_needed():
    global is_alt_held
    if is_alt_held:
        user32.keybd_event(VK_MENU, 0, KEYEVENTF_KEYUP, 0)
        is_alt_held = False
        print("[*] Released held Alt key")

def send_key_combo(keys, hold_duration=0.03):
    for k in keys:
        user32.keybd_event(k, 0, 0, 0)
    time.sleep(hold_duration)
    for k in reversed(keys):
        user32.keybd_event(k, 0, KEYEVENTF_KEYUP, 0)

def handle_packet(data, mode_name, client_ip=None):
    global stats, is_alt_held, last_alt_hold_time
    if not data:
        return

    pkt_type = data[0]

    if pkt_type == PKT_MOVE and len(data) >= 6:
        _, buttons, dx, dy = struct.unpack(">BBhh", data[:6])
        user32.mouse_event(MOUSEEVENTF_MOVE, dx, dy, 0, 0)

    elif pkt_type == PKT_WHEEL and len(data) >= 5:
        _, v_wheel, h_wheel = struct.unpack(">Bhh", data[:5])
        if v_wheel != 0:
            user32.mouse_event(MOUSEEVENTF_WHEEL, 0, 0, int(v_wheel * 25), 0)
        if h_wheel != 0:
            user32.mouse_event(MOUSEEVENTF_HWHEEL, 0, 0, int(h_wheel * 25), 0)

    elif pkt_type == PKT_CLICK and len(data) >= 3:
        _, btn, action = struct.unpack(">BBB", data[:3])
        if btn == 1:
            flag = MOUSEEVENTF_LEFTDOWN if action == 1 else MOUSEEVENTF_LEFTUP
            user32.mouse_event(flag, 0, 0, 0, 0)
        elif btn == 2:
            flag = MOUSEEVENTF_RIGHTDOWN if action == 1 else MOUSEEVENTF_RIGHTUP
            user32.mouse_event(flag, 0, 0, 0, 0)
        elif btn == 4:
            flag = MOUSEEVENTF_MIDDLEDOWN if action == 1 else MOUSEEVENTF_MIDDLEUP
            user32.mouse_event(flag, 0, 0, 0, 0)

    elif pkt_type == PKT_SHORTCUT and len(data) >= 2:
        _, shortcut_id = struct.unpack(">BB", data[:2])
        if shortcut_id == SHORTCUT_WIN_TAB:
            send_key_combo([VK_LWIN, VK_TAB])
        elif shortcut_id == SHORTCUT_WIN_D:
            send_key_combo([VK_LWIN, VK_D])
        elif shortcut_id == SHORTCUT_DESKTOP_LEFT:
            if config["open_whisper_safe_mode"]:
                send_key_combo([VK_MENU, VK_TAB])
            else:
                send_key_combo([VK_LWIN, VK_CONTROL, VK_LEFT])
        elif shortcut_id == SHORTCUT_DESKTOP_RIGHT:
            if config["open_whisper_safe_mode"]:
                send_key_combo([VK_MENU, VK_TAB])
            else:
                send_key_combo([VK_LWIN, VK_CONTROL, VK_RIGHT])
        elif shortcut_id == SHORTCUT_ZOOM and len(data) >= 4:
            _, _, zoom_delta = struct.unpack(">BBh", data[:4])
            user32.keybd_event(VK_CONTROL, 0, 0, 0)
            user32.mouse_event(MOUSEEVENTF_WHEEL, 0, 0, int(zoom_delta * 40), 0)
            user32.keybd_event(VK_CONTROL, 0, KEYEVENTF_KEYUP, 0)
        elif shortcut_id == SHORTCUT_MIC_TOGGLE:
            # Intended specifically for Open Whisper mic dictation toggle
            send_key_combo([VK_CONTROL, VK_LWIN], hold_duration=0.04)
            print("[*] Mic Toggle (Ctrl+Win) triggered")
        elif shortcut_id == SHORTCUT_ALTTAB_START:
            release_alt_tab_if_needed()
            user32.keybd_event(VK_MENU, 0, 0, 0)
            user32.keybd_event(VK_TAB, 0, 0, 0)
            time.sleep(0.02)
            user32.keybd_event(VK_TAB, 0, KEYEVENTF_KEYUP, 0)
            is_alt_held = True
            last_alt_hold_time = time.time()
            print("[*] Alt-Tab Scrubber Started (Alt held)")
        elif shortcut_id == SHORTCUT_ALTTAB_STEP:
            direction = 1
            if len(data) >= 4:
                _, _, step_dir = struct.unpack(">BBh", data[:4])
                direction = step_dir
            if not is_alt_held:
                user32.keybd_event(VK_MENU, 0, 0, 0)
                is_alt_held = True
            last_alt_hold_time = time.time()
            if direction > 0:
                user32.keybd_event(VK_TAB, 0, 0, 0)
                time.sleep(0.015)
                user32.keybd_event(VK_TAB, 0, KEYEVENTF_KEYUP, 0)
            else:
                user32.keybd_event(VK_SHIFT, 0, 0, 0)
                user32.keybd_event(VK_TAB, 0, 0, 0)
                time.sleep(0.015)
                user32.keybd_event(VK_TAB, 0, KEYEVENTF_KEYUP, 0)
                user32.keybd_event(VK_SHIFT, 0, KEYEVENTF_KEYUP, 0)
        elif shortcut_id == SHORTCUT_ALTTAB_END:
            release_alt_tab_if_needed()
            print("[*] Alt-Tab Scrubber Committed (Alt released)")

    elif pkt_type == PKT_STYLUS and len(data) >= 8:
        global stylus_was_down, stylus_barrel_was_down
        _, norm_x, norm_y, pressure, flags = struct.unpack(">BHHHB", data[:8])
        abs_x = int((norm_x / 65535.0) * screen_w)
        abs_y = int((norm_y / 65535.0) * screen_h)
        user32.SetCursorPos(abs_x, abs_y)

        is_down = (flags & 0x01) != 0
        is_barrel = (flags & 0x02) != 0

        if is_down and not stylus_was_down:
            if is_barrel:
                user32.mouse_event(MOUSEEVENTF_RIGHTDOWN, 0, 0, 0, 0)
                stylus_barrel_was_down = True
            else:
                user32.mouse_event(MOUSEEVENTF_LEFTDOWN, 0, 0, 0, 0)
                stylus_barrel_was_down = False
            stylus_was_down = True
        elif not is_down and stylus_was_down:
            if stylus_barrel_was_down:
                user32.mouse_event(MOUSEEVENTF_RIGHTUP, 0, 0, 0, 0)
            else:
                user32.mouse_event(MOUSEEVENTF_LEFTUP, 0, 0, 0, 0)
            stylus_was_down = False
            stylus_barrel_was_down = False

    elif pkt_type == PKT_KEY and len(data) >= 4:
        _, mods, vk = struct.unpack(">BBh", data[:4])
        # Modifiers: 1 = Ctrl, 2 = Shift, 4 = Alt, 8 = Win
        if mods & 1: user32.keybd_event(VK_CONTROL, 0, 0, 0)
        if mods & 2: user32.keybd_event(VK_SHIFT, 0, 0, 0)
        if mods & 4: user32.keybd_event(VK_MENU, 0, 0, 0)
        if mods & 8: user32.keybd_event(VK_LWIN, 0, 0, 0)

        user32.keybd_event(vk, 0, 0, 0)
        time.sleep(0.015)
        user32.keybd_event(vk, 0, KEYEVENTF_KEYUP, 0)

        if mods & 8: user32.keybd_event(VK_LWIN, 0, KEYEVENTF_KEYUP, 0)
        if mods & 4: user32.keybd_event(VK_MENU, 0, KEYEVENTF_KEYUP, 0)
        if mods & 2: user32.keybd_event(VK_SHIFT, 0, KEYEVENTF_KEYUP, 0)
        if mods & 1: user32.keybd_event(VK_CONTROL, 0, KEYEVENTF_KEYUP, 0)

    elif pkt_type == PKT_TEXT and len(data) >= 3:
        _, text_len = struct.unpack(">BH", data[:3])
        if len(data) >= 3 + text_len:
            text = data[3:3+text_len].decode("utf-8", errors="ignore")
            send_unicode_text(text)

    elif pkt_type == PKT_GAMEPAD and len(data) >= 7:
        handle_gamepad_packet(data)

    elif pkt_type == PKT_MEDIA_CMD and len(data) >= 3:
        _, cmd_id, val = struct.unpack(">BBB", data[:3])
        media_controller.handle_media_command(cmd_id, val)

    now = time.time()
    stats["pkt_count"] += 1
    stats["last_mode"] = mode_name
    stats["last_pkt_time"] = now
    if client_ip:
        stats["client_ip"] = client_ip

    if now - stats["last_stat_time"] >= 1.0:
        stats["current_hz"] = stats["pkt_count"] / (now - stats["last_stat_time"])
        stats["status_text"] = f"Streaming via {mode_name} ({stats['current_hz']:.0f} Hz)"
        stats["pkt_count"] = 0
        stats["last_stat_time"] = now

        if tray_icon:
            tray_icon.title = f"OLED Trackpad: {stats['status_text']}"

def handle_rpc_request(conn: socket.socket, raw_bytes: bytes):
    try:
        req = json.loads(raw_bytes.decode("utf-8"))
    except Exception:
        return
    req_type = req.get("type")
    if req_type == "list_windows":
        windows = window_manager.list_open_windows()
        send_rpc_reply(conn, {"type": "windows_list", "windows": windows})
    elif req_type == "get_icon":
        key = str(req.get("key", ""))
        b64 = window_manager.get_cached_icon(key)
        if b64:
            send_rpc_reply(conn, {"type": "icon_data", "key": key, "pngBase64": b64})
    elif req_type == "window_action":
        hwnd = int(req.get("hwnd", 0))
        action = str(req.get("action", "focus"))
        window_manager.perform_window_action(hwnd, action)
        time.sleep(0.06)
        windows = window_manager.list_open_windows()
        send_rpc_reply(conn, {"type": "windows_list", "windows": windows})
    elif req_type == "get_media_state":
        state = media_controller.get_media_state()
        send_rpc_reply(conn, {"type": "media_state", **state})
    elif req_type == "set_volume":
        level = int(req.get("level", 50))
        media_controller.set_volume(level)
        state = media_controller.get_media_state()
        send_rpc_reply(conn, {"type": "media_state", **state})
    elif req_type == "toggle_mute":
        media_controller.toggle_mute()
        state = media_controller.get_media_state()
        send_rpc_reply(conn, {"type": "media_state", **state})


# TCP Server for USB Cable Mode (ADB reverse) & Wi-Fi Control RPC
def tcp_client_handler(conn, addr):
    global stats
    with tcp_clients_lock:
        tcp_clients[conn] = threading.Lock()
    print(f"\n[+] TCP client connected from {addr[0]}:{addr[1]}")
    conn.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
    if addr[0] in ("127.0.0.1", "::1"):
        stats["status_text"] = f"Connected via USB ({addr[0]})"
        stats["last_mode"] = "USB Cable"
        if tray_icon:
            tray_icon.title = "OLED Trackpad: Connected via USB"

    lengths = {
        PKT_MOVE: 6,
        PKT_WHEEL: 5,
        PKT_CLICK: 3,
        PKT_SHORTCUT: 4,
        PKT_STYLUS: 8,
        PKT_KEY: 4,
        PKT_GAMEPAD: 9,
        PKT_MEDIA_CMD: 3,
    }

    try:
        while True:
            type_byte = conn.recv(1)
            if not type_byte:
                break
            pkt_type = type_byte[0]

            if pkt_type == PKT_RPC:
                len_bytes = bytearray()
                while len(len_bytes) < 4:
                    chunk = conn.recv(4 - len(len_bytes))
                    if not chunk:
                        return
                    len_bytes.extend(chunk)
                rpc_len = struct.unpack(">I", len_bytes)[0]
                if rpc_len <= 0 or rpc_len > 2_000_000:
                    return
                body = bytearray()
                while len(body) < rpc_len:
                    chunk = conn.recv(rpc_len - len(body))
                    if not chunk:
                        return
                    body.extend(chunk)
                threading.Thread(target=handle_rpc_request, args=(conn, bytes(body)), daemon=True).start()
                continue

            if pkt_type == PKT_TEXT:
                len_bytes = bytearray()
                while len(len_bytes) < 2:
                    chunk = conn.recv(2 - len(len_bytes))
                    if not chunk:
                        return
                    len_bytes.extend(chunk)
                text_len = struct.unpack(">H", len_bytes)[0]
                body = bytearray()
                while len(body) < text_len:
                    chunk = conn.recv(text_len - len(body))
                    if not chunk:
                        return
                    body.extend(chunk)
                full_packet = bytes([pkt_type]) + bytes(len_bytes) + bytes(body)
                handle_packet(full_packet, "USB Cable", addr[0])
                continue

            needed = lengths.get(pkt_type)
            if not needed:
                continue

            remaining = needed - 1
            body = bytearray()
            while len(body) < remaining:
                chunk = conn.recv(remaining - len(body))
                if not chunk:
                    return
                body.extend(chunk)

            full_packet = bytes([pkt_type]) + bytes(body)
            handle_packet(full_packet, "USB Cable", addr[0])
    except Exception:
        pass
    finally:
        with tcp_clients_lock:
            tcp_clients.pop(conn, None)
        conn.close()
        if addr[0] in ("127.0.0.1", "::1"):
            stats["status_text"] = "Waiting for phone..."
            stats["last_mode"] = "Idle"
            if tray_icon:
                tray_icon.title = "OLED Trackpad: Waiting for phone..."
        print(f"\n[-] TCP client disconnected ({addr[0]}:{addr[1]})")

def run_tcp_server(port):
    server = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    if sys.platform == "win32" and hasattr(socket, "SO_EXCLUSIVEADDRUSE"):
        server.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
    else:
        server.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    try:
        server.bind(("0.0.0.0", port))
        server.listen(5)
    except Exception as e:
        print(f"[!] Error binding TCP port {port}: {e}")
        return

    while True:
        try:
            conn, addr = server.accept()
            t = threading.Thread(target=tcp_client_handler, args=(conn, addr), daemon=True)
            t.start()
        except Exception:
            break

# UDP Server for Wi-Fi Mode & Auto-Discovery
def run_udp_server(port):
    global stats, active_udp_sock, active_client_addr
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    if sys.platform == "win32" and hasattr(socket, "SO_EXCLUSIVEADDRUSE"):
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
    else:
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_RCVBUF, 65536)
    try:
        sock.bind(("0.0.0.0", port))
        active_udp_sock = sock
    except Exception as e:
        print(f"[!] UDP listener error on port {port}: {e}")
        return

    while True:
        try:
            data, addr = sock.recvfrom(2048)
            if not data:
                continue

            active_client_addr = addr

            # Auto-Discovery Request from Phone
            if data.startswith(b"TRACKPAD_DISCOVER"):
                offer = f"TRACKPAD_OFFER:{HOSTNAME}".encode("utf-8")
                sock.sendto(offer, addr)
                print(f"[+] Discovery ping from {addr[0]}:{addr[1]} -> Sent OFFER ({HOSTNAME})")
                stats["status_text"] = f"Discovered Phone ({addr[0]})"
                if tray_icon:
                    tray_icon.title = f"OLED Trackpad: Phone Discovered ({addr[0]})"
                continue

            handle_packet(data, "Wi-Fi", addr[0])
        except Exception:
            break

def watchdog_thread():
    """Periodically resets status to Idle if no packets arrive for 4 seconds, refreshes IP, and ensures held Alt is released."""
    global stats, is_alt_held, last_alt_hold_time, LOCAL_IP
    tick = 0
    while True:
        time.sleep(1)
        now = time.time()
        tick += 1
        if tick % 5 == 0:
            LOCAL_IP = get_local_ip()
        if is_alt_held and (now - last_alt_hold_time > 3.0):
            release_alt_tab_if_needed()
        if stats["last_pkt_time"] > 0 and (now - stats["last_pkt_time"] > 4.0):
            stats["status_text"] = "Waiting for phone..."
            stats["last_mode"] = "Idle"
            stats["current_hz"] = 0.0
            if tray_icon:
                tray_icon.title = f"OLED Trackpad: Waiting for phone... ({LOCAL_IP}:{PORT})"

def setup_tray():
    global tray_icon
    try:
        import pystray
        from PIL import Image
    except ImportError:
        print("[!] pystray or Pillow not installed. Running in console mode.")
        return None

    icon_path = Path(__file__).parent / "icon.png"
    if icon_path.exists():
        image = Image.open(icon_path)
    else:
        # Fallback 64x64 cyan square
        image = Image.new("RGBA", (64, 64), (10, 132, 255, 255))

    def on_copy_ip(icon, item):
        full_addr = f"{LOCAL_IP}:{PORT}"
        copy_to_clipboard(full_addr)
        if icon:
            icon.notify(f"Copied {full_addr} to clipboard!", "OLED Trackpad")

    def on_toggle_whisper(icon, item):
        config["open_whisper_safe_mode"] = not config["open_whisper_safe_mode"]

    def on_toggle_startup(icon, item):
        toggle_startup()

    def on_restart(icon, item):
        release_alt_tab_if_needed()
        try:
            icon.stop()
        except Exception:
            pass
        python_exe = sys.executable
        script_file = str(Path(__file__).resolve())
        subprocess.Popen([python_exe, script_file] + sys.argv[1:], cwd=str(Path(__file__).resolve().parent))
        os._exit(0)

    def on_exit(icon, item):
        release_alt_tab_if_needed()
        try:
            icon.stop()
        except Exception:
            pass
        os._exit(0)

    available_update = {"release": None}

    def on_check_update(icon, item):
        rel = available_update["release"]
        if rel:
            if icon:
                icon.notify(f"Updating to v{rel['version']}...", "OLED Trackpad")
            def _do_apply():
                try:
                    if updater.apply_update(rel, Path(__file__).resolve().parent):
                        on_restart(icon, item)
                except Exception as e:
                    if icon:
                        icon.notify(f"Update failed: {e}", "OLED Trackpad")
            threading.Thread(target=_do_apply, daemon=True).start()
        else:
            def _do_check():
                try:
                    found = updater.check_for_update()
                    if found:
                        available_update["release"] = found
                        if icon:
                            icon.notify(f"Update v{found['version']} available! Click again to install.", "OLED Trackpad")
                    else:
                        if icon:
                            icon.notify(f"You're on the latest version (v{updater.APP_VERSION}).", "OLED Trackpad")
                except Exception as e:
                    if icon:
                        icon.notify(f"Update check failed: {e}", "OLED Trackpad")
            threading.Thread(target=_do_check, daemon=True).start()

    def _startup_update_check():
        time.sleep(3.0)
        try:
            found = updater.check_for_update()
            if found:
                available_update["release"] = found
                if tray_icon:
                    tray_icon.notify(f"Update v{found['version']} available in tray menu.", "OLED Trackpad")
        except Exception:
            pass

    threading.Thread(target=_startup_update_check, daemon=True).start()

    menu = pystray.Menu(
        pystray.MenuItem(f"OLED Trackpad v{updater.APP_VERSION}", None, enabled=False),
        pystray.Menu.SEPARATOR,
        pystray.MenuItem(lambda text: f"Status: {stats['status_text']}", None, enabled=False),
        pystray.MenuItem(lambda text: f"PC IP: {LOCAL_IP}:{PORT} (Click to Copy)", on_copy_ip),
        pystray.MenuItem(lambda text: f"Device Name: {HOSTNAME}", None, enabled=False),
        pystray.Menu.SEPARATOR,
        pystray.MenuItem(
            "Open Whisper Safe Mode (No Ctrl+Win)",
            on_toggle_whisper,
            checked=lambda item: config["open_whisper_safe_mode"]
        ),
        pystray.MenuItem(
            "Start with Windows",
            on_toggle_startup,
            checked=lambda item: is_startup_enabled()
        ),
        pystray.Menu.SEPARATOR,
        pystray.MenuItem(
            lambda text: f"Update to v{available_update['release']['version']}" if available_update["release"] else "Check for Updates",
            on_check_update
        ),
        pystray.MenuItem("Restart", on_restart),
        pystray.MenuItem("Exit", on_exit)
    )

    tray_icon = pystray.Icon("OLEDTrackpad", image, f"OLED Trackpad ({LOCAL_IP}:{PORT})", menu)
    return tray_icon

def terminate_stale_instances():
    """Terminates any older trackpad_server.py processes so port 8989 is cleanly owned."""
    if sys.platform != "win32":
        return
    my_pid = os.getpid()
    parent_pid = os.getppid()
    ps_cmd = (
        f"Get-CimInstance Win32_Process | "
        f"Where-Object {{ $_.CommandLine -match 'trackpad_server\\.py' -and $_.ProcessId -ne {my_pid} -and $_.ProcessId -ne {parent_pid} }} | "
        f"ForEach-Object {{ Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }}"
    )
    try:
        creation_flags = getattr(subprocess, "CREATE_NO_WINDOW", 0x08000000)
        subprocess.run(
            ["powershell", "-NoProfile", "-NonInteractive", "-Command", ps_cmd],
            capture_output=True,
            timeout=5.0,
            creationflags=creation_flags,
        )
        time.sleep(0.35)
    except Exception:
        pass


def main():
    terminate_stale_instances()
    no_tray = "--no-tray" in sys.argv
    if "--no-whisper-safe" in sys.argv:
        config["open_whisper_safe_mode"] = False
    try:
        sys.stdout.reconfigure(line_buffering=True)
    except Exception:
        pass

    print("=" * 65)
    print("      OLED Trackpad - Windows Companion Receiver")
    print("=" * 65)
    print(f"Device Name:       {HOSTNAME}")
    print(f"Local Wi-Fi IP:    {LOCAL_IP}:{PORT}")
    print(f"Screen Resolution: {screen_w}x{screen_h}")
    print(f"Listening:")
    print(f"  -> Wi-Fi UDP Mode:     0.0.0.0:{PORT} (Auto-discovery active)")
    print(f"  -> USB Cable TCP Mode: 127.0.0.1:{PORT} (via adb reverse)")
    print("=" * 65)

    # Start network listeners
    t_tcp = threading.Thread(target=run_tcp_server, args=(PORT,), daemon=True)
    t_tcp.start()

    t_udp = threading.Thread(target=run_udp_server, args=(PORT,), daemon=True)
    t_udp.start()

    t_beacon = threading.Thread(target=run_udp_beacon, args=(PORT,), daemon=True)
    t_beacon.start()

    t_watchdog = threading.Thread(target=watchdog_thread, daemon=True)
    t_watchdog.start()

    tray = None if no_tray else setup_tray()
    if tray:
        print("[+] System tray icon initialized. Running in notification area.")
        try:
            tray.run()
        except KeyboardInterrupt:
            tray.stop()
    else:
        if no_tray:
            print("[+] Running in headless background mode (no system tray icon).")
        else:
            print("[*] Running in console mode. Press Ctrl+C to stop.")
        try:
            while True:
                time.sleep(1)
        except KeyboardInterrupt:
            print("\nReceiver stopped.")
        finally:
            release_alt_tab_if_needed()

if __name__ == "__main__":
    main()
