@echo off
rem 后台启动开发客户端（供自动化调用，不弹交互）：输出重定向到 C:\tmp\mcclient.log
chcp 936 >nul
set JAVA_HOME=G:\java\temurin-21
set GRADLE_OPTS=-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7897 -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7897 -Dhttp.nonProxyHosts=localhost
cd /d G:\mcmod\godsmith
call gradlew.bat runClient --console=plain --offline --no-daemon -PquickPlay="New World" > C:\tmp\mcclient.log 2>&1
