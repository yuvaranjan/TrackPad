@echo off
title OLED Trackpad - USB Mode
echo ========================================================
echo   Starting OLED Trackpad in USB Cable Mode
echo ========================================================
echo.

set "ADB=C:\Users\%USERNAME%\AppData\Local\Android\Sdk\platform-tools\adb.exe"

if exist "%ADB%" (
    echo Setting up USB reverse port forwarding...
    "%ADB%" reverse tcp:8989 tcp:8989
    if %ERRORLEVEL% equ 0 (
        echo [OK] USB port forwarding active on port 8989!
    ) else (
        echo [!] Warning: Could not connect to phone via ADB. Make sure USB Debugging is ON.
    )
) else (
    echo [!] ADB not found in default path, trying global adb...
    adb reverse tcp:8989 tcp:8989 2>nul
)

echo.
echo Launching Windows Receiver...
echo.
if exist ".venv\Scripts\python.exe" (
    ".venv\Scripts\python.exe" trackpad_server.py
) else (
    py trackpad_server.py
)
pause
