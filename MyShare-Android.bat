@echo off
setlocal
cd /d "%~dp0android-native"
call gradlew.bat :app:installDebug
if %errorlevel% neq 0 (
    echo.
    echo [MyShare] Android install failed. Make sure a device is connected via USB/Wireless ADB.
    pause
    exit /b %errorlevel%
)
adb shell monkey -p com.GonixStudio.MyShare -c android.intent.category.LAUNCHER 1 >nul 2>nul
echo.
echo [MyShare] Installed and launched on Android!
pause

