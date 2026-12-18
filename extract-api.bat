@echo off
rem ============================================================================
rem  Launcher for extract-api.ps1
rem  KKOP v4.2.3 helper  |  Bukkit / Arclight 1.20.1
rem
rem  Usage:
rem      extract-api.bat                       (uses default server folder)
rem      extract-api.bat "D:\your\server\dir"  (explicit folder)
rem
rem  All real logic lives in extract-api.ps1. This file only starts PowerShell
rem  with ExecutionPolicy Bypass, so you never need to run Set-ExecutionPolicy.
rem
rem  NOTE: This file must stay ASCII-only. cmd.exe reads .bat with the system
rem        ANSI codepage (GBK on Chinese Windows), so UTF-8 Chinese text would
rem        be mis-decoded and break the commands.
rem ============================================================================
setlocal

set "PS1=%~dp0extract-api.ps1"
if not exist "%PS1%" (
  echo [ERR] extract-api.ps1 not found next to this file.
  pause
  exit /b 1
)

if "%~1"=="" (
  powershell -NoProfile -ExecutionPolicy Bypass -File "%PS1%"
) else (
  powershell -NoProfile -ExecutionPolicy Bypass -File "%PS1%" -ServerDir "%~1"
)

set "EXITCODE=%ERRORLEVEL%"
if not "%EXITCODE%"=="0" (
  echo.
  echo [ERR] extract-api.ps1 exited with code %EXITCODE%.
  pause
  exit /b %EXITCODE%
)

pause
endlocal
exit /b 0
