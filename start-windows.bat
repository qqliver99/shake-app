@echo off
cd /d "%~dp0"
where node >nul 2>nul
if errorlevel 1 (
  echo Install Node.js first from https://nodejs.org then open this again.
  pause
  exit /b 1
)
if not exist node_modules call npm install --omit=dev
node local.js
pause
