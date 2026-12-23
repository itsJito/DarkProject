@echo off
setlocal
cd /d "%~dp0..\game"
for /d %%j in (".tooling\jdk*") do set "JAVA_HOME=%CD%\%%~j"
call gradlew.bat --offline --max-workers=2 paradiso
if errorlevel 1 pause
