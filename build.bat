@echo off
rem ============================================================================
rem  KKOP v5.2.0  Standalone build script (no Gradle, no gradlew)
rem  For: Bukkit / Arclight 1.20.1, Java 17
rem
rem  Usage: double-click, or run "build.bat" in project folder
rem  Output: build\libs\kkop-plugin.jar
rem
rem  NOTE: This file MUST be saved as UTF-8 with BOM.
rem        cmd.exe reads batch files using the system ANSI codepage (GBK on
rem        Chinese Windows). Without a BOM, the UTF-8 text is mis-decoded and
rem        comment lines get split into bogus commands. All comments/messages
rem        below are kept in English for maximum safety.
rem ============================================================================
setlocal enabledelayedexpansion

set "LIBS_DIR=libs"
set "BUILD_DIR=build"
set "CLASSES_DIR=%BUILD_DIR%\classes"
set "OUT_DIR=%BUILD_DIR%\libs"
set "OUT_JAR=%OUT_DIR%\kkop-plugin.jar"
set "SRC_DIR=src\main\java"
set "RES_DIR=src\main\resources"

set "GSON_VER=2.10.1"
set "GSON_JAR=%LIBS_DIR%\gson-%GSON_VER%.jar"
set "PAPER_JAR=%LIBS_DIR%\paper-api-1.20.1.jar"
set "ADV_VER=4.14.0"
set "ADV_JAR=%LIBS_DIR%\adventure-api-%ADV_VER%.jar"
set "ADVKEY_JAR=%LIBS_DIR%\adventure-key-%ADV_VER%.jar"
set "BUNGEE_JAR=%LIBS_DIR%\bungeecord-chat-1.20-R0.1.jar"
set "GSON_URL=https://repo1.maven.org/maven2/com/google/code/gson/gson/%GSON_VER%/gson-%GSON_VER%.jar"
set "PAPER_URL=https://repo.papermc.io/repository/maven-public/io/papermc/paper/paper-api/1.20.1-R0.1-SNAPSHOT/paper-api-1.20.1-R0.1-SNAPSHOT.jar"
set "ADV_URL=https://repo1.maven.org/maven2/net/kyori/adventure-api/%ADV_VER%/adventure-api-%ADV_VER%.jar"
set "ADVKEY_URL=https://repo1.maven.org/maven2/net/kyori/adventure-key/%ADV_VER%/adventure-key-%ADV_VER%.jar"
set "BUNGEE_URL=https://repo1.maven.org/maven2/net/md-5/bungeecord-chat/1.20-R0.1/bungeecord-chat-1.20-R0.1.jar"

echo [build] KKOP v5.2.0 standalone build
echo.

rem ------------------------------------------------------------- 1. Find JDK
set "JAVAC_BIN="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "JAVAC_BIN=%JAVA_HOME%\bin\javac.exe"

if not defined JAVAC_BIN (
  for /f "delims=" %%i in ('where javac 2^>nul') do (
    if not defined JAVAC_BIN set "JAVAC_BIN=%%i"
  )
)

if not defined JAVAC_BIN (
  for /d %%d in ("%ProgramFiles%\Java\jdk-17*") do (
    if exist "%%~d\bin\javac.exe" if not defined JAVAC_BIN set "JAVAC_BIN=%%~d\bin\javac.exe"
  )
)
if not defined JAVAC_BIN (
  for /d %%d in ("%ProgramFiles%\Eclipse Adoptium\jdk-17*") do (
    if exist "%%~d\bin\javac.exe" if not defined JAVAC_BIN set "JAVAC_BIN=%%~d\bin\javac.exe"
  )
)
if not defined JAVAC_BIN (
  for /d %%d in ("%ProgramFiles%\Zulu\zulu-17*") do (
    if exist "%%~d\bin\javac.exe" if not defined JAVAC_BIN set "JAVAC_BIN=%%~d\bin\javac.exe"
  )
)

rem Last resort: JDK bundled with the Minecraft launcher
if not defined JAVAC_BIN (
  for /d %%d in ("%APPDATA%\.minecraft\runtime\java-runtime*") do (
    if exist "%%~d\bin\javac.exe" if not defined JAVAC_BIN set "JAVAC_BIN=%%~d\bin\javac.exe"
  )
)

if not defined JAVAC_BIN (
  echo [ERR] javac not found. Install JDK 17 and/or set JAVA_HOME.
  goto :fail
)

rem --- Determine Java version ---
rem The javac path may be a wrapper (e.g. Oracle javapath) that prints the
rem version to stderr, or with unusual spacing. Parsing it with "for /f" is
rem fragile, so we let PowerShell do a regex match and write the result to a
rem temp file that we then read back.
set "VER_FILE=%BUILD_DIR%\javaver.txt"
if not exist "%BUILD_DIR%" mkdir "%BUILD_DIR%" 2>nul
if exist "%VER_FILE%" del /q "%VER_FILE%"
powershell -NoProfile -Command "$o = (& '%JAVAC_BIN%' -version 2>&1 | Out-String); if ($o -match '(\d+)') { Set-Content -Path '%VER_FILE%' -Value $Matches[1] -Encoding ASCII } else { Set-Content -Path '%VER_FILE%' -Value '0' -Encoding ASCII }"

set "JAVA_MAJOR=0"
if exist "%VER_FILE%" (
  for /f "usebackq delims=" %%m in ("%VER_FILE%") do set "JAVA_MAJOR=%%m"
)
if "%JAVA_MAJOR%"=="" set "JAVA_MAJOR=0"
echo [build] Compiler: %JAVAC_BIN%  ^(Java %JAVA_MAJOR%^)

if %JAVA_MAJOR% LSS 17 (
  echo [ERR] Java 17 or newer required, found %JAVA_MAJOR%.
  echo       Current JAVAC_BIN=%JAVAC_BIN%
  echo       Set JAVA_HOME to your JDK 17 root, or edit JAVAC_BIN in this script.
  goto :fail
)

for %%i in ("%JAVAC_BIN%") do set "JDK_BIN=%%~dpi"
set "JAR_BIN=%JDK_BIN%jar.exe"

if not exist "%LIBS_DIR%" mkdir "%LIBS_DIR%"
if not exist "%BUILD_DIR%" mkdir "%BUILD_DIR%"

rem ------------------------------------------------------- 2. Download deps
if exist "%GSON_JAR%" (
  echo [build] Skip ^(exists^): %GSON_JAR%
) else (
  echo [build] Downloading gson %GSON_VER% ...
  powershell -NoProfile -Command "$ProgressPreference='SilentlyContinue'; [Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12; try{ (New-Object System.Net.WebClient).DownloadFile('%GSON_URL%','%CD%\%GSON_JAR%') }catch{ exit 1 }"
  if not exist "%GSON_JAR%" (
    echo [ERR] Gson download failed.
    echo       Save it manually as: %CD%\%GSON_JAR%
    goto :fail
  )
)

rem paper-api compile-only transitive deps: adventure-api + bungeecord-chat.
rem paper-api 1.20.1 method signatures reference net.kyori.adventure.* and
rem net.md_5.bungee.api.chat.*, so they must be on the compile classpath.
if exist "%ADV_JAR%" (
  echo [build] Skip ^(exists^): %ADV_JAR%
) else (
  echo [build] Downloading adventure-api %ADV_VER% ...
  powershell -NoProfile -Command "$ProgressPreference='SilentlyContinue'; [Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12; try{ (New-Object System.Net.WebClient).DownloadFile('%ADV_URL%','%CD%\%ADV_JAR%') }catch{ exit 1 }"
  if not exist "%ADV_JAR%" (
    echo [ERR] adventure-api download failed.
    echo       Save it manually as: %CD%\%ADV_JAR%
    goto :fail
  )
)
if exist "%BUNGEE_JAR%" (
  echo [build] Skip ^(exists^): %BUNGEE_JAR%
) else (
  echo [build] Downloading bungeecord-chat 1.20-R0.1 ...
  powershell -NoProfile -Command "$ProgressPreference='SilentlyContinue'; [Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12; try{ (New-Object System.Net.WebClient).DownloadFile('%BUNGEE_URL%','%CD%\%BUNGEE_JAR%') }catch{ exit 1 }"
  if not exist "%BUNGEE_JAR%" (
    echo [ERR] bungeecord-chat download failed.
    echo       Save it manually as: %CD%\%BUNGEE_JAR%
    goto :fail
  )
)
if exist "%ADVKEY_JAR%" (
  echo [build] Skip ^(exists^): %ADVKEY_JAR%
) else (
  echo [build] Downloading adventure-key %ADV_VER% ...
  powershell -NoProfile -Command "$ProgressPreference='SilentlyContinue'; [Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12; try{ (New-Object System.Net.WebClient).DownloadFile('%ADVKEY_URL%','%CD%\%ADVKEY_JAR%') }catch{ exit 1 }"
  if not exist "%ADVKEY_JAR%" (
    echo [ERR] adventure-key download failed.
    echo       Save it manually as: %CD%\%ADVKEY_JAR%
    goto :fail
  )
)

if exist "%PAPER_JAR%" (
  echo [build] Skip ^(exists^): %PAPER_JAR%
) else (
  echo [build] Downloading paper-api 1.20.1 ...
  powershell -NoProfile -Command "$ProgressPreference='SilentlyContinue'; [Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12; try{ (New-Object System.Net.WebClient).DownloadFile('%PAPER_URL%','%CD%\%PAPER_JAR%') }catch{ exit 1 }"
  if not exist "%PAPER_JAR%" (
    echo [build] Download failed, looking for a Bukkit API jar in SERVER_DIR ...
    if not defined SERVER_DIR set "SERVER_DIR=D:\errdzg\MSL\Server5"
    if not exist "%SERVER_DIR%" (
      echo [build] Default folder missing. Enter your server folder path:
      set /p "SERVER_DIR=Path^> "
    )
    if exist "%SERVER_DIR%" (
      echo [build] Scanning %SERVER_DIR% ...
      powershell -NoProfile -Command "Add-Type -AssemblyName System.IO.Compression.FileSystem; Get-ChildItem -Path $env:SERVER_DIR -Recurse -Filter *.jar -ErrorAction SilentlyContinue | ForEach-Object { try { $z=[System.IO.Compression.ZipFile]::OpenRead($_.FullName); $h=$z.Entries | Where-Object { $_.FullName -eq 'org/bukkit/Bukkit.class' } | Select-Object -First 1; $z.Dispose(); if ($h) { Copy-Item $_.FullName '%CD%\%PAPER_JAR%' -Force; exit 0 } } catch { } }"
    )
  )
  if not exist "%PAPER_JAR%" (
    echo.
    echo [ERR] paper-api download failed ^(SNAPSHOT filenames are unstable^).
    echo       Save a Bukkit API jar manually as: %CD%\%PAPER_JAR%
    echo.
    echo       Fastest fix - copy from your Arclight server:
    echo         set SERVER_DIR=D:\errdzg\MSL\Server5
    echo         build.bat
    goto :fail
  )
)

rem ------------------------------------------- 2b. Validate Bukkit API jar
rem A jar can exist but be useless: an HTML error page, a truncated download,
rem or a jar that simply does not contain org/bukkit. Validate before compiling
rem so we never reach javac with a broken classpath.
set "API_OK=0"
if exist "%PAPER_JAR%" (
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$f = Join-Path (Get-Location).Path '%PAPER_JAR%'; $b = [System.IO.File]::ReadAllBytes($f); if ($b.Length -lt 1024) { exit 3 }; if ($b[0] -ne 0x50 -or $b[1] -ne 0x4B) { exit 3 }; Add-Type -AssemblyName System.IO.Compression.FileSystem; try { $z = [System.IO.Compression.ZipFile]::OpenRead($f); $h = $z.Entries | Where-Object { $_.FullName -eq 'org/bukkit/Bukkit.class' } | Select-Object -First 1; $z.Dispose(); if (-not $h) { exit 4 } } catch { exit 3 }"
  if not errorlevel 1 set "API_OK=1"
)

if "%API_OK%"=="0" (
  echo [WARN] %PAPER_JAR% is missing or is not a usable Bukkit API jar.
  echo        ^(common causes: HTML error page, 0-byte file, wrong jar^)
  if exist "%PAPER_JAR%" del /q "%PAPER_JAR%"
  echo [build] Trying to recover from SERVER_DIR ...
  if not defined SERVER_DIR set "SERVER_DIR=D:\errdzg\MSL\Server5"
  if not exist "%SERVER_DIR%" (
    set /p "SERVER_DIR=Enter your Arclight server folder path: "
  )
  if exist "%SERVER_DIR%" (
    echo [build] Scanning %SERVER_DIR% ...
    powershell -NoProfile -ExecutionPolicy Bypass -Command "Add-Type -AssemblyName System.IO.Compression.FileSystem; $env:SERVER_DIR = '%SERVER_DIR%'; $r = Get-ChildItem -Path $env:SERVER_DIR -Recurse -Filter *.jar -ErrorAction SilentlyContinue; foreach ($f in $r) { try { $z = [System.IO.Compression.ZipFile]::OpenRead($f.FullName); $h = $z.Entries | Where-Object { $_.FullName -eq 'org/bukkit/Bukkit.class' } | Select-Object -First 1; $z.Dispose(); if ($h) { Copy-Item $f.FullName (Join-Path (Get-Location).Path '%PAPER_JAR%') -Force; exit 0 } } catch { } }"
  )
)

if not exist "%PAPER_JAR%" (
  echo.
  echo [ERR] No usable Bukkit API jar available.
  echo       Save one manually as: %CD%\%PAPER_JAR%
  echo       It must contain org/bukkit/Bukkit.class
  goto :fail
)

rem ---------------------------------------------------------------- 3. Build
echo [build] Cleaning and compiling ...
if exist "%CLASSES_DIR%" rmdir /s /q "%CLASSES_DIR%" >nul 2>&1
mkdir "%CLASSES_DIR%" 2>nul

dir /s /b "%SRC_DIR%\*.java" > "%BUILD_DIR%\sources.txt"
for /f %%c in ('find /c /v "" ^< "%BUILD_DIR%\sources.txt"') do set "SRC_COUNT=%%c"
echo [build] Source files: %SRC_COUNT%

"%JAVAC_BIN%" -encoding UTF-8 --release 17 -nowarn -cp "%PAPER_JAR%;%GSON_JAR%;%ADV_JAR%;%ADVKEY_JAR%;%BUNGEE_JAR%" -d "%CLASSES_DIR%" "@%BUILD_DIR%\sources.txt"
if errorlevel 1 (
  echo [ERR] Compilation failed. See javac output above.
  goto :fail
)
echo [OK] Compiled ^(0 error^)

rem ------------------------------------------------------- 4. Res + Gson
echo [build] Copying resources ...
if exist "%RES_DIR%" xcopy /e /y /q "%RES_DIR%\*" "%CLASSES_DIR%\" >nul

echo [build] Merging Gson into output ...
set "TMP_GSON=%BUILD_DIR%\_gson"
if exist "%TMP_GSON%" rmdir /s /q "%TMP_GSON%" >nul 2>&1
mkdir "%TMP_GSON%" 2>nul
pushd "%TMP_GSON%"
"%JAR_BIN%" xf "%~dp0%GSON_JAR%"
popd
if exist "%TMP_GSON%\META-INF" rmdir /s /q "%TMP_GSON%\META-INF" >nul 2>&1
xcopy /e /y /q "%TMP_GSON%\*" "%CLASSES_DIR%\" >nul

rem --------------------------------------------------------------- 5. Package
if not exist "%OUT_DIR%" mkdir "%OUT_DIR%" 2>nul
if exist "%OUT_JAR%" del /q "%OUT_JAR%"
pushd "%CLASSES_DIR%"
"%JAR_BIN%" cf "%~dp0%OUT_JAR%" .
popd

if exist "%OUT_JAR%" (
  echo [OK] Built: %CD%\%OUT_JAR%
) else (
  echo [ERR] Packaging failed.
  goto :fail
)

echo.
echo [build] Deploy: copy %OUT_JAR% to your server's plugins\ folder, then restart.
echo [build] First run: in server console execute -> kklctpop YOUR_NAME
echo.
pause
endlocal
exit /b 0

:fail
echo.
echo [build] Build aborted.
pause
endlocal
exit /b 1
