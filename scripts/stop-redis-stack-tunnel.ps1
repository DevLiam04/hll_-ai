$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$pidFile = Join-Path $root "redis-stack-tunnel.pid"

if (-not (Test-Path $pidFile)) {
    $line = netstat -ano | Select-String "127\.0\.0\.1:6381\s+.*LISTENING" | Select-Object -First 1
    if (-not $line) {
        Write-Host "Redis Stack tunnel is not running."
        exit 0
    }
    $parts = ($line.ToString() -split "\s+") | Where-Object { $_ }
    $pidValue = $parts[-1]
} else {
    $pidValue = (Get-Content -LiteralPath $pidFile | Select-Object -First 1)
}

$process = if ($pidValue) { Get-Process -Id ([int]$pidValue) -ErrorAction SilentlyContinue } else { $null }
if ($process) {
    Stop-Process -Id $process.Id -Force
    Write-Host "Stopped Redis Stack tunnel. PID=$($process.Id)"
} else {
    Write-Host "Redis Stack tunnel process was not found."
}

if (Test-Path $pidFile) {
    Remove-Item -LiteralPath $pidFile -Force
}
