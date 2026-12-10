@echo off
echo Starting MyShare Desktop Companion for Windows...
where node >nul 2>nul
if errorlevel 1 (
  echo Error: Node.js 18+ is required. Download from https://nodejs.org/
  pause
  exit /b 1
)
start "" "http://127.0.0.1:53319"
node "%~dp0server.mjs"

