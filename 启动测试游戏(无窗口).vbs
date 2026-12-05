' Silent launcher for the Godsmith dev client.
' Double-click this file: no console window appears, Minecraft starts directly.
' It calls tools\start-client-hidden.ps1 which starts run-client-test.cmd hidden.
Option Explicit
Dim sh, cmd
Set sh = CreateObject("WScript.Shell")
cmd = "powershell -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File ""G:\mcmod\godsmith\tools\start-client-hidden.ps1"""
sh.Run cmd, 0, False
