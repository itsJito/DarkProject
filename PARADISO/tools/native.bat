@echo off
rem Build just the native library into a separate Ninja tree and platform.
rem From the project root use bash PARADISO/tools/queue.sh Native --compile ../PARADISO/tools/native.bat
setlocal
if not defined PARADISO_QUEUE (
  echo Run the native build through PARADISO/tools/queue.sh with --compile.
  exit /b 2
)
set "vswhere=%ProgramFiles(x86)%\Microsoft Visual Studio\Installer\vswhere.exe"
for /f "usebackq delims=" %%i in (`"%vswhere%" -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath`) do set "vsroot=%%i"
if not defined vsroot exit /b 2
call "%vsroot%\VC\Auxiliary\Build\vcvars64.bat" >nul
if errorlevel 1 exit /b 2
set "cmake=%vsroot%\Common7\IDE\CommonExtensions\Microsoft\CMake\CMake\bin\cmake.exe"
set "ninja=%vsroot%\Common7\IDE\CommonExtensions\Microsoft\CMake\Ninja\ninja.exe"
set "project=%~dp0..\..\Astratto\native"
set "out=%~dp0..\..\game\build\paradiso-native"
"%cmake%" -S "%project%" -B "%out%" -G Ninja -DCMAKE_MAKE_PROGRAM="%ninja%" -DCMAKE_BUILD_TYPE=Release -DASTRATTO_PLATFORM=windows-x64-paradiso -DASTRATTO_WERROR=ON -DCMAKE_MSVC_RUNTIME_LIBRARY=MultiThreaded
if errorlevel 1 exit /b 1
"%cmake%" --build "%out%" --target astratto --parallel 3
exit /b %errorlevel%
