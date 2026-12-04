@echo off
rem Start the Clash Verge core in headless mode (no GUI) on port 7897.
rem Needed because maven.neoforged.net is unreachable from CN without a proxy,
rem and ModDevGradle cannot build without it.
rem
rem Why not just open the Clash Verge GUI: the GUI was not running during setup;
rem the core binary works standalone with the same config directory.
rem
rem IMPORTANT: the -d / -f arguments MUST be Windows paths (C:\Users\...).
rem Passing MSYS-style paths (/c/Users/...) makes the core fall back to its
rem built-in defaults and listen on 7890 instead of 7897.

setlocal
set "CORE=C:\Program Files\Clash Verge\clash-meta.exe"
set "CONF_DIR=%APPDATA%\io.github.clash-verge-rev.clash-verge-rev"
set "CONF_FILE=%CONF_DIR%\clash-verge.yaml"

netstat -ano | findstr /C:":7897 " | findstr /C:"LISTENING" >nul 2>&1
if not errorlevel 1 (
    echo [clash] port 7897 already listening, nothing to do.
    exit /b 0
)

if not exist "%CORE%" (
    echo [clash] core not found: %CORE%
    echo [clash] install Clash Verge or edit CORE in this script.
    exit /b 1
)
if not exist "%CONF_FILE%" (
    echo [clash] config not found: %CONF_FILE%
    exit /b 1
)

echo [clash] starting core with config %CONF_FILE%
start "clash-core" /min "%CORE%" -d "%CONF_DIR%" -f "%CONF_FILE%"

rem give it a moment to bind the port
for /l %%i in (1,1,10) do (
    timeout /t 1 /nobreak >nul
    netstat -ano | findstr /C:":7897 " | findstr /C:"LISTENING" >nul 2>&1
    if not errorlevel 1 (
        echo [clash] up on 127.0.0.1:7897
        exit /b 0
    )
)

echo [clash] failed to start; check the config or start C:\Program Files\Clash Verge\clash-verge.exe manually.
exit /b 1
