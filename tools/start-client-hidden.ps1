# 静默启动开发客户端：不弹 cmd 黑框，游戏直接起来。
#
# 思路：把已经写好的 tools\run-client-test.cmd 用「隐藏窗口」方式拉起来。
#   - Start-Process -WindowStyle Hidden：cmd 的控制台窗口存在但不可见，
#     所以任务栏不会多一个黑框；脚本里的输出重定向仍然写进 C:\tmp\mcclient.log。
#   - 不在这里再重定向输出，避免和 .cmd 内部的重定向抢同一个文件。
#
# 用法：
#   powershell -NoProfile -ExecutionPolicy Bypass -File tools\start-client-hidden.ps1
#   powershell ... -File tools\start-client-hidden.ps1 -DryRun     # 只打印，不启动

param(
    [switch]$DryRun
)

$ErrorActionPreference = "Stop"

$cmdFile = "G:\mcmod\godsmith\tools\run-client-test.cmd"
# 每次被调用都记一行：用来确认「双击 vbs → 隐藏的 PowerShell」这条链路真的跑到了，
# 也方便排查「点了没反应」到底是没启动还是启动后崩了。
$launchLog = "C:\tmp\godsmith-launch.log"
$logFile = "C:\tmp\mcclient.log"

if (-not (Test-Path $cmdFile)) {
    Write-Error "找不到启动脚本：$cmdFile"
    exit 1
}

if ($DryRun) {
    Write-Output "[dry-run] 将隐藏启动：$cmdFile"
    Write-Output "[dry-run] 日志：$logFile"
    exit 0
}

# 已经在跑就不重复启动（避免两个客户端抢 session.lock）
$running = Get-Process java -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowTitle -like "*Minecraft*" }
if ($running) {
    Add-Content -Path $launchLog -Encoding UTF8 -Value ("[" + (Get-Date -Format "yyyy-MM-dd HH:mm:ss") + "] 已有客户端在跑，跳过")
    Write-Output ("[silent] 客户端已在运行，pid=" + ($running[0].Id) + "，不重复启动")
    exit 0
}

Add-Content -Path $launchLog -Encoding UTF8 -Value ("[" + (Get-Date -Format "yyyy-MM-dd HH:mm:ss") + "] 启动客户端")
$proc = Start-Process -FilePath $cmdFile `
    -WorkingDirectory "G:\mcmod\godsmith" `
    -WindowStyle Hidden `
    -PassThru

Write-Output ("[silent] 已启动，pid=" + $proc.Id + "，日志：" + $logFile)
