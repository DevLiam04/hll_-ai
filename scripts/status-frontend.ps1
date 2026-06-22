$ErrorActionPreference = "Stop"

$Port = 5173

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

$listeningPid = Get-PortProcessId -PortNumber $Port
$process = if ($null -ne $listeningPid) { Get-Process -Id $listeningPid -ErrorAction SilentlyContinue } else { $null }

[pscustomobject]@{
    listeningPid = $listeningPid
    processName = if ($null -ne $process) { $process.ProcessName } else { $null }
    startedAt = if ($null -ne $process) { $process.StartTime } else { $null }
    healthy = $null -ne $listeningPid
} | ConvertTo-Json -Compress
