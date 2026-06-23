@echo off
cd /d "%~dp0"
echo Stopping HLL frontend nginx ...
nginx.exe -p "%~dp0" -c conf\nginx.conf -s stop
echo Done.
pause
