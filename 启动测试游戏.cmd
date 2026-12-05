@echo off
rem ============================================================
rem  神匠 Godsmith - 一键启动测试客户端（双击运行）
rem  自动：选 JDK21 -> 按需拉起代理 -> 直接进测试存档
rem ============================================================
chcp 936 >nul
setlocal
title Godsmith 测试客户端
cd /d "%~dp0"

echo.
echo  ==========================================
echo   神匠 Godsmith - 开发测试客户端
echo  ==========================================
echo.

rem ---- 1) Java 21（NeoForge 1.21.1 必须 21，系统默认 25 会崩）----
if not exist "G:\java\temurin-21\bin\java.exe" goto no_java
set "JAVA_HOME=G:\java\temurin-21"
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo  [1/4] Java: %JAVA_HOME%

rem ---- 2) 代理（maven.neoforged.net 国内直连不通）----
call :detect_proxy
set "OFFLINE="
if defined PROXY_PORT goto have_proxy
set "OFFLINE=--offline"
echo  [2/4] 没检测到代理，改用离线模式（依赖已缓存时照常能启动）
goto proxy_done
:have_proxy
set "GRADLE_OPTS=-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=%PROXY_PORT% -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=%PROXY_PORT% -Dhttp.nonProxyHosts=localhost^|127.0.0.1"
echo  [2/4] 代理: 127.0.0.1:%PROXY_PORT%
:proxy_done

rem ---- 3) 测试存档（有就直接进）----
set "QUICKPLAY="
if not exist "%~dp0run\saves\New World\level.dat" goto no_world
set QUICKPLAY=-PquickPlay="New World"
echo  [3/4] 存档: run\saves\New World（直接进入）
goto world_done
:no_world
echo  [3/4] 存档: 未找到，启动到主菜单
:world_done

echo  [4/4] 启动中……首次约 1 分钟；日志在 run\logs\latest.log
echo.
echo  ---- 游戏内命令 ----
echo    /godsmith give   给自己一把带词条的下界合金剑
echo    /godsmith test   日志里打印属性/词条自检
echo    /godsmith menu   直接打开强化台界面
echo  --------------------
echo.

call "%~dp0gradlew.bat" runClient --console=plain %OFFLINE% %QUICKPLAY% %*
echo.
echo  客户端已退出。若异常退出，看 run\logs\latest.log 最后 50 行。
pause
exit /b 0

rem ============ 子过程 ============
:detect_proxy
set "PROXY_PORT="
call :check_port 7897
if defined PROXY_PORT exit /b 0
call :check_port 7890
if defined PROXY_PORT exit /b 0
if not exist "%~dp0tools\start-clash.cmd" exit /b 0
call "%~dp0tools\start-clash.cmd" >nul 2>&1
call :check_port 7897
exit /b 0

:check_port
netstat -ano | findstr /C:":%~1 " | findstr /C:"LISTENING" >nul 2>&1
if errorlevel 1 exit /b 0
set "PROXY_PORT=%~1"
exit /b 0

:no_java
echo  [错误] 找不到 G:\java\temurin-21\bin\java.exe
echo         请先安装 Temurin 21，或改本脚本里的 JAVA_HOME
pause
exit /b 1
