@echo off
:: Self-elevate to Administrator if not already running as admin
net session >nul 2>&1
if %errorlevel% neq 0 (
    echo [!] Requesting Administrator privileges to configure Windows Firewall...
    powershell -Command "Start-Process cmd -ArgumentList '/c \"\"%~dpnx0\"\"' -Verb RunAs"
    exit /b
)

title OLED Trackpad - Firewall Configuration
color 0B
echo ========================================================
echo   OLED Trackpad - Windows Firewall Setup
echo ========================================================
echo.
echo Configuring inbound rules for Wi-Fi and USB network modes...
echo.

:: Remove any outdated rules first
netsh advfirewall firewall delete rule name="OLED Trackpad (Port 8989 UDP)" >nul 2>&1
netsh advfirewall firewall delete rule name="OLED Trackpad (Port 8989 TCP)" >nul 2>&1
netsh advfirewall firewall delete rule name="OLED Trackpad Python Receiver" >nul 2>&1

:: Add generic port rules for both UDP and TCP on ALL profiles (Public, Private, Domain)
echo [+] Adding rule: Allow Inbound UDP on Port 8989 (Public, Private, Domain)...
netsh advfirewall firewall add rule name="OLED Trackpad (Port 8989 UDP)" dir=in action=allow protocol=UDP localport=8989 profile=any description="Allows OLED Trackpad phone connection via low-latency UDP" >nul

echo [+] Adding rule: Allow Inbound TCP on Port 8989 (Public, Private, Domain)...
netsh advfirewall firewall add rule name="OLED Trackpad (Port 8989 TCP)" dir=in action=allow protocol=TCP localport=8989 profile=any description="Allows OLED Trackpad phone connection via TCP" >nul

:: Add rule for venv python executable if present
set "VENV_PYTHON=%~dp0.venv\Scripts\python.exe"
if exist "%VENV_PYTHON%" (
    echo [+] Adding rule: Allow .venv Python executable...
    netsh advfirewall firewall add rule name="OLED Trackpad Python Receiver" dir=in action=allow program="%VENV_PYTHON%" enable=yes profile=any description="Allows OLED Trackpad Python runtime" >nul
)

echo.
echo ========================================================
echo   [SUCCESS] Firewall rules configured successfully!
echo   Your phone can now auto-connect on:
echo     - Home Wi-Fi Routers (even if network is Public)
echo     - Mobile Hotspots
echo     - Any local Wi-Fi or USB connection
echo ========================================================
echo.
pause
