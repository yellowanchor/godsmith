@echo off
rem ============================================================
rem  Godsmith build helper
rem  1) uses the bundled Temurin 21 JDK (not the system Java 25/17)
rem  2) auto-detects a local proxy (Clash 7897 / 7890) for Gradle
rem  Usage:  build.cmd build | build.cmd runClient | build.cmd runData
rem ============================================================
setlocal enabledelayedexpansion

if not defined JAVA_HOME set "JAVA_HOME=G:\java\temurin-21"
set "PATH=%JAVA_HOME%\bin;%PATH%"

set "PROXY_PORT="
for %%P in (7897 7890) do (
    if not defined PROXY_PORT (
        netstat -ano | findstr ":%%P" | findstr "LISTENING" >nul 2>&1
        if !errorlevel!==0 set "PROXY_PORT=%%P"
    )
)

if defined PROXY_PORT (
    set "GRADLE_OPTS=-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=%PROXY_PORT% -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=%PROXY_PORT% -Dhttp.nonProxyHosts=localhost^|127.0.0.1"
    echo [godsmith] proxy: 127.0.0.1:%PROXY_PORT%
) else (
    echo [godsmith] no local proxy found, building with direct connection
)

echo [godsmith] java: %JAVA_HOME%
call "%~dp0gradlew.bat" %*
