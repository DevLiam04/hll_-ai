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

$stopped = $false

if (Test-Path -LiteralPath $PidFile) {
    $pidValue = (Get-Content -Raw -LiteralPath $PidFile).Trim()
    if ($pidValue) {
        $tracked = Get-Process -Id ([int]$pidValue) -ErrorAction SilentlyContinue
        if ($null -ne $tracked) {
            Stop-Process -Id $tracked.Id -Force
            $stopped = $true
        }
    }
    Remove-Item -LiteralPath $PidFile -Force -ErrorAction SilentlyContinue
}

$portPid = Get-PortProcessId -PortNumber $Port
if ($null -ne $portPid) {
    $portProcess = Get-Process -Id $portPid -ErrorAction SilentlyContinue
    if ($null -ne $portProcess -and $portProcess.ProcessName -ieq "java") {
        Stop-Process -Id $portPid -Force
        $stopped = $true
    }
}

if ($stopped) {
    Write-Host "Backend stopped."
} else {
    Write-Host "Backend was not running."
}
