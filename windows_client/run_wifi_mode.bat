@echo off
title OLED Trackpad - Windows Companion Receiver
echo ========================================================
echo   OLED Trackpad - Windows Companion Receiver
echo ========================================================
echo.
echo Your PC's Local IP Address:
ipconfig | findstr /i "IPv4"
echo.
echo.
echo NOTE: If phone does not auto-connect on Home Wi-Fi, run 'setup_firewall.bat' once
echo to allow inbound UDP/TCP packets across Windows Public/Private profiles.
echo.
echo Launching Windows Receiver with System Tray Icon...
echo (You can close this window after launching or run 'run_tray_app.vbs' silently)
echo.
if exist ".venv\Scripts\python.exe" (
    ".venv\Scripts\python.exe" trackpad_server.py
) else (
    py trackpad_server.py
)
pause
