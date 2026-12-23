@echo off
cd /d "%~dp0"
call bin\darkproject.bat --paradiso
if errorlevel 1 pause
