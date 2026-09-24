@echo off
title OLED Trackpad - Windows Companion Receiver
echo ========================================================
echo   OLED Trackpad - Windows Companion Receiver
echo ========================================================
echo.
echo Your PC's Local IP Address:
ipconfig | findstr /i "IPv4"
echo.
echo Launching Windows Receiver with System Tray Icon...
echo (You can close this window after launching or run 'run_tray_app.vbs' silently)
echo.
py trackpad_server.py
pause
