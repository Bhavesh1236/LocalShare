@echo off
setlocal
cd /d "%~dp0android-native"
call gradlew.bat :app:assembleDebug
if %errorlevel% neq 0 (
    echo.
    echo [MyShare] Android build failed.
    pause
    exit /b %errorlevel%
)
echo.
echo [MyShare] Build succeeded: %~dp0android-native\app\build\outputs\apk\debug\app-debug.apk
pause

