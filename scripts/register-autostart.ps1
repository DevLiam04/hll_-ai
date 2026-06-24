$ErrorActionPreference = "Stop"

$AppRoot = "D:\temp\HLL-ai"
$TaskName = "HLL-AI-Deploy"
$ScriptPath = Join-Path $AppRoot "scripts\deploy-all.ps1"
$PowerShellExe = "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe"

if (-not (Test-Path -LiteralPath $ScriptPath)) {
    throw "Deploy script not found: $ScriptPath"
}

$action = New-ScheduledTaskAction -Execute $PowerShellExe -Argument "-NoProfile -ExecutionPolicy Bypass -File `"$ScriptPath`""
$trigger = New-ScheduledTaskTrigger -AtLogOn -User $env:USERNAME
$settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries

Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $trigger -Settings $settings -Description "Start HLL AI frontend and backend at logon" -Force | Out-Null

Write-Host "Scheduled task '$TaskName' registered for user $env:USERNAME."
