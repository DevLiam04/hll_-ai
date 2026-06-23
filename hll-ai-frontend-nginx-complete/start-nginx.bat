@echo off
cd /d "%~dp0"
echo Starting HLL frontend on http://127.0.0.1:5173 ...
nginx.exe -p "%~dp0" -c conf\nginx.conf
if errorlevel 1 (
  echo.
  echo Failed to start nginx. Check logs\error.log for details.
  pause
  exit /b 1
)
start "" "http://127.0.0.1:5173"
echo.
echo HLL frontend is running.
echo Backend APIs are proxied to http://127.0.0.1:8080
echo Use stop-nginx.bat to stop it.
pause
