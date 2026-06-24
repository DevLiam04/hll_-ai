$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$pidFile = Join-Path $root "redis-stack-tunnel.pid"
$logFile = Join-Path $root "redis-stack-tunnel.log"
$scriptFile = Join-Path $PSScriptRoot "redis_stack_tunnel.py"

$currentConnection = Test-NetConnection -ComputerName 127.0.0.1 -Port 6381 -WarningAction SilentlyContinue
if ($currentConnection.TcpTestSucceeded) {
    Write-Host "Redis Stack tunnel is already available at 127.0.0.1:6381"
    exit 0
}

if (Test-Path $pidFile) {
    $existingPid = (Get-Content -LiteralPath $pidFile -ErrorAction SilentlyContinue | Select-Object -First 1)
    if ($existingPid -and (Get-Process -Id ([int]$existingPid) -ErrorAction SilentlyContinue)) {
        Write-Host "Redis Stack tunnel is already running. PID=$existingPid"
        exit 0
    }
}

if (-not $env:HLL_AI_SSH_PASSWORD) {
    $securePassword = Read-Host "SSH password for root@39.104.85.194" -AsSecureString
    $env:HLL_AI_SSH_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringAuto(
        [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
    )
}

$process = Start-Process `
    -FilePath "python" `
    -ArgumentList @($scriptFile) `
    -WorkingDirectory $root `
    -PassThru `
    -WindowStyle Hidden `
    -RedirectStandardError $logFile

Set-Content -LiteralPath $pidFile -Value $process.Id -Encoding Ascii
Start-Sleep -Seconds 2

$connection = Test-NetConnection -ComputerName 127.0.0.1 -Port 6381 -WarningAction SilentlyContinue
if (-not $connection.TcpTestSucceeded) {
    Write-Error "Redis Stack tunnel did not start. Check $logFile"
}

Write-Host "Redis Stack tunnel is running. PID=$($process.Id), local=127.0.0.1:6381"
