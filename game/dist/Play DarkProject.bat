@echo off
rem DarkProject playtest launcher: runs the game from this folder (where its addons and saves live).
cd /d "%~dp0"
call bin\darkproject.bat %*
if errorlevel 1 pause
