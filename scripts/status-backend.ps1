$ErrorActionPreference = "Stop"

$AppRoot = "D:\temp\HLL-ai"
$PidFile = Join-Path $AppRoot "spring-boot-8080.pid"
$Port = 8080

function Get-PortProcessId {
    param([int]$PortNumber)

    $connection = Get-NetTCPConnection -State Listen -LocalPort $PortNumber -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($null -ne $connection) {
        return [int]$connection.OwningProcess
    }

    $line = netstat -ano | Select-String ":$PortNumber\s+.*LISTENING\s+(\d+)$" | Select-Object -First 1
    if ($null -ne $line) {
        return [int]$line.Matches[0].Groups[1].Value
    }

    return $null
}

$trackedPid = $null
if (Test-Path -LiteralPath $PidFile) {
    $raw = (Get-Content -Raw -LiteralPath $PidFile).Trim()
    if ($raw) {
        $trackedPid = [int]$raw
    }
}

$listeningPid = Get-PortProcessId -PortNumber $Port
$listeningProcess = if ($null -ne $listeningPid) { Get-Process -Id $listeningPid -ErrorAction SilentlyContinue } else { $null }

[pscustomobject]@{
    trackedPid = $trackedPid
    listeningPid = $listeningPid
    processName = if ($null -ne $listeningProcess) { $listeningProcess.ProcessName } else { $null }
    startedAt = if ($null -ne $listeningProcess) { $listeningProcess.StartTime } else { $null }
    healthy = $null -ne $listeningPid
} | ConvertTo-Json -Compress
