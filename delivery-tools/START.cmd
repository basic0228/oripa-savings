@echo off
setlocal
cd /d "%~dp0"
where node >nul 2>nul
if errorlevel 1 (
  echo Node.js is required. Tested with Node.js 22.17.1.
  echo This package does not install or download a runtime.
  pause
  exit /b 1
)
echo Open http://127.0.0.1:4173/ in your browser after the ready message.
node "%~dp0serve-demo.mjs"
if errorlevel 1 pause
endlocal
